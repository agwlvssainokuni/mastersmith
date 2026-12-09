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
package cherry.mastersmith.permission;

import static cherry.mastersmith.role.RoleAudit.detail;

import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dslmanage.AppliedDsl;
import cherry.mastersmith.role.NameRules;
import cherry.mastersmith.role.RoleAudit;
import cherry.mastersmith.role.RoleOperations;
import cherry.mastersmith.role.RoleRejection;
import cherry.mastersmith.role.RoleRepository;
import cherry.mastersmith.role.RoleRepository.Named;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** 権限の保存（ROLE-043）と、今の DSL に無い設定を消す操作（ROLE-044）。 */
@Service
public class PermissionSaveService {

    static final int DETAIL_MAX = 16_384;
    static final int FIRST_CHANGES = 20;
    private static final Set<String> MAINS = Set.of("NONE", "READ", "FULL");

    /** 変わった対象。 */
    public record Change(Target target, Setting before, Setting after) {}

    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final AppliedDsl applied;
    private final RoleOperations operations;
    private final RoleAudit audit;
    private final Clock clock;

    public PermissionSaveService(
            RoleRepository roles,
            PermissionRepository permissions,
            AppliedDsl applied,
            RoleOperations operations,
            RoleAudit audit,
            Clock clock) {
        this.roles = roles;
        this.permissions = permissions;
        this.applied = applied;
        this.operations = operations;
        this.audit = audit;
        this.clock = clock;
    }

    private static ApiException invalid(String field, String reason) {
        return ApiException.validation(field, reason);
    }

    private static boolean has(JsonNode node, String name) {
        return node.has(name) && !node.get(name).isNull();
    }

