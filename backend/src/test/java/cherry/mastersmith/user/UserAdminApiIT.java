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

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class UserAdminApiIT extends ApiTestBase {

    record Actor(long id, String email, String token) {}

    private Actor admin(String prefix) {
        String email = TestUsers.uniqueEmail(prefix);
        long id = users.create(email, true);
        return new Actor(
                id, email, AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken());
    }

    private String q(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String auditReason(String type, long target) {
        return jdbc.sql("SELECT COALESCE(failure_reason, result) FROM audit_events WHERE event_type = ?"
                        + " AND target_user_id = ? ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .params(type, target)
                .query(String.class)
                .single();
    }

    @Test
    void listsUsersWithSearchAndPaging() {
        Actor a = admin("lister");
        String unique = java.util.UUID.randomUUID().toString().substring(0, 6);
        String email = "taro-" + unique + "@example.com";
        long taro = users.create(email, false);
        jdbc.sql("UPDATE users SET display_name = ? WHERE user_id = ?")
                .params("山田 太郎 50% " + unique, taro)
                .update();
        HttpResponse<String> r =
                call("GET", "/api/admin/users?q=" + q("TARO-" + unique.toUpperCase()), a.token(), null);
        assertThat(r.statusCode()).isEqualTo(200);
        JsonNode body = json(r);
        assertThat(body.get("total").asLong()).isEqualTo(1);
        assertThat(body.get("size").asInt()).isEqualTo(20);
        JsonNode row = body.get("items").get(0);
        assertThat(row.propertyNames())
                .containsExactly(
                        "userId",
                        "email",
                        "displayName",
                        "language",
                        "admin",
                        "suspended",
                        "locked",
                        "lockedUntil",
                        "resettable",
                        "registeredAt",
                        "self");
        assertThat(row.get("self").asBoolean()).isFalse();
        assertThat(json(call("GET", "/api/admin/users?q=" + q("50% " + unique), a.token(), null))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
        assertThat(json(call("GET", "/api/admin/users?q=" + q("5_% " + unique), a.token(), null))
                        .get("total")
                        .asLong())
                .isEqualTo(0);
        assertThat(json(call("GET", "/api/admin/users?q=" + q("  "), a.token(), null))
                        .get("total")
                        .asLong())
                .isGreaterThanOrEqualTo(2);
        assertThat(call("GET", "/api/admin/users?q=" + "a".repeat(254), a.token(), null)
                        .statusCode())
                .isEqualTo(200);
        HttpResponse<String> tooLong = call("GET", "/api/admin/users?q=" + "a".repeat(255), a.token(), null);
        assertThat(fieldErrors(tooLong)).isEqualTo("[{\"field\":\"q\",\"reason\":\"TOO_LONG\"}]");
        HttpResponse<String> both = call("GET", "/api/admin/users?page=0&q=" + "a".repeat(255), a.token(), null);
        assertThat(both.statusCode()).isEqualTo(400);
        assertThat(json(both).has("fieldErrors")).isFalse();
        for (String page : new String[] {"0", "-1", "a", "", "1234567890"}) {
            assertThat(call("GET", "/api/admin/users?page=" + page, a.token(), null)
                            .statusCode())
                    .as(page)
                    .isEqualTo(400);
        }
        assertThat(call("GET", "/api/admin/users?page=0001", a.token(), null).statusCode())
                .isEqualTo(200);
        JsonNode far = json(call("GET", "/api/admin/users?page=999999999", a.token(), null));
        assertThat(far.get("items").size()).isZero();
    }

    @Test
    void showsLockStateWithExactBoundary() {
        String email = TestUsers.uniqueEmail("locked");
        long target = users.create(email, false);
        var until = clock.instant().plus(Duration.ofMinutes(10));
        jdbc.sql("UPDATE login_attempt_states SET consecutive_failures = 5, locked_until = ? WHERE subject_id = ?")
                .params(java.time.OffsetDateTime.ofInstant(until, java.time.ZoneOffset.UTC), target)
                .update();
        clock.set(until.minusSeconds(1));
        Actor a = admin("locks");
        JsonNode row = json(call("GET", "/api/admin/users?q=" + q(email), a.token(), null))
                .get("items")
                .get(0);
        assertThat(row.get("locked").asBoolean()).isTrue();
        assertThat(row.get("lockedUntil").asString()).isEqualTo(until.toString());
        clock.set(until);
        a = admin("locks2");
        row = json(call("GET", "/api/admin/users?q=" + q(email), a.token(), null))
                .get("items")
                .get(0);
        assertThat(row.get("locked").asBoolean()).isFalse();
        assertThat(row.get("lockedUntil").isNull()).isTrue();
        assertThat(row.get("resettable").asBoolean()).isTrue();
    }

    @Test
    void updatesProfile() {
        Actor a = admin("profile");
        long target = users.create(TestUsers.uniqueEmail("p"), false);
        HttpResponse<String> r = call(
                "PUT",
                "/api/admin/users/" + target + "/profile",
                a.token(),
                Map.of("displayName", "  新しい名前 ", "language", "en", "admin", true));
        assertThat(r.statusCode()).isEqualTo(204);
        Map<String, Object> row = jdbc.sql("SELECT * FROM users WHERE user_id = ?")
                .param(target)
                .query()
                .singleRow();
        assertThat(row.get("DISPLAY_NAME")).isEqualTo("新しい名前");
        assertThat(row.get("LANGUAGE")).isEqualTo("en");
        assertThat(row.get("ADMIN_FLAG")).isEqualTo(false);
        assertThat(call(
                                "PUT",
                                "/api/admin/users/99999999/profile",
                                a.token(),
                                Map.of("displayName", "x", "language", "en"))
                        .statusCode())
                .isEqualTo(404);
        assertThat(call(
                                "PUT",
                                "/api/admin/users/99999999/profile",
                                a.token(),
                                Map.of("displayName", "", "language", "en"))
                        .statusCode())
                .isEqualTo(400);
        assertThat(call("PUT", "/api/admin/users/abc/profile", a.token(), Map.of("displayName", "x", "language", "en"))
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void grantRevokeSuspendResumeWithAudit() {
        Actor a = admin("ops");
        String bEmail = TestUsers.uniqueEmail("b");
        long b = users.create(bEmail, false);
        var bSession = AuthHttp.loginOk(http, bEmail, TestUsers.PASSWORD);

        assertThat(call("POST", "/api/admin/users/" + b + "/grant-admin", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(auditReason("USER_ADMIN_GRANTED", b)).isEqualTo("SUCCESS");
        assertThat(call("GET", "/api/admin/check", bSession.accessToken(), null).statusCode())
                .isEqualTo(204);
        assertThat(json(call("POST", "/api/admin/users/" + b + "/grant-admin", a.token(), null))
                        .get("code")
                        .asString())
                .isEqualTo("USER_ADMIN_NO_CHANGE");
        assertThat(auditReason("USER_ADMIN_GRANTED", b)).isEqualTo("NO_CHANGE");

        assertThat(call("POST", "/api/admin/users/" + b + "/revoke-admin", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(call("GET", "/api/admin/users", bSession.accessToken(), null).statusCode())
                .isEqualTo(403);
        assertThat(call("GET", "/api/me/preferences", bSession.accessToken(), null)
                        .statusCode())
                .isEqualTo(200);

        assertThat(call("POST", "/api/admin/users/" + b + "/suspend", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(call("GET", "/api/me/preferences", bSession.accessToken(), null)
                        .statusCode())
                .isEqualTo(401);
        assertThat(AuthHttp.refresh(http, bSession.refreshCookie()).statusCode())
                .isEqualTo(401);
        assertThat(json(call("POST", "/api/admin/users/" + b + "/grant-admin", a.token(), null))
                        .get("code")
                        .asString())
                .isEqualTo("USER_ADMIN_TARGET_SUSPENDED");

        assertThat(call("POST", "/api/admin/users/" + b + "/resume", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(AuthHttp.login(http, bEmail, TestUsers.PASSWORD).statusCode())
                .isEqualTo(200);
        assertThat(AuthHttp.refresh(http, bSession.refreshCookie()).statusCode())
                .isEqualTo(401);
        assertThat(json(call("POST", "/api/admin/users/" + b + "/resume", a.token(), null))
                        .get("code")
                        .asString())
                .isEqualTo("USER_ADMIN_NO_CHANGE");
    }

    @Test
    void rejectsSelfAndMissingTargets() {
        Actor a = admin("self");
        for (String op : new String[] {"grant-admin", "revoke-admin", "suspend", "resume"}) {
            HttpResponse<String> r = call("POST", "/api/admin/users/" + a.id() + "/" + op, a.token(), null);
            assertThat(json(r).get("code").asString()).as(op).isEqualTo("USER_ADMIN_SELF_OPERATION");
        }
        HttpResponse<String> missing = call("POST", "/api/admin/users/0/suspend", a.token(), null);
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(json(missing).get("code").asString()).isEqualTo("USER_NOT_FOUND");
        assertThat(auditReason("USER_SUSPENDED", 0)).isEqualTo("USER_NOT_FOUND");
        assertThat(call("POST", "/api/admin/users/abc/suspend", a.token(), null).statusCode())
                .isEqualTo(400);
        assertThat(json(call("POST", "/api/admin/users/" + a.id() + "/reset-login-failures", a.token(), null))
                        .get("code")
                        .asString())
                .isEqualTo("USER_ADMIN_NO_CHANGE");
    }

    @Test
    void resetsLoginFailures() {
        Actor a = admin("reset");
        String email = TestUsers.uniqueEmail("lockme");
        long target = users.create(email, false);
        for (int i = 0; i < 5; i++) {
            AuthHttp.login(http, email, "wrong-password-1");
        }
        assertThat(AuthHttp.login(http, email, TestUsers.PASSWORD).statusCode()).isEqualTo(401);
        assertThat(call("POST", "/api/admin/users/" + target + "/reset-login-failures", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(AuthHttp.login(http, email, TestUsers.PASSWORD).statusCode()).isEqualTo(200);
        assertThat(auditReason("LOGIN_FAILURES_RESET", target)).isEqualTo("SUCCESS");
    }

    @Test
    void protectsLastActiveAdmin() {
        jdbc.sql("UPDATE users SET admin_flag = FALSE").update();
        Actor a = admin("lastA");
        Actor b = admin("lastB");
        String cEmail = TestUsers.uniqueEmail("lastC");
        long c = users.create(cEmail, true);
        users.setSuspended(c, true);
        // 有効な管理者は A と B
        assertThat(json(call("POST", "/api/admin/users/" + c + "/revoke-admin", a.token(), null))
                        .get("code")
                        .asString())
                .isEqualTo("USER_ADMIN_TARGET_SUSPENDED");
        assertThat(call("POST", "/api/admin/users/" + b.id() + "/revoke-admin", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(call("POST", "/api/admin/users/" + b.id() + "/suspend", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        jdbc.sql("UPDATE users SET admin_flag = TRUE, suspended = FALSE WHERE user_id = ?")
                .param(b.id())
                .update();
        // 同時に互いを止める
        try (var executor = Executors.newFixedThreadPool(2)) {
            var bLogin = AuthHttp.login(http, b.email(), TestUsers.PASSWORD);
            if (bLogin.statusCode() != 200) {
                throw new IllegalStateException(
                        jdbc.sql("SELECT failure_reason FROM audit_events WHERE entered_email = ?"
                                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                                .param(b.email())
                                .query(String.class)
                                .single());
            }
            String bToken = AuthHttp.session(bLogin).accessToken();
            var f1 = CompletableFuture.supplyAsync(
                    () -> call("POST", "/api/admin/users/" + b.id() + "/suspend", a.token(), null), executor);
            var f2 = CompletableFuture.supplyAsync(
                    () -> call("POST", "/api/admin/users/" + a.id() + "/suspend", bToken, null), executor);
            List<Integer> statuses = List.of(f1.join().statusCode(), f2.join().statusCode());
            assertThat(statuses).contains(204);
            assertThat(statuses).doesNotHaveDuplicates();
        }
        Long active = jdbc.sql("SELECT COUNT(*) FROM users WHERE admin_flag = TRUE AND suspended = FALSE")
                .query(Long.class)
                .single();
        assertThat(active).isEqualTo(1);
    }
}
