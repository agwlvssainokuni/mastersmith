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

package cherry.mastersmith.auth;

import cherry.mastersmith.common.persistence.JdbcTimes;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** リフレッシュトークン（{@code refresh_tokens}。ハッシュだけを保存する。IDB-011）。 */
@Repository
public class RefreshTokenRepository {

    /** 保存した行。 */
    public record RefreshTokenRow(long tokenId, long userId, Instant expiresAt, Instant revokedAt) {}

    private final JdbcClient jdbc;

    public RefreshTokenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(long userId, byte[] tokenHash, Instant issuedAt, Instant expiresAt) {
        jdbc.sql("INSERT INTO refresh_tokens (user_id, token_hash, issued_at, expires_at) VALUES (?, ?, ?, ?)")
                .params(userId, tokenHash, JdbcTimes.toDb(issuedAt), JdbcTimes.toDb(expiresAt))
                .update();
    }

    public Optional<RefreshTokenRow> findByHash(byte[] tokenHash) {
        return jdbc.sql("SELECT token_id, user_id, expires_at, revoked_at FROM refresh_tokens WHERE token_hash = ?")
                .param(tokenHash)
                .query((rs, n) -> new RefreshTokenRow(
                        rs.getLong("token_id"),
                        rs.getLong("user_id"),
                        JdbcTimes.fromDb(rs, "expires_at"),
                        JdbcTimes.fromDb(rs, "revoked_at")))
                .optional();
    }

    /** まだ無効でなければ無効にする。自分が無効にできたら true。 */
    public boolean revokeIfActive(long tokenId, Instant now) {
        return jdbc.sql("UPDATE refresh_tokens SET revoked_at = ? WHERE token_id = ? AND revoked_at IS NULL")
                        .params(JdbcTimes.toDb(now), tokenId)
                        .update()
                == 1;
    }

    /** 利用者のまだ無効でないトークンをすべて無効にする。 */
    public int revokeAllForUser(long userId, Instant now) {
        return jdbc.sql("UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL")
                .params(JdbcTimes.toDb(now), userId)
                .update();
    }

    /** 有効期限が {@code threshold} より前の行を最大 {@code limit} 行消す。 */
    public int deleteExpiredBefore(Instant threshold, int limit) {
        return jdbc.sql("DELETE FROM refresh_tokens WHERE token_id IN (SELECT token_id FROM refresh_tokens"
                        + " WHERE expires_at < ? ORDER BY token_id FETCH FIRST " + limit + " ROWS ONLY)")
                .param(JdbcTimes.toDb(threshold))
                .update();
    }
}
