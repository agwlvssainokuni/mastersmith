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

import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.HttpTestClient;
import cherry.mastersmith.support.MutableClock;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@WebIntegrationTest
class LoginLockIT {

    static final String WRONG = "wrong-password-xyz";

    @LocalServerPort
    int port;

    @Autowired
    TestUsers users;

    @Autowired
    MutableClock clock;

    @Autowired
    JdbcClient jdbc;

    HttpTestClient http;

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
        clock.reset();
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    private int login(String email, String password) {
        return AuthHttp.login(http, email, password).statusCode();
    }

    /** 本文から要求ごとに変わる instance・traceId を除いたもの。 */
    private static ObjectNode bodyWithoutVolatile(HttpResponse<String> response) {
        ObjectNode body = (ObjectNode) JsonMapper.builder().build().readTree(response.body());
        body.remove(List.of("instance", "traceId"));
        return body;
    }

    private Map<String, Object> state(long userId) {
        return jdbc.sql("SELECT consecutive_failures, locked_until FROM login_attempt_states WHERE subject_id = ?")
                .param(userId)
                .query()
                .singleRow();
    }

    private String lastReason(String email) {
        return jdbc.sql("SELECT failure_reason FROM audit_events WHERE entered_email = ?"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .param(email)
                .query(String.class)
                .single();
    }

    @Test
    void locksAfterThresholdAndUnlocksAfterDuration() {
        String email = TestUsers.uniqueEmail("lock");
        long id = users.create(email, false);
        for (int i = 0; i < 4; i++) {
            assertThat(login(email, WRONG)).isEqualTo(401);
        }
        assertThat(state(id).get("CONSECUTIVE_FAILURES")).isEqualTo(4);
        assertThat(state(id).get("LOCKED_UNTIL")).isNull();
        Instant t = clock.instant();
        HttpResponse<String> mismatch = AuthHttp.login(http, email, WRONG);
        assertThat(mismatch.statusCode()).isEqualTo(401);
        assertThat(lastReason(email)).isEqualTo("PASSWORD_MISMATCH");
        assertThat(state(id).get("LOCKED_UNTIL")).isNotNull();

        clock.set(t.plus(Duration.ofMinutes(30)).minusSeconds(1));
        // ロック中の失敗は、パスワードの誤りと同じ 401 AUTHENTICATION_FAILED（AUTH-022・AUTH-075）。
        // 本文は instance・traceId を除いて同じで、Set-Cookie も付けない。
        HttpResponse<String> locked = AuthHttp.login(http, email, TestUsers.PASSWORD);
        assertThat(locked.statusCode()).isEqualTo(401);
        assertThat(locked.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(bodyWithoutVolatile(locked).get("code").asString()).isEqualTo("AUTHENTICATION_FAILED");
        assertThat(bodyWithoutVolatile(locked)).isEqualTo(bodyWithoutVolatile(mismatch));
        assertThat(lastReason(email)).isEqualTo("ACCOUNT_LOCKED");
        assertThat(state(id).get("CONSECUTIVE_FAILURES")).isEqualTo(5);

        clock.set(t.plus(Duration.ofMinutes(30)));
        assertThat(login(email, TestUsers.PASSWORD)).isEqualTo(200);
        assertThat(state(id).get("CONSECUTIVE_FAILURES")).isEqualTo(0);
        assertThat(state(id).get("LOCKED_UNTIL")).isNull();
    }

    @Test
    void wrongPasswordRightAfterUnlockCountsFromOne() {
        String email = TestUsers.uniqueEmail("relock");
        long id = users.create(email, false);
        for (int i = 0; i < 5; i++) {
            login(email, WRONG);
        }
        clock.advance(Duration.ofMinutes(30));
        assertThat(login(email, WRONG)).isEqualTo(401);
        assertThat(state(id).get("CONSECUTIVE_FAILURES")).isEqualTo(1);
        assertThat(state(id).get("LOCKED_UNTIL")).isNull();
    }

    @Test
    void successResetsCount() {
        String email = TestUsers.uniqueEmail("reset");
        long id = users.create(email, false);
        for (int i = 0; i < 4; i++) {
            login(email, WRONG);
        }
        assertThat(login(email, TestUsers.PASSWORD)).isEqualTo(200);
        for (int i = 0; i < 4; i++) {
            login(email, WRONG);
        }
        assertThat(state(id).get("LOCKED_UNTIL")).isNull();
    }

    @Test
    void unknownEmailNeverLocksAnyone() {
        String nobody = TestUsers.uniqueEmail("ghost");
        for (int i = 0; i < 10; i++) {
            assertThat(login(nobody, WRONG)).isEqualTo(401);
        }
        Long locked = jdbc.sql("SELECT COUNT(*) FROM login_attempt_states WHERE subject_id < 0 AND"
                        + " (consecutive_failures <> 0 OR locked_until IS NOT NULL)")
                .query(Long.class)
                .single();
        assertThat(locked).isZero();
        Long count = jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE entered_email = ?")
                .param(nobody)
                .query(Long.class)
                .single();
        assertThat(count).isEqualTo(10);
    }

    @Test
    void suspendedUserFailuresDoNotChangeCount() {
        String email = TestUsers.uniqueEmail("susp");
        long id = users.create(email, false);
        for (int i = 0; i < 3; i++) {
            login(email, WRONG);
        }
        users.setSuspended(id, true);
        assertThat(login(email, WRONG)).isEqualTo(401);
        assertThat(state(id).get("CONSECUTIVE_FAILURES")).isEqualTo(3);
        users.setSuspended(id, false);
        assertThat(login(email, TestUsers.PASSWORD)).isEqualTo(200);
    }

    @Test
    void missingAttemptRowIsCreatedOnLogin() {
        String email = TestUsers.uniqueEmail("norow");
        long id = users.create(email, false);
        jdbc.sql("DELETE FROM login_attempt_states WHERE subject_id = ?")
                .param(id)
                .update();
        assertThat(login(email, WRONG)).isEqualTo(401);
        assertThat(state(id).get("CONSECUTIVE_FAILURES")).isEqualTo(1);
    }
}
