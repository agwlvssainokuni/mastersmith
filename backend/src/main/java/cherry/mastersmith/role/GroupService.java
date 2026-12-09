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

/** グループの管理（ROLE-020〜022）。 */
@Service
public class GroupService {

    public record GroupView(long groupId, String name, String createdAt, String updatedAt) {
        static GroupView of(Named n) {
            return new GroupView(
                    n.id(), n.name(), n.createdAt().toString(), n.updatedAt().toString());
        }
    }

    public record GroupRow(long groupId, String name, long memberCount, int assignedRoleCount) {}

    public record GroupPage(List<GroupRow> items, int page, int size, long total) {}

    public record GroupMember(long userId, String displayName, String email, boolean suspended) {
        @Override
        public String toString() {
            return "GroupMember[userId=" + userId + "]";
        }
    }

    public record GroupDetail(long groupId, String name, List<GroupMember> members) {}

    private final RoleRepository repository;
    private final RoleOperations operations;
    private final RoleAudit audit;
    private final Clock clock;

    public GroupService(RoleRepository repository, RoleOperations operations, RoleAudit audit, Clock clock) {
        this.repository = repository;
        this.operations = operations;
        this.audit = audit;
        this.clock = clock;
    }

    private static RoleAudit.Entry entry(
            AuditEventType type, AuditFailureReason reason, Long groupId, Long userId, Map<String, Object> d) {
        return new RoleAudit.Entry(type, reason, null, groupId, userId, d);
    }

    public GroupPage list(int page) {
        List<GroupRow> items = repository.pageGroups(page).stream()
                .map(r -> new GroupRow(r.id(), r.name(), r.count1(), (int) r.count2()))
                .toList();
        return new GroupPage(items, page, PageParam.SIZE, repository.countGroups());
    }

    public GroupDetail get(long groupId) {
        Named group = repository.findGroup(groupId).orElseThrow(() -> new ApiException(ProblemCodes.GROUP_NOT_FOUND));
        List<GroupMember> members = repository.members(groupId).stream()
                .map(m -> new GroupMember(m.userId(), m.displayName(), m.email(), m.suspended()))
                .toList();
        return new GroupDetail(group.id(), group.name(), members);
    }