    private static String text(JsonNode node, String name, String field) {
        JsonNode v = node.get(name);
        if (v == null || v.isNull()) {
            return null;
        }
        if (!v.isString()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        return v.asString();
    }

    private static Boolean bool(JsonNode node, String name) {
        JsonNode v = node.get(name);
        if (v == null || v.isNull()) {
            return null;
        }
        if (!v.isBoolean()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        return v.asBoolean();
    }

    /** 名前の組（3・4・7 の規則）を確かめて対象を作る。 */
    static Target target(JsonNode node, String prefix) {
        String schema = text(node, "schemaName", prefix);
        String reason = NameRules.targetViolation(schema, FieldViolation.REQUIRED);
        if (reason != null) {
            throw invalid(prefix + "schemaName", reason);
        }
        String table = text(node, "tableName", prefix);
        if (table != null) {
            reason = NameRules.targetViolation(table, FieldViolation.INVALID_VALUE);
            if (reason != null) {
                throw invalid(prefix + "tableName", reason);
            }
        }
        String column = text(node, "columnName", prefix);
        if (column != null) {
            if (table == null) {
                throw invalid(prefix + "columnName", FieldViolation.INVALID_VALUE);
            }
            reason = NameRules.targetViolation(column, FieldViolation.INVALID_VALUE);
            if (reason != null) {
                throw invalid(prefix + "columnName", reason);
            }
        }
        return new Target(schema, table, column);
    }

    /** 保存の要求を読んで確かめる。 */
    public static Map<Target, Setting> parseSave(JsonNode body) {
        JsonNode scope = body.get("scope");
        if (scope == null || scope.isNull()) {
            throw invalid("scope", FieldViolation.REQUIRED);
        }
        if (!scope.isObject()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        if (has(scope, "columnName")) {
            throw invalid("scope.columnName", FieldViolation.INVALID_VALUE);
        }
        Target scopeTarget = target(scope, "scope.");
        JsonNode entries = body.get("entries");
        if (entries == null || entries.isNull() || (entries.isArray() && entries.isEmpty())) {
            throw invalid("entries", FieldViolation.REQUIRED);
        }
        if (!entries.isArray()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        Map<Target, Setting> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.size(); i++) {
            String prefix = "entries[" + i + "]";
            JsonNode e = entries.get(i);
            if (e == null || e.isNull()) {
                throw invalid(prefix, FieldViolation.REQUIRED);
            }
            if (!e.isObject()) {
                throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
            }
            Target t = target(e, prefix + ".");
            String main = text(e, "main", prefix);
            if (main != null && !MAINS.contains(main)) {
                throw invalid(prefix + ".main", FieldViolation.INVALID_VALUE);
            }
            Boolean create = bool(e, "create");
            Boolean delete = bool(e, "delete");
            if (t.isColumn() && create != null) {
                throw invalid(prefix + ".create", FieldViolation.INVALID_VALUE);
            }
            if (t.isColumn() && delete != null) {
                throw invalid(prefix + ".delete", FieldViolation.INVALID_VALUE);
            }
            boolean inScope = scopeTarget.isSchema()
                    ? t.isSchema() && t.schemaName().equals(scopeTarget.schemaName())
                    : !t.isSchema()
                            && t.schemaName().equals(scopeTarget.schemaName())
                            && t.tableName().equals(scopeTarget.tableName());
            if (!inScope || result.containsKey(t)) {
                throw invalid(prefix, FieldViolation.INVALID_VALUE);
            }
            result.put(t, new Setting(main, create, delete));
        }
        return result;
    }

    private static RoleAudit.Entry entry(AuditFailureReason reason, long roleId, Map<String, Object> d) {
        return new RoleAudit.Entry(AuditEventType.ROLE_PERMISSION_CHANGED, reason, roleId, null, null, d);
    }

    private Named lockRole(long roleId) {
        return RoleOperations.locked(ProblemCodes.ROLE_BUSY, () -> roles.lockRole(roleId))
                .orElseThrow(() -> new RoleRejection(
                        entry(AuditFailureReason.ROLE_NOT_FOUND, roleId, null), ProblemCodes.ROLE_NOT_FOUND));
    }

    /** 保存する。 */
    public void save(long actorId, long roleId, Map<Target, Setting> entries) {
        Instant now = clock.instant();
        operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
            Named role = lockRole(roleId);
            DslModel model = applied.model().orElse(null);
            if (model == null) {
                throw new RoleRejection(
                        entry(AuditFailureReason.DSL_NOT_APPLIED, roleId, detail("name", role.name())),
                        ProblemCodes.DSL_NOT_APPLIED);
            }
            for (var e : entries.entrySet()) {
                if (!e.getValue().isEmpty() && !UserPermissions.inDsl(model, e.getKey())) {
                    throw new RoleRejection(
                            entry(AuditFailureReason.PERMISSION_TARGET_NOT_IN_DSL, roleId, detail("name", role.name())),
                            ProblemCodes.PERMISSION_TARGET_NOT_IN_DSL);
                }
            }
            Map<Target, Setting> current = permissions.settings(roleId);
            List<Change> changes = new ArrayList<>();
            for (var e : entries.entrySet()) {
                Setting before = current.getOrDefault(e.getKey(), Setting.EMPTY);
                if (!before.equals(e.getValue())) {
                    changes.add(new Change(e.getKey(), before, e.getValue()));
                }
            }
            if (changes.isEmpty()) {
                throw new RoleRejection(
                        entry(AuditFailureReason.NO_CHANGE, roleId, detail("name", role.name())),
                        ProblemCodes.ROLE_NO_CHANGE);
            }
            for (Change c : changes) {
                permissions.put(roleId, c.target(), c.after(), now);
            }
            roles.touchRole(roleId, now);
            audit.record(actorId, entry(null, roleId, changesDetail(role.name(), changes)));
            return null;
        });
    }

    /** 消す要求を読んで確かめる。 */
    public List<Target> parseClear(JsonNode body) {
        JsonNode targets = body.get("targets");
        if (targets == null || targets.isNull() || (targets.isArray() && targets.isEmpty())) {
            throw invalid("targets", FieldViolation.REQUIRED);
        }
        if (!targets.isArray()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        DslModel model = applied.model().orElse(null);
        List<Target> list = new ArrayList<>();
        Set<Target> seen = new HashSet<>();
        for (int i = 0; i < targets.size(); i++) {
            String prefix = "targets[" + i + "]";
            JsonNode t = targets.get(i);
            if (t == null || t.isNull()) {
                throw invalid(prefix, FieldViolation.REQUIRED);
            }
            if (!t.isObject()) {
                throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
            }
            Target target = target(t, prefix + ".");
            if (!seen.add(target) || (model != null && UserPermissions.inDsl(model, target))) {
                throw invalid(prefix, FieldViolation.INVALID_VALUE);
            }
            list.add(target);
        }
        return list;
    }

    /** 消す。 */
    public void clear(long actorId, long roleId, List<Target> targets) {
        Instant now = clock.instant();
        operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
            Named role = lockRole(roleId);
            Map<Target, Setting> current = permissions.settings(roleId);
            List<Change> changes = new ArrayList<>();
            for (Target t : targets) {
                Setting before = current.get(t);
                if (before != null) {
                    changes.add(new Change(t, before, Setting.EMPTY));
                }
            }
            if (changes.isEmpty()) {
                throw new RoleRejection(
                        entry(AuditFailureReason.NO_CHANGE, roleId, detail("name", role.name())),
                        ProblemCodes.ROLE_NO_CHANGE);
            }
            for (Change c : changes) {
                permissions.delete(roleId, c.target());
            }
            roles.touchRole(roleId, now);
            audit.record(actorId, entry(null, roleId, changesDetail(role.name(), changes)));
            return null;
        });
    }

    /** 変わった対象の detail（16,384 文字を超えるときは要約にする。ROLE-101）。 */
    Map<String, Object> changesDetail(String roleName, List<Change> changes) {
        List<Object> list = new ArrayList<>();
        for (Change c : changes) {
            list.add(changeJson(c));
        }
        Map<String, Object> full = detail("roleName", roleName, "changes", list);
        if (audit.json(full).length() <= DETAIL_MAX) {
            return full;
        }
        int n = Math.min(FIRST_CHANGES, list.size());
        while (true) {
            Map<String, Object> summary =
                    detail("roleName", roleName, "changedCount", changes.size(), "firstChanges", list.subList(0, n));
            if (audit.json(summary).length() <= DETAIL_MAX || n == 0) {
                return summary;
            }
            n--;
        }
    }

    static Map<String, Object> changeJson(Change c) {
        return detail(
                "target",
                        detail(
                                "schemaName",
                                c.target().schemaName(),
                                "tableName",
                                c.target().tableName(),
                                "columnName",
                                c.target().columnName()),
                "before",
                        detail(
                                "main",
                                c.before().main(),
                                "create",
                                c.before().create(),
                                "delete",
                                c.before().delete()),
                "after",
                        detail(
                                "main",
                                c.after().main(),
                                "create",
                                c.after().create(),
                                "delete",
                                c.after().delete()));
    }
}
