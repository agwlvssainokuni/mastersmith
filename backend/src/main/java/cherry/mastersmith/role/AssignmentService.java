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
import cherry.mastersmith.role.RoleRepository.HeldRole;
import cherry.mastersmith.role.RoleRepository.Named;
import cherry.mastersmith.role.RoleRepository.UserBrief;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;

/** ロールの割り当てと参照（ROLE-050〜052）。 */
@Service
public class AssignmentService {

    public record RoleRef(long roleId, String name) {}

    public record RoleSource(String type, Long groupId, String name) {
        static final RoleSource DIRECT = new RoleSource("DIRECT", null, null);
    }

    public record AssignedUser(
            long userId, String displayName, String email, boolean suspended, List<RoleSource> sources) {
        @Override
        public String toString() {
            return "AssignedUser[userId=" + userId + "]";
        }
    }

    public record AssignedGroup(long groupId, String name) {}

    public record RoleAssignments(List<AssignedUser> users, List<AssignedGroup> groups) {}

    public record UserRole(long roleId, String name, List<RoleSource> sources) {}

    private final RoleRepository repository;
    private final RoleOperations operations;
    private final RoleAudit audit;
    private final Clock clock;

    public AssignmentService(RoleRepository repository, RoleOperations operations, RoleAudit audit, Clock clock) {
        this.repository = repository;
        this.operations = operations;
        this.audit = audit;
        this.clock = clock;
    }

    /** 出どころを DIRECT を先に、GROUP をグループの ID の順に並べる。 */
    static List<RoleSource> sources(List<HeldRole> held) {
        List<RoleSource> list = new ArrayList<>();
        if (held.stream().anyMatch(h -> h.groupId() == null)) {
            list.add(RoleSource.DIRECT);
        }
        held.stream()
                .filter(h -> h.groupId() != null)
                .sorted(Comparator.comparingLong(HeldRole::groupId))
                .map(h -> new RoleSource("GROUP", h.groupId(), h.groupName()))
                .distinct()
                .forEach(list::add);
        return list;
    }

    public RoleAssignments assignments(long roleId) {
        repository.findRole(roleId).orElseThrow(() -> new ApiException(ProblemCodes.ROLE_NOT_FOUND));
        Map<Long, UserBrief> briefs = new HashMap<>();
        List<HeldRole> held = repository.holdersOf(roleId, briefs);
        Map<Long, List<HeldRole>> byUser = new TreeMap<>();
        for (HeldRole h : held) {
            byUser.computeIfAbsent(h.roleId(), k -> new ArrayList<>()).add(h);
        }
        List<AssignedUser> users = new ArrayList<>();
        for (var e : byUser.entrySet()) {
            UserBrief b = briefs.get(e.getKey());
            users.add(new AssignedUser(b.userId(), b.displayName(), b.email(), b.suspended(), sources(e.getValue())));
        }
        List<AssignedGroup> groups = repository.groupsOf(roleId).stream()
                .map(g -> new AssignedGroup(g.id(), g.name()))
                .toList();
        return new RoleAssignments(users, groups);
    }

    public List<UserRole> userRoles(long userId) {
        if (!repository.userExists(userId)) {
            throw new ApiException(ProblemCodes.USER_NOT_FOUND);
        }
        Map<Long, List<HeldRole>> byRole = new TreeMap<>();
        Map<Long, String> names = new LinkedHashMap<>();
        for (HeldRole h : repository.rolesOfUser(userId)) {
            byRole.computeIfAbsent(h.roleId(), k -> new ArrayList<>()).add(h);
            names.put(h.roleId(), h.roleName());
        }
        List<UserRole> roles = new ArrayList<>();
        for (var e : byRole.entrySet()) {
            roles.add(new UserRole(e.getKey(), names.get(e.getKey()), sources(e.getValue())));
        }
        return roles;
    }

    private static RoleAudit.Entry entry(
            AuditEventType type,
            AuditFailureReason reason,
            long roleId,
            Long groupId,
            Long userId,
            Map<String, Object> d) {
        return new RoleAudit.Entry(type, reason, roleId, groupId, userId, d);
    }

    private Named lockRole(long roleId, AuditEventType type, Long groupId, Long userId) {
        return RoleOperations.locked(ProblemCodes.ROLE_BUSY, () -> repository.lockRole(roleId))
                .orElseThrow(() -> new RoleRejection(
                        entry(type, AuditFailureReason.ROLE_NOT_FOUND, roleId, groupId, userId, null),
                        ProblemCodes.ROLE_NOT_FOUND));
    }

