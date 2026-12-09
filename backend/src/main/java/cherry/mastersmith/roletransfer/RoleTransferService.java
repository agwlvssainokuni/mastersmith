/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.mastersmith.roletransfer;

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dslmanage.AppliedDsl;
import cherry.mastersmith.permission.PermissionRepository;
import cherry.mastersmith.permission.Setting;
import cherry.mastersmith.permission.Target;
import cherry.mastersmith.permission.UserPermissions;
import cherry.mastersmith.role.RoleOperations;
import cherry.mastersmith.role.RoleRepository;
import cherry.mastersmith.role.RoleRepository.Named;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** 権限の受け渡し（ROLE-090〜096）。 */
@Service
public class RoleTransferService {

    private static final Logger log = LoggerFactory.getLogger(RoleTransferService.class);
    static final int DETAIL_MAX = 16_384;
    static final int FIRST_ROLES = 50;

    public record Values(String main, Boolean create, Boolean delete) {
        static Values of(Setting s) {
            return s == null ? new Values(null, null, null) : new Values(s.main(), s.create(), s.delete());
        }
    }

    public record TargetRef(String schemaName, String tableName, String columnName) {}

    public record TransferChange(TargetRef target, Values before, Values after, String reason, boolean inCurrentDsl) {}

    public record TransferRole(
            String name,
            Long roleId,
            String action,
            int added,
            int changed,
            int cleared,
            int notInDsl,
            List<TransferChange> changes) {}

    public record TransferCheck(String fingerprint, List<TransferRole> roles, List<String> untouchedRoles) {}

    public record Applied(int created, int replaced) {}

    /** 内部の確かめの結果（書き込みに使う値つき）。 */
    private record Plan(TransferCheck check, List<TransferFile.FileRole> fileRoles, Map<String, Named> matched) {}

    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final AppliedDsl applied;
    private final AuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final Semaphore slot = new Semaphore(1);
    private final JsonMapper mapper = JsonMapper.builder().build();

