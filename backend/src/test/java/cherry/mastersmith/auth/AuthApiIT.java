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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebIntegrationTest
class AuthApiIT {

    @LocalServerPort
    int port;

    @Autowired
    TestUsers users;

    @Autowired
    MutableClock clock;

    @Autowired
    JdbcClient jdbc;

    HttpTestClient http;
    final JsonMapper mapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
        clock.reset();
    }

    @AfterEach
    void tearDown() {
        clock.reset();
    }

    private JsonNode json(HttpResponse<String> response) {
        return mapper.readTree(response.body());
    }

    /** 誤りの応答の状態コードと code を確かめる。 */
    private void assertProblem(HttpResponse<String> r, int status, String code) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        assertThat(json(r).get("code").asString()).isEqualTo(code);
    }

    private long auditCount(String type, String email) {
        return jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE event_type = ? AND entered_email = ?")
                .params(type, email)
                .query(Long.class)
                .single();
    }

    private Map<String, Object> lastAudit(String type, String email) {
        return jdbc.sql("SELECT * FROM audit_events WHERE event_type = ? AND entered_email = ?"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .params(type, email)
                .query()
                .singleRow();
    }

    @Test
    void loginSucceedsWithCookieAndAudit() {
        String email = TestUsers.uniqueEmail("login");
        users.create(email, false);
        HttpResponse<String> response = AuthHttp.login(http, "  " + email.toUpperCase() + " ", TestUsers.PASSWORD);
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("accessToken").asString()).isNotBlank();
        assertThat(body.get("expiresAt").asString()).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
        assertThat(body.get("user").get("email").asString()).isEqualTo(email);
        assertThat(body.get("user").get("admin").asBoolean()).isFalse();
        assertThat(body.get("user").get("theme").asString()).isEqualTo("system");
        String setCookie = response.headers().allValues("Set-Cookie").getFirst();
        assertThat(setCookie)
                .startsWith("mastersmith_refresh=")
                .contains("Path=/api/auth/session")
                .contains("Max-Age=86400")
                .contains("Secure")
                .contains("HttpOnly")
                .contains("SameSite=Strict")
                .doesNotContain("Domain");
        assertThat(AuthHttp.refreshCookieValue(response)).hasSize(43);
        assertThat(auditCount("LOGIN_SUCCEEDED", email)).isEqualTo(1);
    }

    @Test
    void loginFailuresLookTheSame() {
        String email = TestUsers.uniqueEmail("fail");
        users.create(email, false);
        HttpResponse<String> wrong = AuthHttp.login(http, email, "wrong-password-123");
        String nobody = TestUsers.uniqueEmail("nobody");
        HttpResponse<String> missing = AuthHttp.login(http, nobody, "wrong-password-123");
        for (HttpResponse<String> r : List.of(wrong, missing)) {
            assertThat(r.statusCode()).isEqualTo(401);
            assertThat(r.headers().firstValue("Set-Cookie")).isEmpty();
            assertThat(json(r).get("code").asString()).isEqualTo("AUTHENTICATION_FAILED");
        }
        JsonNode a = json(wrong);
        JsonNode b = json(missing);
        ((tools.jackson.databind.node.ObjectNode) a).remove(List.of("instance", "traceId"));
        ((tools.jackson.databind.node.ObjectNode) b).remove(List.of("instance", "traceId"));
        assertThat(a).isEqualTo(b);
        assertThat(lastAudit("LOGIN_FAILED", email).get("FAILURE_REASON")).isEqualTo("PASSWORD_MISMATCH");
        Map<String, Object> row = lastAudit("LOGIN_FAILED", nobody);
        assertThat(row.get("FAILURE_REASON")).isEqualTo("USER_NOT_FOUND");
        assertThat(row.get("REQUEST_PATH")).isNull();
    }

    @Test
    void loginValidationErrors() {
        HttpResponse<String> r = http.send(
                "POST",
                "/api/auth/login",
                "{\"email\":\"   \",\"password\":\"\"}",
                Map.of("Content-Type", "application/json"));
        assertThat(r.statusCode()).isEqualTo(400);
        JsonNode body = json(r);
        assertThat(body.get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(body.get("fieldErrors").toString())
                .isEqualTo(
                        "[{\"field\":\"email\",\"reason\":\"REQUIRED\"},{\"field\":\"password\",\"reason\":\"REQUIRED\"}]");
        assertThat(http.send("POST", "/api/auth/login", "{\"email\":", Map.of("Content-Type", "application/json"))
                        .statusCode())
                .isEqualTo(400);
        assertThat(json(http.send("POST", "/api/auth/login", "{\"email\":", Map.of("Content-Type", "application/json")))
                        .get("code")
                        .asString())
                .isEqualTo("MALFORMED_REQUEST");
        assertProblem(
                http.send("POST", "/api/auth/login", "x", Map.of("Content-Type", "text/plain")),
                415,
                "UNSUPPORTED_MEDIA_TYPE");
        HttpResponse<String> get = http.get("/api/auth/login");
        assertThat(get.statusCode()).isEqualTo(405);
        assertThat(json(get).get("code").asString()).isEqualTo("METHOD_NOT_ALLOWED");
        assertThat(get.headers().firstValue("Allow"))
                .hasValueSatisfying(v -> assertThat(v).contains("POST"));
    }

    @Test
    void passwordOver72BytesCountsAsMismatch() {
        String email = TestUsers.uniqueEmail("long");
        users.create(email, false);
        assertProblem(AuthHttp.login(http, email, "a".repeat(73)), 401, "AUTHENTICATION_FAILED");
        assertThat(lastAudit("LOGIN_FAILED", email).get("FAILURE_REASON")).isEqualTo("PASSWORD_MISMATCH");
    }

    @Test
    void refreshRotatesAndRejectsReuse() {
        String email = TestUsers.uniqueEmail("refresh");
        users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        HttpResponse<String> r1 = AuthHttp.refresh(http, s.refreshCookie());
        assertThat(r1.statusCode()).isEqualTo(200);
        String c2 = AuthHttp.refreshCookieValue(r1);
        assertThat(c2).isNotEqualTo(s.refreshCookie());
        HttpResponse<String> reuse = AuthHttp.refresh(http, s.refreshCookie());
        assertThat(reuse.statusCode()).isEqualTo(401);
        assertThat(json(reuse).get("code").asString()).isEqualTo("REFRESH_FAILED");
        assertThat(reuse.headers().allValues("Set-Cookie").getFirst()).contains("Max-Age=0");
        // 再利用を検知しても断るだけで、ほかのリフレッシュトークン（回転で得た c2）は無効にしない（AUTH-029・注 N2）。
        assertThat(AuthHttp.refresh(http, c2).statusCode()).isEqualTo(200);
        assertProblem(AuthHttp.refresh(http, null), 401, "REFRESH_FAILED");
        assertProblem(AuthHttp.refresh(http, "unknown-value"), 401, "REFRESH_FAILED");
    }

    @Test
    void refreshIgnoresExpiredAccessToken() {
        String email = TestUsers.uniqueEmail("ignore");
        users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        clock.advance(Duration.ofMinutes(10));
        HttpResponse<String> r = http.send(
                "POST",
                "/api/auth/session/refresh",
                null,
                Map.of(
                        "Origin", http.baseUrl(),
                        "Cookie", "mastersmith_refresh=" + s.refreshCookie(),
                        "Authorization", "Bearer " + s.accessToken()));
        assertThat(r.statusCode()).isEqualTo(200);
    }

    @Test
    void refreshExpiresExactlyAtTtl() {
        String email = TestUsers.uniqueEmail("ttl");
        users.create(email, false);
        Session a = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        Session b = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        clock.advance(Duration.ofHours(24).minusSeconds(1));
        assertThat(AuthHttp.refresh(http, a.refreshCookie()).statusCode()).isEqualTo(200);
        clock.advance(Duration.ofSeconds(1));
        assertProblem(AuthHttp.refresh(http, b.refreshCookie()), 401, "REFRESH_FAILED");
    }

    @Test
    void refreshRequiresSameOrigin() {
        String email = TestUsers.uniqueEmail("origin");
        users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        HttpResponse<String> noOrigin = http.send(
                "POST",
                "/api/auth/session/refresh",
                null,
                Map.of("Cookie", "mastersmith_refresh=" + s.refreshCookie()));
        assertThat(noOrigin.statusCode()).isEqualTo(403);
        assertThat(json(noOrigin).get("code").asString()).isEqualTo("ORIGIN_NOT_ALLOWED");
        assertThat(noOrigin.headers().firstValue("Set-Cookie")).isEmpty();
        HttpResponse<String> evil = http.send(
                "POST",
                "/api/auth/session/logout",
                null,
                Map.of("Origin", "http://evil.example.com", "Cookie", "mastersmith_refresh=" + s.refreshCookie()));
        assertProblem(evil, 403, "ORIGIN_NOT_ALLOWED");
        HttpResponse<String> upper = http.send(
                "POST",
                "/api/auth/session/refresh",
                null,
                Map.of("Origin", http.baseUrl().toUpperCase(), "Cookie", "mastersmith_refresh=" + s.refreshCookie()));
        assertThat(upper.statusCode()).isEqualTo(200);
    }

    @Test
    void concurrentRefreshLetsExactlyOneWin() throws Exception {
        String email = TestUsers.uniqueEmail("race");
        users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var f1 = CompletableFuture.supplyAsync(() -> AuthHttp.refresh(http, s.refreshCookie()), executor);
            var f2 = CompletableFuture.supplyAsync(() -> AuthHttp.refresh(http, s.refreshCookie()), executor);
            HttpResponse<String> r1 = f1.get();
            HttpResponse<String> r2 = f2.get();
            List<Integer> statuses = List.of(r1.statusCode(), r2.statusCode());
            assertThat(statuses).containsExactlyInAnyOrder(200, 401);
            HttpResponse<String> loser = r1.statusCode() == 401 ? r1 : r2;
            assertThat(json(loser).get("code").asString()).isEqualTo("REFRESH_FAILED");
        }
    }

    @Test
    void logoutRevokesOnlyThatCookie() {
        String email = TestUsers.uniqueEmail("logout");
        long userId = users.create(email, true);
        Session a = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        Session b = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        HttpResponse<String> out = AuthHttp.logout(http, a.refreshCookie());
        assertThat(out.statusCode()).isEqualTo(204);
        assertThat(out.headers().allValues("Set-Cookie").getFirst()).contains("Max-Age=0");
        assertThat(auditCount("LOGGED_OUT", email)).isEqualTo(1);
        assertProblem(AuthHttp.refresh(http, a.refreshCookie()), 401, "REFRESH_FAILED");
        assertThat(http.get("/api/admin/check", bearer(a.accessToken())).statusCode())
                .isEqualTo(204);
        assertThat(AuthHttp.logout(http, a.refreshCookie()).statusCode()).isEqualTo(204);
        assertThat(AuthHttp.logout(http, null).statusCode()).isEqualTo(204);
        assertThat(auditCount("LOGGED_OUT", email)).isEqualTo(1);
        assertThat(AuthHttp.refresh(http, b.refreshCookie()).statusCode()).isEqualTo(200);
        assertThat(userId).isPositive();
    }

    @Test
    void accessTokenValidation() {
        String email = TestUsers.uniqueEmail("token");
        long userId = users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        assertProblem(http.get("/api/admin/check", bearer(s.accessToken())), 403, "ACCESS_DENIED");
        clock.advance(Duration.ofMinutes(5).minusSeconds(1));
        assertProblem(http.get("/api/admin/check", bearer(s.accessToken())), 403, "ACCESS_DENIED");
        clock.advance(Duration.ofSeconds(1));
        assertProblem(http.get("/api/admin/check", bearer(s.accessToken())), 401, "AUTHENTICATION_REQUIRED");
        clock.reset();
        assertProblem(http.get("/api/me/preferences?access_token=" + s.accessToken()), 401, "AUTHENTICATION_REQUIRED");

        String[] parts = s.accessToken().split("\\.");
        String tamperedPayload = java.util.Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(("{\"sub\":\"" + (userId + 1000) + "\",\"iat\":1,\"exp\":9999999999}").getBytes());
        String tampered = parts[0] + "." + tamperedPayload + "." + parts[2];
        String none = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes())
                + "." + parts[1] + ".";
        for (String bad : List.of("abc", tampered, none)) {
            HttpResponse<String> r = http.get("/api/appearance-x", bearer(bad));
            assertThat(r.statusCode()).as(bad).isEqualTo(401);
            assertThat(json(r).get("code").asString()).isEqualTo("AUTHENTICATION_REQUIRED");
        }
        // 認証を求めない道でも、壊れたトークンなら 401
        assertProblem(http.get("/api/problems/not-found", bearer("abc")), 401, "AUTHENTICATION_REQUIRED");

        users.setSuspended(userId, true);
        assertProblem(http.get("/api/me/preferences", bearer(s.accessToken())), 401, "AUTHENTICATION_REQUIRED");
        assertProblem(AuthHttp.login(http, email, TestUsers.PASSWORD), 401, "AUTHENTICATION_FAILED");
        assertThat(lastAudit("LOGIN_FAILED", email).get("FAILURE_REASON")).isEqualTo("ACCOUNT_SUSPENDED");
        assertProblem(AuthHttp.refresh(http, s.refreshCookie()), 401, "REFRESH_FAILED");
        Long revoked = jdbc.sql("SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NOT NULL")
                .param(userId)
                .query(Long.class)
                .single();
        assertThat(revoked).isZero();
    }

    @Test
    void loggedInRequestsGetNotFoundAndMethodNotAllowed() {
        String email = TestUsers.uniqueEmail("nf");
        users.create(email, true);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        HttpResponse<String> nf = http.get("/api/no-such-api", bearer(s.accessToken()));
        assertThat(nf.statusCode()).isEqualTo(404);
        assertThat(json(nf).get("code").asString()).isEqualTo("NOT_FOUND");
        assertProblem(http.get("/api/admin/no-such-api", bearer(s.accessToken())), 404, "NOT_FOUND");
        assertProblem(http.get("/api/admin/", bearer(s.accessToken())), 404, "NOT_FOUND");
        HttpResponse<String> put = http.send(
                "PUT",
                "/api/admin/check",
                "{}",
                Map.of("Authorization", "Bearer " + s.accessToken(), "Content-Type", "application/json"));
        assertProblem(put, 405, "METHOD_NOT_ALLOWED");
        assertThat(put.headers().firstValue("Allow"))
                .hasValueSatisfying(v -> assertThat(v).contains("GET"));
    }

    @Test
    void largeBodyIsRejectedAfterAuthentication() {
        String email = TestUsers.uniqueEmail("big");
        users.create(email, false);
        Session s = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        Map<String, String> headers =
                Map.of("Authorization", "Bearer " + s.accessToken(), "Content-Type", "application/json");
        HttpResponse<String> over = http.send("PUT", "/api/me/preferences", "x".repeat(1_048_577), headers);
        assertThat(over.statusCode()).isEqualTo(413);
        assertThat(json(over).get("code").asString()).isEqualTo("PAYLOAD_TOO_LARGE");
        assertThat(over.headers().allValues("Cache-Control")).containsExactly("no-store");
        HttpResponse<String> exact = http.send("PUT", "/api/me/preferences", "x".repeat(1_048_576), headers);
        assertThat(exact.statusCode()).isNotEqualTo(413);
        HttpResponse<String> nonAdminDsl = http.send("POST", "/api/admin/dsl/preview", "x".repeat(10_485_761), headers);
        assertProblem(nonAdminDsl, 403, "ACCESS_DENIED");
        HttpResponse<String> search = http.send("POST", "/api/tables/rows/search", "x".repeat(65_537), headers);
        assertProblem(search, 413, "PAYLOAD_TOO_LARGE");
    }
}