    public void assignUser(long actorId, long roleId, long userId) {
        Instant now = clock.instant();
        try {
            operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
                Named role = lockRole(roleId, AuditEventType.ROLE_ASSIGNED, null, userId);
                Map<String, Object> d = detail("roleName", role.name(), "groupName", null);
                if (!repository.userExists(userId)) {
                    throw new RoleRejection(
                            entry(
                                    AuditEventType.ROLE_ASSIGNED,
                                    AuditFailureReason.USER_NOT_FOUND,
                                    roleId,
                                    null,
                                    userId,
                                    d),
                            ProblemCodes.USER_NOT_FOUND);
                }
                if (repository.isAssignedToUser(roleId, userId)) {
                    throw new RoleRejection(
                            entry(AuditEventType.ROLE_ASSIGNED, AuditFailureReason.NO_CHANGE, roleId, null, userId, d),
                            ProblemCodes.ROLE_NO_CHANGE);
                }
                repository.assignUser(roleId, userId, now);
                audit.record(actorId, entry(AuditEventType.ROLE_ASSIGNED, null, roleId, null, userId, d));
                return null;
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "pk_user_role_assignments")) {
                throw new ApiException(ProblemCodes.ROLE_NO_CHANGE);
            }
            throw e;
        }
    }

    public void assignGroup(long actorId, long roleId, long groupId) {
        Instant now = clock.instant();
        try {
            operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
                Named role = lockRole(roleId, AuditEventType.ROLE_ASSIGNED, groupId, null);
                Named group = RoleOperations.locked(ProblemCodes.GROUP_BUSY, () -> repository.lockGroup(groupId))
                        .orElseThrow(() -> new RoleRejection(
                                entry(
                                        AuditEventType.ROLE_ASSIGNED,
                                        AuditFailureReason.GROUP_NOT_FOUND,
                                        roleId,
                                        groupId,
                                        null,
                                        detail("roleName", role.name(), "groupName", null)),
                                ProblemCodes.GROUP_NOT_FOUND));
                Map<String, Object> d = detail("roleName", role.name(), "groupName", group.name());
                if (repository.isAssignedToGroup(roleId, groupId)) {
                    throw new RoleRejection(
                            entry(AuditEventType.ROLE_ASSIGNED, AuditFailureReason.NO_CHANGE, roleId, groupId, null, d),
                            ProblemCodes.ROLE_NO_CHANGE);
                }
                repository.assignGroup(roleId, groupId, now);
                audit.record(actorId, entry(AuditEventType.ROLE_ASSIGNED, null, roleId, groupId, null, d));
                return null;
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "pk_group_role_assignments")) {
                throw new ApiException(ProblemCodes.ROLE_NO_CHANGE);
            }
            throw e;
        }
    }

    public void unassignUser(long actorId, long roleId, long userId) {
        operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
            Named role = lockRole(roleId, AuditEventType.ROLE_UNASSIGNED, null, userId);
            Map<String, Object> d = detail("roleName", role.name(), "groupName", null);
            if (repository.unassignUser(roleId, userId) == 0) {
                throw new RoleRejection(
                        entry(AuditEventType.ROLE_UNASSIGNED, AuditFailureReason.NO_CHANGE, roleId, null, userId, d),
                        ProblemCodes.ROLE_NO_CHANGE);
            }
            audit.record(actorId, entry(AuditEventType.ROLE_UNASSIGNED, null, roleId, null, userId, d));
            return null;
        });
    }

    public void unassignGroup(long actorId, long roleId, long groupId) {
        operations.run(actorId, ProblemCodes.ROLE_BUSY, () -> {
            Named role = lockRole(roleId, AuditEventType.ROLE_UNASSIGNED, groupId, null);
            var group = RoleOperations.locked(ProblemCodes.GROUP_BUSY, () -> repository.lockGroup(groupId));
            Map<String, Object> d = detail(
                    "roleName", role.name(), "groupName", group.map(Named::name).orElse(null));
            if (group.isEmpty() || repository.unassignGroup(roleId, groupId) == 0) {
                throw new RoleRejection(
                        entry(AuditEventType.ROLE_UNASSIGNED, AuditFailureReason.NO_CHANGE, roleId, groupId, null, d),
                        ProblemCodes.ROLE_NO_CHANGE);
            }
            audit.record(actorId, entry(AuditEventType.ROLE_UNASSIGNED, null, roleId, groupId, null, d));
            return null;
        });
    }
}