    public RoleTransferService(
            RoleRepository roles,
            PermissionRepository permissions,
            AppliedDsl applied,
            AuditRecorder audit,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.roles = roles;
        this.permissions = permissions;
        this.applied = applied;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** 書き出し（入口に入らない）。 */
    public String export() {
        List<TransferExporter.RoleSettings> list = new ArrayList<>();
        for (Named role : roles.allRoles()) {
            list.add(new TransferExporter.RoleSettings(role.name(), permissions.settings(role.id())));
        }
        return TransferExporter.export(list);
    }

    private <T> T inSlot(Supplier<T> action) {
        if (!slot.tryAcquire()) {
            log.atWarn()
                    .setMessage("権限の受け渡しの入口が使用中です")
                    .addKeyValue("lockKind", "ROLE_TRANSFER_SLOT")
                    .log();
            throw new ApiException(ProblemCodes.ROLE_BUSY);
        }
        try {
            return action.get();
        } finally {
            slot.release();
        }
    }

    private static TransferFile parsed(byte[] body, int maxBytes) {
        TransferParser.Result result = TransferParser.parse(body, maxBytes);
        return switch (result) {
            case TransferParser.Parsed p -> p.file();
            case TransferParser.TooLarge t -> throw new ApiException(ProblemCodes.PAYLOAD_TOO_LARGE);
            case TransferParser.Invalid i -> {
                List<Map<String, Object>> errors = new ArrayList<>();
                for (TransferFile.Error e : i.errors()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("reason", e.reason());
                    m.put("line", e.line());
                    m.put("column", e.column());
                    m.put("path", e.path());
                    errors.add(m);
                }
                throw new ApiException(ProblemCodes.ROLE_TRANSFER_INVALID, null, Map.of("errors", errors));
            }
        };
    }

    /** 確かめ。 */
    public TransferCheck check(byte[] body, int maxBytes) {
        return inSlot(() -> {
            DslModel model = applied.model().orElseThrow(() -> new ApiException(ProblemCodes.DSL_NOT_APPLIED));
            TransferFile file = parsed(body, maxBytes);
            return plan(file, model, applied.state().revisionId()).check();
        });
    }

    private Plan plan(TransferFile file, DslModel model, String dslRevision) {
        List<TransferFile.FileRole> fileRoles = new ArrayList<>(file.roles());
        fileRoles.sort((a, b) -> TransferExporter.compare(a.key(), b.key()));
        Map<String, Named> matched = new LinkedHashMap<>();
        Set<Long> touched = new java.util.HashSet<>();
        List<TransferRole> result = new ArrayList<>();
        for (TransferFile.FileRole fr : fileRoles) {
            var current = roles.findRoleByKey(fr.key());
            Map<Target, Setting> before =
                    current.map(r -> permissions.settings(r.id())).orElse(Map.of());
            current.ifPresent(r -> {
                matched.put(fr.key(), r);
                touched.add(r.id());
            });
            TreeSet<Target> targets = new TreeSet<>(Target::compare);
            targets.addAll(before.keySet());
            targets.addAll(fr.settings().keySet());
            List<TransferChange> changes = new ArrayList<>();
            int added = 0;
            int changed = 0;
            int cleared = 0;
            int notInDsl = 0;
            for (Target t : targets) {
                Setting b = before.get(t);
                Setting a = fr.settings().get(t);
                String reason;
                if (b == null) {
                    reason = "ADDED";
                    added++;
                } else if (a == null) {
                    reason = "CLEARED";
                    cleared++;
                } else if (!a.equals(b)) {
                    reason = "CHANGED";
                    changed++;
                } else {
                    continue;
                }
                boolean inDsl = UserPermissions.inDsl(model, t);
                if (!inDsl) {
                    notInDsl++;
                }
                changes.add(new TransferChange(
                        new TargetRef(t.schemaName(), t.tableName(), t.columnName()),
                        Values.of(b),
                        Values.of(a),
                        reason,
                        inDsl));
            }
            result.add(new TransferRole(
                    current.map(Named::name).orElse(fr.name()),
                    current.map(Named::id).orElse(null),
                    current.isPresent() ? "REPLACE" : "CREATE",
                    added,
                    changed,
                    cleared,
                    notInDsl,
                    changes));
        }
        List<String> untouched = roles.allRoles().stream()
                .filter(r -> !touched.contains(r.id()))
                .map(Named::name)
                .toList();
        String fingerprint = fingerprint(result, dslRevision);
        return new Plan(new TransferCheck(fingerprint, result, untouched), fileRoles, matched);
    }

    /** 指紋（ROLE-095）。項目は長さを前に付けてつなぎ、区切りが別の並びと同じにならないようにする。 */
    static String fingerprint(List<TransferRole> roles, String dslRevision) {
        StringBuilder sb = new StringBuilder();
        field(sb, "DSL");
        field(sb, dslRevision);
        for (TransferRole r : roles) {
            field(sb, "ROLE");
            field(sb, r.name());
            field(sb, r.action());
            field(sb, r.roleId() == null ? null : r.roleId().toString());
            for (TransferChange c : r.changes()) {
                field(sb, "CHANGE");
                field(sb, c.target().schemaName());
                field(sb, c.target().tableName());
                field(sb, c.target().columnName());
                values(sb, c.before());
                values(sb, c.after());
                field(sb, c.reason());
                field(sb, Boolean.toString(c.inCurrentDsl()));
            }
        }
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void values(StringBuilder sb, Values v) {
        field(sb, v.main());
        field(sb, v.create() == null ? null : v.create().toString());
        field(sb, v.delete() == null ? null : v.delete().toString());
    }

    private static void field(StringBuilder sb, String value) {
        if (value == null) {
            sb.append("-;");
        } else {
            sb.append(value.length()).append(':').append(value).append(';');
        }
    }

    /** 適用。 */
    public Applied apply(long actorId, byte[] body, String fingerprint, int maxBytes) {
        String fileSha = DslLoader.hash(body);
        return inSlot(() -> {
            DslModel model = applied.model().orElse(null);
            if (model == null) {
                failure(actorId, AuditFailureReason.DSL_NOT_APPLIED, fileSha, fingerprint, List.of());
                throw new ApiException(ProblemCodes.DSL_NOT_APPLIED);
            }
            TransferFile file = parsed(body, maxBytes);
            Instant now = clock.instant();
            Plan[] planHolder = new Plan[1];
            try {
                return tx.execute(status -> {
                    List<Named> toLock = new ArrayList<>();
                    for (TransferFile.FileRole fr : file.roles()) {
                        roles.findRoleByKey(fr.key()).ifPresent(toLock::add);
                    }
                    toLock.sort((a, b) -> Long.compare(a.id(), b.id()));
                    for (Named r : toLock) {
                        RoleOperations.locked(ProblemCodes.ROLE_BUSY, () -> roles.lockRole(r.id()));
                    }
                    DslModel now2 = applied.model()
                            .orElseThrow(() -> new TransferFailure(
                                    AuditFailureReason.DSL_NOT_APPLIED, ProblemCodes.DSL_NOT_APPLIED, List.of()));
                    Plan plan = plan(file, now2, applied.state().revisionId());
                    planHolder[0] = plan;
                    if (!plan.check().fingerprint().equals(fingerprint)) {
                        throw new TransferFailure(
                                AuditFailureReason.ROLE_TRANSFER_STALE,
                                ProblemCodes.ROLE_TRANSFER_STALE,
                                plan.check().roles());
                    }
                    boolean anyCreate = plan.check().roles().stream()
                            .anyMatch(r -> r.action().equals("CREATE"));
                    boolean anyChange = plan.check().roles().stream()
                            .anyMatch(r -> !r.changes().isEmpty());
                    if (!anyCreate && !anyChange) {
                        throw new TransferFailure(
                                AuditFailureReason.NO_CHANGE,
                                ProblemCodes.ROLE_NO_CHANGE,
                                plan.check().roles());
                    }
                    int created = 0;
                    int replaced = 0;
                    for (TransferFile.FileRole fr : plan.fileRoles()) {
                        Named current = plan.matched().get(fr.key());
                        long roleId;
                        if (current == null) {
                            roleId = roles.insertRole(fr.name(), fr.key(), now);
                            created++;
                        } else {
                            roleId = current.id();
                            replaced++;
                            permissions.deleteAll(roleId);
                            roles.touchRole(roleId, now);
                        }
                        for (var e : fr.settings().entrySet()) {
                            permissions.put(roleId, e.getKey(), e.getValue(), now);
                        }
                    }
                    audit.record(AuditEvent.builder(AuditEventType.ROLE_TRANSFER_APPLIED, AuditResult.SUCCESS)
                            .actorUserId(actorId)
                            .detail(detail(fileSha, fingerprint, plan.check().roles())));
                    return new Applied(created, replaced);
                });
            } catch (TransferFailure f) {
                failure(actorId, f.reason, fileSha, fingerprint, f.roles);
                throw new ApiException(f.code);
            } catch (ApiException e) {
                throw e;
            } catch (RuntimeException e) {
                if (DbFailures.isUniqueViolationOf(e, "uk_roles_name_key")) {
                    failure(
                            actorId,
                            AuditFailureReason.ROLE_NAME_DUPLICATE,
                            fileSha,
                            fingerprint,
                            planHolder[0] == null
                                    ? List.of()
                                    : planHolder[0].check().roles());
                    throw new ApiException(ProblemCodes.ROLE_NAME_DUPLICATE);
                }
                if (DbFailures.isLockFailure(e)) {
                    throw new ApiException(ProblemCodes.ROLE_BUSY);
                }
                throw e;
            }
        });
    }

    private static final class TransferFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final transient AuditFailureReason reason;
        final String code;
        final transient List<TransferRole> roles;

        TransferFailure(AuditFailureReason reason, String code, List<TransferRole> roles) {
            super(code, null, false, false);
            this.reason = reason;
            this.code = code;
            this.roles = roles;
        }
    }

    private void failure(
            long actorId, AuditFailureReason reason, String fileSha, String fingerprint, List<TransferRole> plan) {
        audit.record(AuditEvent.builder(AuditEventType.ROLE_TRANSFER_APPLIED, AuditResult.FAILURE)
                .actorUserId(actorId)
                .failureReason(reason)
                .detail(detail(fileSha, fingerprint, plan)));
    }

    /** detail（ROLE-101。16,384 文字を超えるときは要約）。 */
    String detail(String fileSha, String fingerprint, List<TransferRole> plan) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (TransferRole r : plan) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", r.name());
            m.put("roleId", r.roleId());
            m.put("action", r.action());
            m.put("added", r.added());
            m.put("changed", r.changed());
            m.put("cleared", r.cleared());
            m.put("notInDsl", r.notInDsl());
            list.add(m);
        }
        Map<String, Object> full = new LinkedHashMap<>();
        full.put("fileSha256", fileSha);
        full.put("fingerprint", fingerprint);
        full.put("roles", list);
        String json = mapper.writeValueAsString(full);
        if (json.length() <= DETAIL_MAX) {
            return json;
        }
        int n = Math.min(FIRST_ROLES, list.size());
        while (true) {
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("fileSha256", fileSha);
            summary.put("fingerprint", fingerprint);
            summary.put("roleCount", list.size());
            summary.put("firstRoles", list.subList(0, n));
            json = mapper.writeValueAsString(summary);
            if (json.length() <= DETAIL_MAX || n == 0) {
                return json;
            }
            n--;
        }
    }
}