    public GroupView create(long actorId, String name) {
        String key = NameRules.key(name);
        Instant now = clock.instant();
        try {
            return operations.run(actorId, ProblemCodes.GROUP_BUSY, () -> {
                if (repository.findGroupByKey(key).isPresent()) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.GROUP_CREATED,
                                    AuditFailureReason.GROUP_NAME_DUPLICATE,
                                    null,
                                    null,
                                    detail("name", name)),
                            ProblemCodes.GROUP_NAME_DUPLICATE);
                }
                long id = repository.insertGroup(name, key, now);
                audit.record(actorId, entry(AuditEventType.GROUP_CREATED, null, id, null, detail("name", name)));
                return GroupView.of(repository.findGroup(id).orElseThrow());
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "uk_groups_name_key")) {
                audit.record(
                        actorId,
                        entry(
                                AuditEventType.GROUP_CREATED,
                                AuditFailureReason.GROUP_NAME_DUPLICATE,
                                null,
                                null,
                                detail("name", name)));
                throw new ApiException(ProblemCodes.GROUP_NAME_DUPLICATE);
            }
            throw e;
        }
    }

    private Named lockGroup(long groupId, AuditEventType type, Long userId) {
        return RoleOperations.locked(ProblemCodes.GROUP_BUSY, () -> repository.lockGroup(groupId))
                .orElseThrow(() -> new RoleRejection(
                        entry(type, AuditFailureReason.GROUP_NOT_FOUND, groupId, userId, null),
                        ProblemCodes.GROUP_NOT_FOUND));
    }

    public void rename(long actorId, long groupId, String name) {
        String key = NameRules.key(name);
        Instant now = clock.instant();
        // 排他して読んだ今の名前（同時の変更で一意の制約に当たったときの監査の before に使う）
        String[] before = new String[1];
        try {
            operations.run(actorId, ProblemCodes.GROUP_BUSY, () -> {
                Named group = lockGroup(groupId, AuditEventType.GROUP_RENAMED, null);
                if (group.name().equals(name)) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.GROUP_RENAMED,
                                    AuditFailureReason.NO_CHANGE,
                                    groupId,
                                    null,
                                    detail("name", group.name())),
                            ProblemCodes.GROUP_NO_CHANGE);
                }
                var other = repository.findGroupByKey(key);
                if (other.isPresent() && other.get().id() != groupId) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.GROUP_RENAMED,
                                    AuditFailureReason.GROUP_NAME_DUPLICATE,
                                    groupId,
                                    null,
                                    detail("before", group.name(), "after", name)),
                            ProblemCodes.GROUP_NAME_DUPLICATE);
                }
                before[0] = group.name();
                repository.renameGroup(groupId, name, key, now);
                audit.record(
                        actorId,
                        entry(
                                AuditEventType.GROUP_RENAMED,
                                null,
                                groupId,
                                null,
                                detail("before", group.name(), "after", name)));
                return null;
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "uk_groups_name_key")) {
                audit.record(
                        actorId,
                        entry(
                                AuditEventType.GROUP_RENAMED,
                                AuditFailureReason.GROUP_NAME_DUPLICATE,
                                groupId,
                                null,
                                detail("before", before[0], "after", name)));
                throw new ApiException(ProblemCodes.GROUP_NAME_DUPLICATE);
            }
            throw e;
        }
    }

    public void delete(long actorId, long groupId) {
        operations.run(actorId, ProblemCodes.GROUP_BUSY, () -> {
            Named group = lockGroup(groupId, AuditEventType.GROUP_DELETED, null);
            long members = repository.countMembers(groupId);
            long roles = repository.countGroupRoles(groupId);
            if (members > 0 || roles > 0) {
                throw new RoleRejection(
                        entry(
                                AuditEventType.GROUP_DELETED,
                                AuditFailureReason.GROUP_IN_USE,
                                groupId,
                                null,
                                detail("name", group.name(), "members", members, "assignedRoles", roles)),
                        ProblemCodes.GROUP_IN_USE,
                        Map.of("members", members, "assignedRoles", roles));
            }
            repository.deleteGroup(groupId);
            audit.record(
                    actorId, entry(AuditEventType.GROUP_DELETED, null, groupId, null, detail("name", group.name())));
            return null;
        });
    }

    public void addMember(long actorId, long groupId, long userId) {
        Instant now = clock.instant();
        try {
            operations.run(actorId, ProblemCodes.GROUP_BUSY, () -> {
                Named group = lockGroup(groupId, AuditEventType.GROUP_MEMBER_ADDED, userId);
                if (!repository.userExists(userId)) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.GROUP_MEMBER_ADDED,
                                    AuditFailureReason.USER_NOT_FOUND,
                                    groupId,
                                    userId,
                                    null),
                            ProblemCodes.USER_NOT_FOUND);
                }
                if (repository.isMember(groupId, userId)) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.GROUP_MEMBER_ADDED,
                                    AuditFailureReason.NO_CHANGE,
                                    groupId,
                                    userId,
                                    detail("groupName", group.name())),
                            ProblemCodes.GROUP_NO_CHANGE);
                }
                repository.addMember(groupId, userId, now);
                audit.record(
                        actorId,
                        entry(
                                AuditEventType.GROUP_MEMBER_ADDED,
                                null,
                                groupId,
                                userId,
                                detail("groupName", group.name())));
                return null;
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "pk_group_members")) {
                throw new ApiException(ProblemCodes.GROUP_NO_CHANGE);
            }
            throw e;
        }
    }

    public void removeMember(long actorId, long groupId, long userId) {
        operations.run(actorId, ProblemCodes.GROUP_BUSY, () -> {
            Named group = lockGroup(groupId, AuditEventType.GROUP_MEMBER_REMOVED, userId);
            if (repository.removeMember(groupId, userId) == 0) {
                throw new RoleRejection(
                        entry(
                                AuditEventType.GROUP_MEMBER_REMOVED,
                                AuditFailureReason.NO_CHANGE,
                                groupId,
                                userId,
                                detail("groupName", group.name())),
                        ProblemCodes.GROUP_NO_CHANGE);
            }
            audit.record(
                    actorId,
                    entry(
                            AuditEventType.GROUP_MEMBER_REMOVED,
                            null,
                            groupId,
                            userId,
                            detail("groupName", group.name())));
            return null;
        });
    }

    /** グループに割り当てたロール。 */
    public List<AssignmentService.RoleRef> roles(long groupId) {
        repository.findGroup(groupId).orElseThrow(() -> new ApiException(ProblemCodes.GROUP_NOT_FOUND));
        return repository.rolesOfGroup(groupId).stream()
                .map(r -> new AssignmentService.RoleRef(r.id(), r.name()))
                .toList();
    }
}
