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

import cherry.mastersmith.common.persistence.JdbcTimes;
import cherry.mastersmith.common.persistence.RowLocks;
import cherry.mastersmith.common.web.PageParam;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/** ロール・グループ・メンバー・割り当て・作業ロールの保存の表の読み書き。 */
@Repository
public class RoleRepository {

    /** ロールかグループの行。 */
    public record Named(long id, String name, String nameKey, Instant createdAt, Instant updatedAt) {}

    /** 一覧の行（数つき）。 */
    public record CountedRow(long id, String name, long count1, long count2) {}

    /** 利用者の簡単な情報。 */
    public record UserBrief(long userId, String displayName, String email, boolean suspended) {
        @Override
        public String toString() {
            return "UserBrief[userId=" + userId + "]";
        }
    }

    /** 利用者が持つロールの出どころ（groupId が null なら直接）。 */
    public record HeldRole(long roleId, String roleName, Long groupId, String groupName) {}

    private final JdbcClient jdbc;
    private final RowLocks rowLocks;

    public RoleRepository(JdbcClient jdbc, RowLocks rowLocks) {
        this.jdbc = jdbc;
        this.rowLocks = rowLocks;
    }

    private static Named named(ResultSet rs, String idColumn) throws SQLException {
        return new Named(
                rs.getLong(idColumn),
                rs.getString("name"),
                rs.getString("name_key"),
                JdbcTimes.fromDb(rs, "created_at"),
                JdbcTimes.fromDb(rs, "updated_at"));
    }

    // ---- ロール

    public Optional<Named> findRole(long roleId) {
        return jdbc.sql("SELECT * FROM roles WHERE role_id = ?")
                .param(roleId)
                .query((rs, n) -> named(rs, "role_id"))
                .optional();
    }

    public Optional<Named> lockRole(long roleId) {
        return rowLocks.withLockTimeout(() -> jdbc.sql("SELECT * FROM roles WHERE role_id = ? FOR UPDATE")
                .param(roleId)
                .query((rs, n) -> named(rs, "role_id"))
                .optional());
    }

    public Optional<Named> findRoleByKey(String key) {
        return jdbc.sql("SELECT * FROM roles WHERE name_key = ?")
                .param(key)
                .query((rs, n) -> named(rs, "role_id"))
                .optional();
    }

    public List<Named> allRoles() {
        return jdbc.sql("SELECT * FROM roles ORDER BY role_id")
                .query((rs, n) -> named(rs, "role_id"))
                .list();
    }

