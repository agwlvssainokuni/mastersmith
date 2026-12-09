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
package cherry.mastersmith.invitation;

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

/** 招待の表（{@code invitations}）の読み書き。 */
@Repository
public class InvitationRepository {

    static final String COLUMNS = "invitation_id, email, language, token_hash, invited_by_user_id, invited_at,"
            + " expires_at, send_result, state, ended_at, completed_user_id";

    /** 一覧の1行（招待した管理者の氏名つき）。 */
    public record ListedInvitation(InvitationRecord invitation, String invitedByName) {}

    private final JdbcClient jdbc;
    private final RowLocks rowLocks;

    public InvitationRepository(JdbcClient jdbc, RowLocks rowLocks) {
        this.jdbc = jdbc;
        this.rowLocks = rowLocks;
    }

    static InvitationRecord map(ResultSet rs, int n) throws SQLException {
        long completed = rs.getLong("completed_user_id");
        Long completedUserId = rs.wasNull() ? null : completed;
        return new InvitationRecord(
                rs.getLong("invitation_id"),
                rs.getString("email"),
                rs.getString("language"),
                rs.getBytes("token_hash"),
                rs.getLong("invited_by_user_id"),
                JdbcTimes.fromDb(rs, "invited_at"),
                JdbcTimes.fromDb(rs, "expires_at"),
                rs.getString("send_result"),
                rs.getString("state"),
                JdbcTimes.fromDb(rs, "ended_at"),
                completedUserId);
    }

    public Optional<InvitationRecord> findByTokenHash(byte[] hash) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM invitations WHERE token_hash = ?")
                .param(hash)
                .query(InvitationRepository::map)
                .optional();
    }

    public Optional<InvitationRecord> lockById(long invitationId) {
        return rowLocks.withLockTimeout(
                () -> jdbc.sql("SELECT " + COLUMNS + " FROM invitations WHERE invitation_id = ? FOR UPDATE")
                        .param(invitationId)
                        .query(InvitationRepository::map)
                        .optional());
    }

    public Optional<InvitationRecord> lockPendingByEmail(String email) {
        return rowLocks.withLockTimeout(() -> jdbc.sql(
                        "SELECT " + COLUMNS + " FROM invitations WHERE email = ? AND state = 'PENDING' FOR UPDATE")
                .param(email)
                .query(InvitationRepository::map)
                .optional());
    }

    public Optional<InvitationRecord> findPendingByEmail(String email) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM invitations WHERE email = ? AND state = 'PENDING'")
                .param(email)
                .query(InvitationRepository::map)
                .optional();
    }

    public long insert(
            String email, String language, byte[] tokenHash, long invitedBy, Instant invitedAt, Instant expiresAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO invitations (email, language, token_hash, invited_by_user_id, invited_at, expires_at,"
                        + " send_result, state) VALUES (?, ?, ?, ?, ?, ?, 'PENDING', 'PENDING')")
                .params(email, language, tokenHash, invitedBy, JdbcTimes.toDb(invitedAt), JdbcTimes.toDb(expiresAt))
                .update(keys, "invitation_id");
        return keys.getKeyAs(Number.class).longValue();
    }

    public void end(long invitationId, String state, Instant endedAt, Long completedUserId) {
        jdbc.sql("UPDATE invitations SET state = ?, ended_at = ?, completed_user_id = ? WHERE invitation_id = ?")
                .params(state, JdbcTimes.toDb(endedAt), completedUserId, invitationId)
                .update();
    }

    public void replaceToken(long invitationId, byte[] tokenHash, Instant expiresAt) {
        jdbc.sql("UPDATE invitations SET token_hash = ?, expires_at = ?, send_result = 'PENDING'"
                        + " WHERE invitation_id = ?")
                .params(tokenHash, JdbcTimes.toDb(expiresAt), invitationId)
                .update();
    }

    /** 送信の結果を書く（そのときのトークンのハッシュが同じで、まだ送信中のときだけ）。 */
    public void recordSendResult(long invitationId, byte[] tokenHash, String result) {
        jdbc.sql("UPDATE invitations SET send_result = ? WHERE invitation_id = ? AND token_hash = ?"
                        + " AND send_result = 'PENDING'")
                .params(result, invitationId, tokenHash)
                .update();
    }

    public Optional<ListedInvitation> findListed(long invitationId) {
        return jdbc.sql("SELECT i.invitation_id, i.email, i.language, i.token_hash, i.invited_by_user_id,"
                        + " i.invited_at, i.expires_at, i.send_result, i.state, i.ended_at, i.completed_user_id,"
                        + " u.display_name FROM invitations i LEFT JOIN users u ON u.user_id = i.invited_by_user_id"
                        + " WHERE i.invitation_id = ?")
                .param(invitationId)
                .query((rs, n) -> new ListedInvitation(map(rs, n), rs.getString("display_name")))
                .optional();
    }

    public long countPending() {
        return jdbc.sql("SELECT COUNT(*) FROM invitations WHERE state = 'PENDING'")
                .query(Long.class)
                .single();
    }

    public List<ListedInvitation> listPending(int page) {
        return jdbc.sql("SELECT i.invitation_id, i.email, i.language, i.token_hash, i.invited_by_user_id,"
                        + " i.invited_at, i.expires_at, i.send_result, i.state, i.ended_at, i.completed_user_id,"
                        + " u.display_name FROM invitations i LEFT JOIN users u ON u.user_id = i.invited_by_user_id"
                        + " WHERE i.state = 'PENDING' ORDER BY i.invited_at DESC, i.invitation_id DESC"
                        + " OFFSET ? ROWS FETCH NEXT " + PageParam.SIZE + " ROWS ONLY")
                .param(PageParam.offset(page))
                .query((rs, n) -> new ListedInvitation(map(rs, n), rs.getString("display_name")))
                .list();
    }

    /** 一覧の並びでの位置（1 始まり）。 */
    public long positionOf(InvitationRecord invitation) {
        return jdbc.sql("SELECT COUNT(*) FROM invitations WHERE state = 'PENDING' AND (invited_at > ?"
                                + " OR (invited_at = ? AND invitation_id > ?))")
                        .params(
                                JdbcTimes.toDb(invitation.invitedAt()),
                                JdbcTimes.toDb(invitation.invitedAt()),
                                invitation.invitationId())
                        .query(Long.class)
                        .single()
                + 1;
    }

    /** 終わった招待を最大 limit 行消す。 */
    public int deleteEndedBefore(Instant boundary, int limit) {
        return jdbc.sql("DELETE FROM invitations WHERE invitation_id IN (SELECT invitation_id FROM invitations"
                        + " WHERE state IN ('COMPLETED', 'CANCELLED', 'REPLACED') AND ended_at <= ?"
                        + " ORDER BY invitation_id FETCH FIRST " + limit + " ROWS ONLY)")
                .param(JdbcTimes.toDb(boundary))
                .update();
    }

    /** 期限切れの招待中を最大 limit 行消す。 */
    public int deleteExpiredPendingBefore(Instant boundary, int limit) {
        return jdbc.sql("DELETE FROM invitations WHERE invitation_id IN (SELECT invitation_id FROM invitations"
                        + " WHERE state = 'PENDING' AND expires_at <= ? ORDER BY invitation_id FETCH FIRST " + limit
                        + " ROWS ONLY)")
                .param(JdbcTimes.toDb(boundary))
                .update();
    }
}
