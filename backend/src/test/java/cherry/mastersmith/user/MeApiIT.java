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
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class MeApiIT extends ApiTestBase {

    @Test
    void readsAndSavesPreferences() {
        String email = TestUsers.uniqueEmail("pref");
        long id = users.create(email, false);
        String token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        JsonNode initial = json(call("GET", "/api/me/preferences", token, null));
        assertThat(initial.propertyNames())
                .containsExactly("displayName", "language", "theme", "fontSize", "displayTimeZone");
        assertThat(initial.get("displayTimeZone").isNull()).isTrue();

        HttpResponse<String> saved = call(
                "PUT",
                "/api/me/preferences",
                token,
                Map.of(
                        "displayName",
                        " 花子 ",
                        "language",
                        "en",
                        "theme",
                        "dark",
                        "fontSize",
                        "lg",
                        "displayTimeZone",
                        "Asia/Tokyo",
                        "admin",
                        true,
                        "email",
                        "x@example.com"));
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(json(saved).get("displayName").asString()).isEqualTo("花子");
        assertThat(json(saved).get("language").asString()).isEqualTo("en");
        assertThat(json(saved).get("theme").asString()).isEqualTo("dark");
        assertThat(json(saved).get("fontSize").asString()).isEqualTo("lg");
        assertThat(json(saved).get("displayTimeZone").asString()).isEqualTo("Asia/Tokyo");
        // 変えられない項目（admin・email）は送っても無視される
        Map<String, Object> row = jdbc.sql("SELECT email, admin_flag FROM users WHERE user_id = ?")
                .param(id)
                .query()
                .singleRow();
        assertThat(row.get("EMAIL")).isEqualTo(email);
        assertThat(row.get("ADMIN_FLAG")).isEqualTo(false);
        assertThat(call("GET", "/api/admin/check", token, null).statusCode()).isEqualTo(403);

        HttpResponse<String> keep = call(
                "PUT",
                "/api/me/preferences",
                token,
                Map.of("displayName", "花子", "language", "ja", "theme", "light", "fontSize", "sm"));
        assertThat(json(keep).get("displayTimeZone").asString()).isEqualTo("Asia/Tokyo");

        HttpResponse<String> clear = call(
                "PUT",
                "/api/me/preferences",
                token,
                "{\"displayName\":\"花子\",\"language\":\"ja\",\"theme\":\"light\",\"fontSize\":\"sm\","
                        + "\"displayTimeZone\":null}");
        assertThat(json(clear).get("displayTimeZone").isNull()).isTrue();
    }

    @Test
    void validatesPreferencesInOrder() {
        String token = loginNew("prefbad", false);
        HttpResponse<String> r = call(
                "PUT",
                "/api/me/preferences",
                token,
                Map.of(
                        "displayName",
                        "",
                        "language",
                        "JA",
                        "theme",
                        "dark",
                        "fontSize",
                        "xl",
                        "displayTimeZone",
                        "+09:00"));
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(json(r).get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(fieldErrors(r))
                .isEqualTo("[{\"field\":\"displayName\",\"reason\":\"REQUIRED\"},"
                        + "{\"field\":\"language\",\"reason\":\"INVALID_VALUE\"},"
                        + "{\"field\":\"fontSize\",\"reason\":\"INVALID_VALUE\"},"
                        + "{\"field\":\"displayTimeZone\",\"reason\":\"INVALID_VALUE\"}]");
        for (String tz : new String[] {"9", "true", "{}", "\"asia/tokyo\"", "\" Asia/Tokyo\"", "\"Z\"", "\"\""}) {
            HttpResponse<String> bad = call(
                    "PUT",
                    "/api/me/preferences",
                    token,
                    "{\"displayName\":\"a\",\"language\":\"ja\",\"theme\":\"light\",\"fontSize\":\"sm\","
                            + "\"displayTimeZone\":" + tz + "}");
            assertThat(bad.statusCode()).as(tz).isEqualTo(400);
            assertThat(json(bad).get("code").asString()).isEqualTo("VALIDATION_FAILED");
            assertThat(fieldErrors(bad))
                    .as(tz)
                    .isEqualTo("[{\"field\":\"displayTimeZone\",\"reason\":\"INVALID_VALUE\"}]");
        }
        assertThat(call("PUT", "/api/me/preferences", token, "nope").statusCode())
                .isEqualTo(400);
        assertThat(json(call("PUT", "/api/me/preferences", token, "nope"))
                        .get("code")
                        .asString())
                .isEqualTo("MALFORMED_REQUEST");
    }

    @Test
    void displayNameRules() {
        String token = loginNew("names", false);
        String[][] cases = {
            {"　山田 太郎\t", null},
            {"😀".repeat(254), null},
            {"a".repeat(255), "TOO_LONG"},
            {"山田​太郎", "INVALID_CHARACTER"},
            {"山田\n太郎", "INVALID_CHARACTER"},
            {"　", "REQUIRED"},
        };
        for (String[] c : cases) {
            HttpResponse<String> r = call(
                    "PUT",
                    "/api/me/preferences",
                    token,
                    Map.of("displayName", c[0], "language", "ja", "theme", "light", "fontSize", "sm"));
            if (c[1] == null) {
                assertThat(r.statusCode()).isEqualTo(200);
            } else {
                assertThat(r.statusCode()).isEqualTo(400);
                assertThat(json(r).get("code").asString()).isEqualTo("VALIDATION_FAILED");
                assertThat(fieldErrors(r)).isEqualTo("[{\"field\":\"displayName\",\"reason\":\"" + c[1] + "\"}]");
            }
        }
        assertThat(json(call("GET", "/api/me/preferences", token, null))
                        .get("displayName")
                        .asString())
                .isEqualTo("😀".repeat(254));
    }

    @Test
    void changesPassword() {
        String email = TestUsers.uniqueEmail("pw");
        long id = users.create(email, false);
        var session = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        String newPassword = "new-password-123";
        HttpResponse<String> r = call(
                "POST",
                "/api/me/password",
                session.accessToken(),
                Map.of(
                        "currentPassword", TestUsers.PASSWORD,
                        "newPassword", newPassword,
                        "newPasswordConfirmation", newPassword));
        assertThat(r.statusCode()).isEqualTo(204);
        assertThat(AuthHttp.login(http, email, newPassword).statusCode()).isEqualTo(200);
        assertThat(AuthHttp.login(http, email, TestUsers.PASSWORD).statusCode()).isEqualTo(401);
        assertThat(call("GET", "/api/me/preferences", session.accessToken(), null)
                        .statusCode())
                .isEqualTo(200);
        assertThat(AuthHttp.refresh(http, session.refreshCookie()).statusCode()).isEqualTo(200);
        Map<String, Object> audit = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'PASSWORD_CHANGED'"
                        + " AND actor_user_id = ? AND result = 'SUCCESS'")
                .param(id)
                .query()
                .singleRow();
        assertThat(audit.get("TARGET_USER_ID")).isEqualTo(id);
    }

    @Test
    void rejectsWrongCurrentPassword() {
        String email = TestUsers.uniqueEmail("pwbad");
        long id = users.create(email, false);
        String token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        for (String current : new String[] {"wrong-password-1", "a".repeat(73)}) {
            HttpResponse<String> r = call(
                    "POST",
                    "/api/me/password",
                    token,
                    Map.of(
                            "currentPassword",
                            current,
                            "newPassword",
                            "new-password-123",
                            "newPasswordConfirmation",
                            "new-password-123"));
            assertThat(r.statusCode()).isEqualTo(400);
            assertThat(json(r).get("code").asString()).isEqualTo("PASSWORD_CURRENT_MISMATCH");
        }
        Long failures = jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE event_type = 'PASSWORD_CHANGED'"
                        + " AND actor_user_id = ? AND failure_reason = 'CURRENT_PASSWORD_MISMATCH'")
                .param(id)
                .query(Long.class)
                .single();
        assertThat(failures).isEqualTo(2);
        Integer count = jdbc.sql("SELECT consecutive_failures FROM login_attempt_states WHERE subject_id = ?")
                .param(id)
                .query(Integer.class)
                .single();
        assertThat(count).isZero();
        HttpResponse<String> bad = call(
                "POST",
                "/api/me/password",
                token,
                Map.of("currentPassword", "", "newPassword", "short", "newPasswordConfirmation", "other"));
        assertThat(bad.statusCode()).isEqualTo(400);
        assertThat(json(bad).get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(fieldErrors(bad))
                .isEqualTo("[{\"field\":\"currentPassword\",\"reason\":\"REQUIRED\"},"
                        + "{\"field\":\"newPassword\",\"reason\":\"TOO_SHORT\"},"
                        + "{\"field\":\"newPasswordConfirmation\",\"reason\":\"MISMATCH\"}]");
    }
}