    public long insertRole(String name, String key, Instant now) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO roles (name, name_key, created_at, updated_at) VALUES (?, ?, ?, ?)")
                .params(name, key, JdbcTimes.toDb(now), JdbcTimes.toDb(now))
                .update(keys, "role_id");
        return keys.getKeyAs(Number.class).longValue();
    }

    public void renameRole(long roleId, String name, String key, Instant now) {
        jdbc.sql("UPDATE roles SET name = ?, name_key = ?, updated_at = ? WHERE role_id = ?")
                .params(name, key, JdbcTimes.toDb(now), roleId)
                .update();
    }

    public void touchRole(long roleId, Instant now) {
        jdbc.sql("UPDATE roles SET updated_at = ? WHERE role_id = ?")
                .params(JdbcTimes.toDb(now), roleId)
                .update();
    }

    public void deleteRole(long roleId) {
        jdbc.sql("DELETE FROM permission_settings WHERE role_id = ?")
                .param(roleId)
                .update();
        jdbc.sql("DELETE FROM work_role_selections WHERE role_id = ?")
                .param(roleId)
                .update();
        jdbc.sql("DELETE FROM roles WHERE role_id = ?").param(roleId).update();
    }

    public long countRoles() {
        return jdbc.sql("SELECT COUNT(*) FROM roles").query(Long.class).single();
    }

    public List<CountedRow> pageRoles(int page) {
        return jdbc.sql("SELECT r.role_id, r.name,"
                        + " (SELECT COUNT(*) FROM user_role_assignments u WHERE u.role_id = r.role_id) AS c1,"
                        + " (SELECT COUNT(*) FROM group_role_assignments g WHERE g.role_id = r.role_id) AS c2"
                        + " FROM roles r ORDER BY r.role_id OFFSET ? ROWS FETCH NEXT " + PageParam.SIZE + " ROWS ONLY")
                .param(PageParam.offset(page))
                .query((rs, n) ->
                        new CountedRow(rs.getLong("role_id"), rs.getString("name"), rs.getLong("c1"), rs.getLong("c2")))
                .list();
    }

    public long countUserAssignments(long roleId) {
        return jdbc.sql("SELECT COUNT(*) FROM user_role_assignments WHERE role_id = ?")
                .param(roleId)
                .query(Long.class)
                .single();
    }

    public long countGroupAssignments(long roleId) {
        return jdbc.sql("SELECT COUNT(*) FROM group_role_assignments WHERE role_id = ?")
                .param(roleId)
                .query(Long.class)
                .single();
    }

    // ---- グループ

    public Optional<Named> findGroup(long groupId) {
        return jdbc.sql("SELECT * FROM groups WHERE group_id = ?")
                .param(groupId)
                .query((rs, n) -> named(rs, "group_id"))
                .optional();
    }

    public Optional<Named> lockGroup(long groupId) {
        return rowLocks.withLockTimeout(() -> jdbc.sql("SELECT * FROM groups WHERE group_id = ? FOR UPDATE")
                .param(groupId)
                .query((rs, n) -> named(rs, "group_id"))
                .optional());
    }

    public Optional<Named> findGroupByKey(String key) {
        return jdbc.sql("SELECT * FROM groups WHERE name_key = ?")
                .param(key)
                .query((rs, n) -> named(rs, "group_id"))
                .optional();
    }

    public long insertGroup(String name, String key, Instant now) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO groups (name, name_key, created_at, updated_at) VALUES (?, ?, ?, ?)")
                .params(name, key, JdbcTimes.toDb(now), JdbcTimes.toDb(now))
                .update(keys, "group_id");
        return keys.getKeyAs(Number.class).longValue();
    }

    public void renameGroup(long groupId, String name, String key, Instant now) {
        jdbc.sql("UPDATE groups SET name = ?, name_key = ?, updated_at = ? WHERE group_id = ?")
                .params(name, key, JdbcTimes.toDb(now), groupId)
                .update();
    }

    public void deleteGroup(long groupId) {
        jdbc.sql("DELETE FROM groups WHERE group_id = ?").param(groupId).update();
    }

    public long countGroups() {
        return jdbc.sql("SELECT COUNT(*) FROM groups").query(Long.class).single();
    }

    public List<CountedRow> pageGroups(int page) {
        return jdbc.sql("SELECT g.group_id, g.name,"
                        + " (SELECT COUNT(*) FROM group_members m WHERE m.group_id = g.group_id) AS c1,"
                        + " (SELECT COUNT(*) FROM group_role_assignments a WHERE a.group_id = g.group_id) AS c2"
                        + " FROM groups g ORDER BY g.group_id OFFSET ? ROWS FETCH NEXT " + PageParam.SIZE
                        + " ROWS ONLY")
                .param(PageParam.offset(page))
                .query((rs, n) -> new CountedRow(
                        rs.getLong("group_id"), rs.getString("name"), rs.getLong("c1"), rs.getLong("c2")))
                .list();
    }

    public long countMembers(long groupId) {
        return jdbc.sql("SELECT COUNT(*) FROM group_members WHERE group_id = ?")
                .param(groupId)
                .query(Long.class)
                .single();
    }

    public long countGroupRoles(long groupId) {
        return jdbc.sql("SELECT COUNT(*) FROM group_role_assignments WHERE group_id = ?")
                .param(groupId)
                .query(Long.class)
                .single();
    }

    public List<UserBrief> members(long groupId) {
        return jdbc.sql("SELECT u.user_id, u.display_name, u.email, u.suspended FROM group_members m"
                        + " JOIN users u ON u.user_id = m.user_id WHERE m.group_id = ? ORDER BY m.added_at, u.user_id")
                .param(groupId)
                .query((rs, n) -> new UserBrief(
                        rs.getLong("user_id"),
                        rs.getString("display_name"),
                        rs.getString("email"),
                        rs.getBoolean("suspended")))
                .list();
    }

    public boolean isMember(long groupId, long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM group_members WHERE group_id = ? AND user_id = ?")
                        .params(groupId, userId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    public void addMember(long groupId, long userId, Instant now) {
        jdbc.sql("INSERT INTO group_members (group_id, user_id, added_at) VALUES (?, ?, ?)")
                .params(groupId, userId, JdbcTimes.toDb(now))
                .update();
    }

    public int removeMember(long groupId, long userId) {
        return jdbc.sql("DELETE FROM group_members WHERE group_id = ? AND user_id = ?")
                .params(groupId, userId)
                .update();
    }

    // ---- 利用者

    public boolean userExists(long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE user_id = ?")
                        .param(userId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    // ---- 割り当て

    public boolean isAssignedToUser(long roleId, long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM user_role_assignments WHERE role_id = ? AND user_id = ?")
                        .params(roleId, userId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    public boolean isAssignedToGroup(long roleId, long groupId) {
        return jdbc.sql("SELECT COUNT(*) FROM group_role_assignments WHERE role_id = ? AND group_id = ?")
                        .params(roleId, groupId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    public void assignUser(long roleId, long userId, Instant now) {
        jdbc.sql("INSERT INTO user_role_assignments (role_id, user_id, assigned_at) VALUES (?, ?, ?)")
                .params(roleId, userId, JdbcTimes.toDb(now))
                .update();
    }

    public void assignGroup(long roleId, long groupId, Instant now) {
        jdbc.sql("INSERT INTO group_role_assignments (role_id, group_id, assigned_at) VALUES (?, ?, ?)")
                .params(roleId, groupId, JdbcTimes.toDb(now))
                .update();
    }

    public int unassignUser(long roleId, long userId) {
        return jdbc.sql("DELETE FROM user_role_assignments WHERE role_id = ? AND user_id = ?")
                .params(roleId, userId)
                .update();
    }

    public int unassignGroup(long roleId, long groupId) {
        return jdbc.sql("DELETE FROM group_role_assignments WHERE role_id = ? AND group_id = ?")
                .params(roleId, groupId)
                .update();
    }

    /** そのロールを持つ利用者（直接とグループ経由）。 */
    public List<HeldRole> holdersOf(long roleId, java.util.Map<Long, UserBrief> users) {
        List<HeldRole> held = new java.util.ArrayList<>();
        jdbc.sql("SELECT u.user_id, u.display_name, u.email, u.suspended FROM user_role_assignments a"
                        + " JOIN users u ON u.user_id = a.user_id WHERE a.role_id = ?")
                .param(roleId)
                .query((rs, n) -> {
                    UserBrief b = new UserBrief(
                            rs.getLong("user_id"),
                            rs.getString("display_name"),
                            rs.getString("email"),
                            rs.getBoolean("suspended"));
                    users.put(b.userId(), b);
                    held.add(new HeldRole(b.userId(), null, null, null));
                    return null;
                })
                .list();
        jdbc.sql("SELECT u.user_id, u.display_name, u.email, u.suspended, g.group_id, g.name AS group_name"
                        + " FROM group_role_assignments a JOIN groups g ON g.group_id = a.group_id"
                        + " JOIN group_members m ON m.group_id = a.group_id JOIN users u ON u.user_id = m.user_id"
                        + " WHERE a.role_id = ?")
                .param(roleId)
                .query((rs, n) -> {
                    UserBrief b = new UserBrief(
                            rs.getLong("user_id"),
                            rs.getString("display_name"),
                            rs.getString("email"),
                            rs.getBoolean("suspended"));
                    users.put(b.userId(), b);
                    held.add(new HeldRole(b.userId(), null, rs.getLong("group_id"), rs.getString("group_name")));
                    return null;
                })
                .list();
        return held;
    }

    /** そのロールを割り当てたグループ（ID の順）。 */
    public List<Named> groupsOf(long roleId) {
        return jdbc.sql("SELECT g.* FROM group_role_assignments a JOIN groups g ON g.group_id = a.group_id"
                        + " WHERE a.role_id = ? ORDER BY g.group_id")
                .param(roleId)
                .query((rs, n) -> named(rs, "group_id"))
                .list();
    }

    /** グループに割り当てたロール（ID の順）。 */
    public List<Named> rolesOfGroup(long groupId) {
        return jdbc.sql("SELECT r.* FROM group_role_assignments a JOIN roles r ON r.role_id = a.role_id"
                        + " WHERE a.group_id = ? ORDER BY r.role_id")
                .param(groupId)
                .query((rs, n) -> named(rs, "role_id"))
                .list();
    }

    /** 利用者が持つロール（直接とグループ経由。出どころごとに1行）。 */
    public List<HeldRole> rolesOfUser(long userId) {
        List<HeldRole> held = new java.util.ArrayList<>(jdbc.sql("SELECT r.role_id, r.name FROM user_role_assignments a"
                        + " JOIN roles r ON r.role_id = a.role_id WHERE a.user_id = ?")
                .param(userId)
                .query((rs, n) -> new HeldRole(rs.getLong("role_id"), rs.getString("name"), null, null))
                .list());
        held.addAll(jdbc.sql("SELECT r.role_id, r.name, g.group_id, g.name AS group_name FROM group_members m"
                        + " JOIN group_role_assignments a ON a.group_id = m.group_id"
                        + " JOIN roles r ON r.role_id = a.role_id JOIN groups g ON g.group_id = m.group_id"
                        + " WHERE m.user_id = ?")
                .param(userId)
                .query((rs, n) -> new HeldRole(
                        rs.getLong("role_id"),
                        rs.getString("name"),
                        rs.getLong("group_id"),
                        rs.getString("group_name")))
                .list());
        return held;
    }

    // ---- 作業ロールの保存

    public Optional<Long> storedWorkRole(long userId) {
        return jdbc.sql("SELECT role_id FROM work_role_selections WHERE user_id = ?")
                .param(userId)
                .query(Long.class)
                .optional();
    }
}
