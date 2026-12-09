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
import cherry.mastersmith.common.persistence.RowLocks;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** ログインの連続失敗とロックの状態（{@code login_attempt_states}。IDB-010）。 */
@Repository
public class LoginAttemptRepository {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** ダミーの行の数（ID は -1〜-8）。 */
    static final int DUMMY_ROWS = 8;

    /** 排他つきで読んだ状態。 */
    public record LoginAttemptState(long subjectId, int consecutiveFailures, Instant lockedUntil) {}

    private final JdbcClient jdbc;
    private final RowLocks rowLocks;

    public LoginAttemptRepository(JdbcClient jdbc, RowLocks rowLocks) {
        this.jdbc = jdbc;
        this.rowLocks = rowLocks;
    }

    /** 行が無ければ作る（失敗回数 0）。同時に作られたときは「既にある」とみなす。 */
    public void ensure(long subjectId) {
        jdbc.sql("MERGE INTO login_attempt_states t USING (VALUES (CAST(? AS BIGINT))) s(id)"
                        + " ON t.subject_id = s.id WHEN NOT MATCHED THEN"
                        + " INSERT (subject_id, consecutive_failures, locked_until) VALUES (s.id, 0, NULL)")
                .param(subjectId)
                .update();
    }

    /** 排他つきで読む（待ちの上限 3 秒）。 */
    public Optional<LoginAttemptState> lock(long subjectId) {
        return rowLocks.withLockTimeout(() -> jdbc.sql("SELECT subject_id, consecutive_failures, locked_until"
                        + " FROM login_attempt_states WHERE subject_id = ? FOR UPDATE")
                .param(subjectId)
                .query((rs, n) -> new LoginAttemptState(
                        rs.getLong("subject_id"),
                        rs.getInt("consecutive_failures"),
                        JdbcTimes.fromDb(rs, "locked_until")))
                .optional());
    }

    /** ほかの試みが排他していないダミーの行を選んで排他つきで読む。すべて持たれていれば乱数で選んだ行を待つ。 */
    public LoginAttemptState lockDummy() {
        Optional<LoginAttemptState> free = rowLocks.withLockTimeout(() -> jdbc.sql(
                        "SELECT subject_id, consecutive_failures, locked_until FROM login_attempt_states"
                                + " WHERE subject_id < 0 ORDER BY subject_id FETCH FIRST 1 ROWS ONLY"
                                + " FOR UPDATE SKIP LOCKED")
                .query((rs, n) -> new LoginAttemptState(
                        rs.getLong("subject_id"),
                        rs.getInt("consecutive_failures"),
                        JdbcTimes.fromDb(rs, "locked_until")))
                .optional());
        if (free.isPresent()) {
            return free.get();
        }
        long id = -1L - RANDOM.nextInt(DUMMY_ROWS);
        return lock(id).orElseThrow();
    }

    /** 状態を書く。 */
    public void update(long subjectId, int consecutiveFailures, Instant lockedUntil) {
        jdbc.sql("UPDATE login_attempt_states SET consecutive_failures = ?, locked_until = ? WHERE subject_id = ?")
                .params(consecutiveFailures, JdbcTimes.toDb(lockedUntil), subjectId)
                .update();
    }

    /** 失敗回数を 0・ロックなしに戻す（行が無ければ作る）。 */
    public void reset(long subjectId) {
        ensure(subjectId);
        update(subjectId, 0, null);
    }
}
