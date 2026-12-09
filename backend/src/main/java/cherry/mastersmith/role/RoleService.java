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
package cherry.mastersmith.role;

import static cherry.mastersmith.role.RoleAudit.detail;

import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.common.web.PageParam;
import cherry.mastersmith.role.RoleRepository.Named;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** ロールの管理（ROLE-010・ROLE-011）。 */
@Service
public class RoleService {

    public record RoleView(long roleId, String name, String createdAt, String updatedAt) {
        static RoleView of(Named n) {
            return new RoleView(
                    n.id(), n.name(), n.createdAt().toString(), n.updatedAt().toString());
        }
    }

    public record RoleRow(long roleId, String name, long userCount, long groupCount) {}

    public record RolePage(List<RoleRow> items, int page, int size, long total) {}

    private final RoleRepository repository;
    private final RoleOperations operations;
    private final RoleAudit audit;
    private final Clock clock;

    public RoleService(RoleRepository repository, RoleOperations operations, RoleAudit audit, Clock clock) {
        this.repository = repository;
        this.operations = operations;
        this.audit = audit;
        this.clock = clock;
    }

    public RolePage list(int page) {
        List<RoleRow> items = repository.pageRoles(page).stream()
                .map(r -> new RoleRow(r.id(), r.name(), r.count1(), r.count2()))
                .toList();
        return new RolePage(items, page, PageParam.SIZE, repository.countRoles());
    }

    public RoleView get(long roleId) {
        return repository
                .findRole(roleId)
                .map(RoleView::of)
                .orElseThrow(() -> new ApiException(ProblemCodes.ROLE_NOT_FOUND));
    }

    private static RoleAudit.Entry entry(
            AuditEventType type, AuditFailureReason reason, Long roleId, Map<String, Object> d) {
        return new RoleAudit.Entry(type, reason, roleId, null, null, d);
    }

    public RoleView create(long actorId, String name) {
        String key = NameRules.key(name);
        Instant now = clock.instant();
        try {
            return operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
                if (repository.findRoleByKey(key).isPresent()) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.ROLE_CREATED,
                                    AuditFailureReason.ROLE_NAME_DUPLICATE,
                                    null,
                                    detail("name", name)),
                            ProblemCodes.ROLE_NAME_DUPLICATE);
                }
                long id = repository.insertRole(name, key, now);
                audit.record(actorId, entry(AuditEventType.ROLE_CREATED, null, id, detail("name", name)));
                return RoleView.of(repository.findRole(id).orElseThrow());
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "uk_roles_name_key")) {
                audit.record(
                        actorId,
                        entry(
                                AuditEventType.ROLE_CREATED,
                                AuditFailureReason.ROLE_NAME_DUPLICATE,
                                null,
                                detail("name", name)));
                throw new ApiException(ProblemCodes.ROLE_NAME_DUPLICATE);
            }
            throw e;
        }
    }

    public void rename(long actorId, long roleId, String name) {
        String key = NameRules.key(name);
        Instant now = clock.instant();
        // 排他して読んだ今の名前（同時の変更で一意の制約に当たったときの監査の before に使う）
        String[] before = new String[1];
        try {
            operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
                Named role = RoleOperations.locked(ProblemCodes.ROLE_BUSY, () -> repository.lockRole(roleId))
                        .orElseThrow(() -> new RoleRejection(
                                entry(AuditEventType.ROLE_RENAMED, AuditFailureReason.ROLE_NOT_FOUND, roleId, null),
                                ProblemCodes.ROLE_NOT_FOUND));
                if (role.name().equals(name)) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.ROLE_RENAMED,
                                    AuditFailureReason.NO_CHANGE,
                                    roleId,
                                    detail("name", role.name())),
                            ProblemCodes.ROLE_NO_CHANGE);
                }
                var other = repository.findRoleByKey(key);
                if (other.isPresent() && other.get().id() != roleId) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.ROLE_RENAMED,
                                    AuditFailureReason.ROLE_NAME_DUPLICATE,
                                    roleId,
                                    detail("before", role.name(), "after", name)),
                            ProblemCodes.ROLE_NAME_DUPLICATE);
                }
                before[0] = role.name();
                repository.renameRole(roleId, name, key, now);
                audit.record(
                        actorId,
                        entry(AuditEventType.ROLE_RENAMED, null, roleId, detail("before", role.name(), "after", name)));
                return null;
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "uk_roles_name_key")) {
                audit.record(
                        actorId,
                        entry(
                                AuditEventType.ROLE_RENAMED,
                                AuditFailureReason.ROLE_NAME_DUPLICATE,
                                roleId,
                                detail("before", before[0], "after", name)));
                throw new ApiException(ProblemCodes.ROLE_NAME_DUPLICATE);
            }
            throw e;
        }
    }

    public void delete(long actorId, long roleId) {
        operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
            Named role = RoleOperations.locked(ProblemCodes.ROLE_BUSY, () -> repository.lockRole(roleId))
                    .orElseThrow(() -> new RoleRejection(
                            entry(AuditEventType.ROLE_DELETED, AuditFailureReason.ROLE_NOT_FOUND, roleId, null),
                            ProblemCodes.ROLE_NOT_FOUND));
            long users = repository.countUserAssignments(roleId);
            long groups = repository.countGroupAssignments(roleId);
            if (users > 0 || groups > 0) {
                throw new RoleRejection(
                        entry(
                                AuditEventType.ROLE_DELETED,
                                AuditFailureReason.ROLE_IN_USE,
                                roleId,
                                detail("name", role.name(), "assignedUsers", users, "assignedGroups", groups)),
                        ProblemCodes.ROLE_IN_USE,
                        Map.of("assignedUsers", users, "assignedGroups", groups));
            }
            repository.deleteRole(roleId);
            audit.record(actorId, entry(AuditEventType.ROLE_DELETED, null, roleId, detail("name", role.name())));
            return null;
        });
    }
}
