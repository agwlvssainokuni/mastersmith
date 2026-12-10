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

import static cherry.mastersmith.support.AuthHttp.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.AuthHttp.Session;
import cherry.mastersmith.support.HttpTestClient;
import cherry.mastersmith.support.MutableClock;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@WebIntegrationTest
class AdminAreaIT {

    @LocalServerPort
    int port;

    @Autowired
    TestUsers users;

    @Autowired
    MutableClock clock;

    @Autowired
    JdbcClient jdbc;

    HttpTestClient http;

    /** テストの始めの監査の行の番号の最大（これより後の行だけを見る。ほかのテストの行は消さない）。 */
    long startId;

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
        clock.reset();
        startId = jdbc.sql("SELECT COALESCE(MAX(audit_event_id), 0) FROM audit_events")
                .query(Long.class)
                .single();
    }

    private List<Map<String, Object>> denials() {
        return jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'ACCESS_DENIED' AND audit_event_id > ?"
                        + " ORDER BY audit_event_id")
                .param(startId)
                .query()
                .listOfRows();
    }

    private void assertCode(HttpResponse<String> r, int status, String code) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        assertThat(r.body()).contains("\"code\":\"" + code + "\"");
    }

    @Test
    void anonymousAndInvalidTokensAreAudited() {
        assertCode(http.get("/api/admin/check?x=1"), 401, "AUTHENTICATION_REQUIRED");
        assertCode(http.get("/api/admin/check", bearer("abc")), 401, "AUTHENTICATION_REQUIRED");
        List<Map<String, Object>> rows = denials();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get("FAILURE_REASON")).isEqualTo("TOKEN_MISSING");
        assertThat(rows.get(0).get("REQUEST_PATH")).isEqualTo("/api/admin/check");
        assertThat(rows.get(0).get("RESULT")).isEqualTo("FAILURE");
        assertThat(rows.get(0).get("ENTERED_EMAIL")).isNull();
        assertThat(rows.get(1).get("FAILURE_REASON")).isEqualTo("TOKEN_MALFORMED");
        assertThat(rows.get(1).get("REQUEST_PATH")).isEqualTo("/api/admin/check");
        assertThat(rows.get(1).get("RESULT")).isEqualTo("FAILURE");
        assertThat(rows.get(1).get("ENTERED_EMAIL")).isNull();
    }

    @Test
    void outsideAdminAreaIsNotAudited() {
        assertThat(http.get("/api/me/preferences").statusCode()).isEqualTo(401);
        assertThat(denials()).isEmpty();
    }

    @Test
    void nonAdminGets403WithEmailInAudit() {
        String email = TestUsers.uniqueEmail("plain");
        users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        var r = http.get("/api/admin/users?q=a", bearer(s.accessToken()));
        assertCode(r, 403, "ACCESS_DENIED");
        assertCode(http.get("/api/admin", bearer(s.accessToken())), 403, "ACCESS_DENIED");
        assertThat(http.get("/api/Admin/check", bearer(s.accessToken())).statusCode())
                .isEqualTo(404);
        List<Map<String, Object>> rows = denials();
        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst().get("FAILURE_REASON")).isEqualTo("NOT_ADMIN");
        assertThat(rows.getFirst().get("ENTERED_EMAIL")).isEqualTo(email);
        assertThat(rows.getFirst().get("REQUEST_PATH")).isEqualTo("/api/admin/users");
        // 領域の根 /api/admin も管理の領域で（AUTH-091・SEC-005）、拒否の監査は同じ形（AUTH-110・SEC-025）。
        assertThat(rows.get(1).get("FAILURE_REASON")).isEqualTo("NOT_ADMIN");
        assertThat(rows.get(1).get("RESULT")).isEqualTo("FAILURE");
        assertThat(rows.get(1).get("ENTERED_EMAIL")).isEqualTo(email);
        assertThat(rows.get(1).get("REQUEST_PATH")).isEqualTo("/api/admin");
    }

    @Test
    void adminFlagIsReadPerRequest() {
        String email = TestUsers.uniqueEmail("flip");
        long id = users.create(email, true);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        assertThat(http.get("/api/admin/check", bearer(s.accessToken())).statusCode())
                .isEqualTo(204);
        users.setAdmin(id, false);
        assertThat(http.get("/api/admin/check", bearer(s.accessToken())).statusCode())
                .isEqualTo(403);
        users.setAdmin(id, true);
        assertThat(http.get("/api/admin/check", bearer(s.accessToken())).statusCode())
                .isEqualTo(204);
        assertThat(denials()).hasSize(1);
    }

    @Test
    void expiredAndSuspendedAreNotAudited() {
        String email = TestUsers.uniqueEmail("exp");
        long id = users.create(email, true);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        users.setSuspended(id, true);
        assertCode(http.get("/api/admin/check", bearer(s.accessToken())), 401, "AUTHENTICATION_REQUIRED");
        users.setSuspended(id, false);
        clock.advance(Duration.ofMinutes(6));
        assertCode(http.get("/api/admin/check", bearer(s.accessToken())), 401, "AUTHENTICATION_REQUIRED");
        assertThat(denials()).isEmpty();
    }
}
