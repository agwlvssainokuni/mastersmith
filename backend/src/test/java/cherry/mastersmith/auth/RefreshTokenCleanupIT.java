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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.common.persistence.JdbcTimes;
import cherry.mastersmith.support.MutableClock;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@WebIntegrationTest
class RefreshTokenCleanupIT {

    @Autowired
    RefreshTokenCleanup cleanup;

    @Autowired
    TestUsers users;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private void insert(long userId, Instant expiresAt, int n) {
        for (int i = 0; i < n; i++) {
            jdbc.sql("INSERT INTO refresh_tokens (user_id, token_hash, issued_at, expires_at) VALUES (?, ?, ?, ?)")
                    .params(
                            userId,
                            RefreshTokens.hash(RefreshTokens.newValue()),
                            JdbcTimes.toDb(expiresAt),
                            JdbcTimes.toDb(expiresAt))
                    .update();
        }
    }

    @Test
    void deletesRowsExpiredBeyondRetentionInBatches() {
        clock.reset();
        jdbc.sql("DELETE FROM refresh_tokens").update();
        long userId = users.create(TestUsers.uniqueEmail("cleanup"), false);
        Instant now = clock.instant();
        insert(userId, now.minus(Duration.ofDays(8)), 2500);
        insert(userId, now.minus(Duration.ofDays(6)), 3);
        insert(userId, now.plus(Duration.ofHours(1)), 2);
        assertThat(cleanup.run()).isEqualTo(2500);
        Long left = jdbc.sql("SELECT COUNT(*) FROM refresh_tokens")
                .query(Long.class)
                .single();
        assertThat(left).isEqualTo(5);
    }
}
