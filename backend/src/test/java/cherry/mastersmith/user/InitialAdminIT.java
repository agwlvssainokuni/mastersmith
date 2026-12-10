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
package cherry.mastersmith.user;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.HttpTestClient;
import cherry.mastersmith.support.WebIntegrationTest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

@WebIntegrationTest
@TestPropertySource(
        properties = {
            "mastersmith.auth.initial-admin-email= Admin@Example.com ",
            "mastersmith.auth.initial-admin-password=initial-admin-pass",
        })
@ExtendWith(OutputCaptureExtension.class)
class InitialAdminIT {

    static final String EMAIL = "admin@example.com";

    @LocalServerPort
    int port;

    @Autowired
    InitialAdminInitializer initializer;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordHasher hasher;

    HttpTestClient http;

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
    }

    private long count(String type) {
        return jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE event_type = ?")
                .param(type)
                .query(Long.class)
                .single();
    }

    private Map<String, Object> admin() {
        return jdbc.sql("SELECT * FROM users WHERE email = ?")
                .param(EMAIL)
                .query()
                .singleRow();
    }

    @Test
    void createdAtStartupAndNotDuplicated(CapturedOutput output) {
        Map<String, Object> row = admin();
        assertThat(row.get("ADMIN_FLAG")).isEqualTo(true);
        assertThat(row.get("DISPLAY_NAME")).isEqualTo(EMAIL);
        assertThat(row.get("LANGUAGE")).isEqualTo("ja");
        long created = count("INITIAL_ADMIN_CREATED");
        assertThat(created).isEqualTo(1);
        Map<String, Object> audit = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'INITIAL_ADMIN_CREATED'")
                .query()
                .singleRow();
        assertThat(audit.get("SOURCE_IP")).isEqualTo("system");
        assertThat(audit.get("TARGET_USER_ID")).isEqualTo(row.get("USER_ID"));

        initializer.run();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM users WHERE email = ?")
                        .param(EMAIL)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(count("INITIAL_ADMIN_CREATED")).isEqualTo(1);
        // run() の再実行のログ（既にいるため作らなかった INFO）。起動の時の作成のログは、出力の取り込みが
        // テストのメソッドの間だけなので、ここでは見ない（InitialAdminFailureTest が logback で直接確かめる）。
        assertThat(output.getAll())
                .contains("a***@example.com")
                .doesNotContain("initial-admin-pass")
                .doesNotContain("\"" + EMAIL + "\"");
    }

    @Test
    void rescuesSuspendedNonAdminWithChangedPassword(CapturedOutput output) {
        long id = ((Number) admin().get("USER_ID")).longValue();
        var session = AuthHttp.loginOk(http, EMAIL, "initial-admin-pass");
        jdbc.sql("UPDATE users SET suspended = TRUE, admin_flag = FALSE, password_hash = ? WHERE user_id = ?")
                .params(hasher.hash("another-password-1"), id)
                .update();
        // ロック中にしておく（救済で失敗回数 0・ロックなしに戻すことを見る。AUTH-072・AUTH-085）
        jdbc.sql("UPDATE login_attempt_states SET consecutive_failures = 5, locked_until = ? WHERE subject_id = ?")
                .params(OffsetDateTime.now(ZoneOffset.UTC).plusDays(1), id)
                .update();
        long before = count("INITIAL_ADMIN_RESCUED");

        initializer.run();

        Map<String, Object> row = admin();
        assertThat(row.get("SUSPENDED")).isEqualTo(false);
        assertThat(row.get("ADMIN_FLAG")).isEqualTo(true);
        assertThat(count("INITIAL_ADMIN_RESCUED")).isEqualTo(before + 1);
        String kind = jdbc.sql("SELECT rejection_kind FROM audit_events WHERE event_type = 'INITIAL_ADMIN_RESCUED'"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .query(String.class)
                .single();
        assertThat(kind).isEqualTo("SUSPENDED+NO_ADMIN+PASSWORD");
        Map<String, Object> attempt = jdbc.sql(
                        "SELECT consecutive_failures, locked_until FROM login_attempt_states WHERE subject_id = ?")
                .param(id)
                .query()
                .singleRow();
        assertThat(attempt.get("CONSECUTIVE_FAILURES")).isEqualTo(0);
        assertThat(attempt.get("LOCKED_UNTIL")).isNull();
        assertThat(AuthHttp.refresh(http, session.refreshCookie()).statusCode()).isEqualTo(401);
        assertThat(AuthHttp.login(http, EMAIL, "initial-admin-pass").statusCode())
                .isEqualTo(200);
        assertThat(output.getAll()).contains("a***@example.com").doesNotContain("initial-admin-pass");
    }
}
