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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.mastersmith.common.error.ApiException;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class UserAdminApiIT extends ApiTestBase {

    record Actor(long id, String email, String token) {}

    @Autowired
    UserAdminService service;

    /** 管理者の印を全部外すテストが外した利用者（後片付けで戻す）。 */
    private List<Long> clearedAdmins;

    @AfterEach
    void restoreClearedAdmins() {
        if (clearedAdmins != null) {
            for (long id : clearedAdmins) {
                users.setAdmin(id, true);
            }
            clearedAdmins = null;
        }
    }

    /** 誤りの応答の状態コードと code を確かめる。 */
    private void assertProblem(HttpResponse<String> r, int status, String code) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        assertThat(json(r).get("code").asString()).isEqualTo(code);
    }

    private void assertRejected(UserAdminService.Operation op, long actor, long target, String code) {
        assertThatThrownBy(() -> service.operate(op, actor, target))
                .as(op.name())
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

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
        assertProblem(both, 400, "VALIDATION_FAILED");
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
        assertProblem(
                call("POST", "/api/admin/users/" + b + "/grant-admin", a.token(), null), 409, "USER_ADMIN_NO_CHANGE");
        assertThat(auditReason("USER_ADMIN_GRANTED", b)).isEqualTo("NO_CHANGE");

        assertThat(call("POST", "/api/admin/users/" + b + "/revoke-admin", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(auditReason("USER_ADMIN_REVOKED", b)).isEqualTo("SUCCESS");
        assertThat(call("GET", "/api/admin/users", bSession.accessToken(), null).statusCode())
                .isEqualTo(403);
        assertThat(call("GET", "/api/me/preferences", bSession.accessToken(), null)
                        .statusCode())
                .isEqualTo(200);

        assertThat(call("POST", "/api/admin/users/" + b + "/suspend", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(auditReason("USER_SUSPENDED", b)).isEqualTo("SUCCESS");
        assertThat(call("GET", "/api/me/preferences", bSession.accessToken(), null)
                        .statusCode())
                .isEqualTo(401);
        assertThat(AuthHttp.refresh(http, bSession.refreshCookie()).statusCode())
                .isEqualTo(401);
        assertProblem(
                call("POST", "/api/admin/users/" + b + "/grant-admin", a.token(), null),
                409,
                "USER_ADMIN_TARGET_SUSPENDED");
        assertThat(auditReason("USER_ADMIN_GRANTED", b)).isEqualTo("TARGET_SUSPENDED");

        assertThat(call("POST", "/api/admin/users/" + b + "/resume", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(auditReason("USER_RESUMED", b)).isEqualTo("SUCCESS");
        assertThat(AuthHttp.login(http, bEmail, TestUsers.PASSWORD).statusCode())
                .isEqualTo(200);
        assertThat(AuthHttp.refresh(http, bSession.refreshCookie()).statusCode())
                .isEqualTo(401);
        assertProblem(call("POST", "/api/admin/users/" + b + "/resume", a.token(), null), 409, "USER_ADMIN_NO_CHANGE");
        assertThat(auditReason("USER_RESUMED", b)).isEqualTo("NO_CHANGE");
    }

    @Test
    void rejectsSelfAndMissingTargets() {
        Actor a = admin("self");
        for (String op : new String[] {"grant-admin", "revoke-admin", "suspend", "resume"}) {
            HttpResponse<String> r = call("POST", "/api/admin/users/" + a.id() + "/" + op, a.token(), null);
            assertProblem(r, 409, "USER_ADMIN_SELF_OPERATION");
        }
        assertThat(auditReason("USER_ADMIN_GRANTED", a.id())).isEqualTo("SELF_OPERATION");
        assertThat(auditReason("USER_ADMIN_REVOKED", a.id())).isEqualTo("SELF_OPERATION");
        assertThat(auditReason("USER_SUSPENDED", a.id())).isEqualTo("SELF_OPERATION");
        assertThat(auditReason("USER_RESUMED", a.id())).isEqualTo("SELF_OPERATION");
        HttpResponse<String> missing = call("POST", "/api/admin/users/0/suspend", a.token(), null);
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(json(missing).get("code").asString()).isEqualTo("USER_NOT_FOUND");
        assertThat(auditReason("USER_SUSPENDED", 0)).isEqualTo("USER_NOT_FOUND");
        assertThat(call("POST", "/api/admin/users/abc/suspend", a.token(), null).statusCode())
                .isEqualTo(400);
        assertProblem(
                call("POST", "/api/admin/users/" + a.id() + "/reset-login-failures", a.token(), null),
                409,
                "USER_ADMIN_NO_CHANGE");
        assertThat(auditReason("LOGIN_FAILURES_RESET", a.id())).isEqualTo("NO_CHANGE");
        // reset-login-failures は自分自身にも許す（USR-036 の表の順 2）。失敗回数があれば 204 で戻す。
        assertThat(AuthHttp.login(http, a.email(), "wrong-password-1").statusCode())
                .isEqualTo(401);
        assertThat(call("POST", "/api/admin/users/" + a.id() + "/reset-login-failures", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(auditReason("LOGIN_FAILURES_RESET", a.id())).isEqualTo("SUCCESS");
        assertThat(jdbc.sql("SELECT consecutive_failures FROM login_attempt_states WHERE subject_id = ?")
                        .param(a.id())
                        .query(Integer.class)
                        .single())
                .isZero();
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
    void rejectsNonAdmin() {
        String token = loginNew("plain", false);
        long target = users.create(TestUsers.uniqueEmail("t"), false);
        assertProblem(call("GET", "/api/admin/users", token, null), 403, "ACCESS_DENIED");
        assertProblem(
                call(
                        "PUT",
                        "/api/admin/users/" + target + "/profile",
                        token,
                        Map.of("displayName", "x", "language", "en")),
                403,
                "ACCESS_DENIED");
        for (String op : new String[] {"grant-admin", "suspend"}) {
            assertProblem(call("POST", "/api/admin/users/" + target + "/" + op, token, null), 403, "ACCESS_DENIED");
        }
        Map<String, Object> row = jdbc.sql("SELECT display_name, admin_flag, suspended FROM users WHERE user_id = ?")
                .param(target)
                .query()
                .singleRow();
        assertThat(row.get("DISPLAY_NAME")).isNotEqualTo("x");
        assertThat(row.get("ADMIN_FLAG")).isEqualTo(false);
        assertThat(row.get("SUSPENDED")).isEqualTo(false);
    }

    @Test
    void protectsLastActiveAdmin() {
        clearedAdmins = jdbc.sql("SELECT user_id FROM users WHERE admin_flag = TRUE")
                .query(Long.class)
                .list();
        jdbc.sql("UPDATE users SET admin_flag = FALSE").update();
        Actor a = admin("lastA");
        Actor b = admin("lastB");
        String cEmail = TestUsers.uniqueEmail("lastC");
        long c = users.create(cEmail, true);
        users.setSuspended(c, true);
        // 有効な管理者は A と B
        assertProblem(
                call("POST", "/api/admin/users/" + c + "/revoke-admin", a.token(), null),
                409,
                "USER_ADMIN_TARGET_SUSPENDED");
        assertThat(call("POST", "/api/admin/users/" + b.id() + "/revoke-admin", a.token(), null)
                        .statusCode())
                .isEqualTo(204);
        // 有効な管理者は A だけ。HTTP では管理者でない者の要求は手前で 403 になるため、受け付けた後に
        // 要求した者（B）が管理者でなくなった場合を、本体のサービスを直に呼んで1つずつ順に確かめる。
        // 最後の有効な管理者の判定は、要求した者が管理者かどうかの判定より先に効く。
        assertRejected(UserAdminService.Operation.REVOKE_ADMIN, b.id(), a.id(), "USER_ADMIN_LAST_ADMIN");
        assertThat(auditReason("USER_ADMIN_REVOKED", a.id())).isEqualTo("LAST_ACTIVE_ADMIN");
        assertRejected(UserAdminService.Operation.SUSPEND, b.id(), a.id(), "USER_ADMIN_LAST_ADMIN");
        assertThat(auditReason("USER_SUSPENDED", a.id())).isEqualTo("LAST_ACTIVE_ADMIN");
        Map<String, Object> aRow = jdbc.sql("SELECT admin_flag, suspended FROM users WHERE user_id = ?")
                .param(a.id())
                .query()
                .singleRow();
        assertThat(aRow.get("ADMIN_FLAG")).isEqualTo(true);
        assertThat(aRow.get("SUSPENDED")).isEqualTo(false);
        // 最後の管理者にかからない操作では、管理者でない者は ACCESS_DENIED（監査は NOT_ADMIN）
        long d = users.create(TestUsers.uniqueEmail("lastD"), false);
        assertRejected(UserAdminService.Operation.GRANT_ADMIN, b.id(), d, "ACCESS_DENIED");
        assertThat(auditReason("USER_ADMIN_GRANTED", d)).isEqualTo("NOT_ADMIN");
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
            HttpResponse<String> r1 = f1.join();
            HttpResponse<String> r2 = f2.join();
            List<Integer> statuses = List.of(r1.statusCode(), r2.statusCode());
            assertThat(statuses).contains(204);
            assertThat(statuses).doesNotHaveDuplicates();
            HttpResponse<String> loser = r1.statusCode() == 204 ? r2 : r1;
            // 負けた側は、排他の後に最後の管理者と分かる・排他を待てない・先に停止されて認証で拒まれる、のどれか
            assertThat(loser.statusCode() + " " + json(loser).get("code").asString())
                    .isIn("409 USER_ADMIN_LAST_ADMIN", "409 USER_ADMIN_BUSY", "401 AUTHENTICATION_REQUIRED");
        }
        Long active = jdbc.sql("SELECT COUNT(*) FROM users WHERE admin_flag = TRUE AND suspended = FALSE")
                .query(Long.class)
                .single();
        assertThat(active).isEqualTo(1);
    }
}
