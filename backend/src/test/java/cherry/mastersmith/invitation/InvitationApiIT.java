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
package cherry.mastersmith.invitation;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
@TestPropertySource(
        properties = {
            "mastersmith.web.base-url=https://app.example.com/",
            "spring.mail.host=127.0.0.1",
            "spring.mail.port=3025",
            "mastersmith.mail.from=noreply@example.com",
        })
class InvitationApiIT extends ApiTestBase {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final Pattern TOKEN = Pattern.compile("#token=([A-Za-z0-9_-]{43})");

    @Autowired
    InvitationCleanup cleanup;

    String admin;
    long adminId;

    @BeforeEach
    void setUp() {
        String email = TestUsers.uniqueEmail("inviter");
        adminId = users.create(email, true);
        jdbc.sql("UPDATE users SET display_name = '招待 太郎' WHERE user_id = ?")
                .param(adminId)
                .update();
        admin = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
    }

    private HttpResponse<String> invite(String email, String language) {
        return call("POST", "/api/admin/invitations", admin, Map.of("email", email, "language", language));
    }

    private String lastToken() {
        MimeMessage[] messages = greenMail.getReceivedMessages();
        String body = GreenMailUtil.getBody(messages[messages.length - 1])
                .replace("=\r\n", "")
                .replace("=3D", "=");
        Matcher m = TOKEN.matcher(body);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private Map<String, Object> completeBody(String token) {
        return Map.of(
                "token", token,
                "displayName", " 新 規 ",
                "password", "registered-pass",
                "passwordConfirmation", "registered-pass",
                "language", "en",
                "theme", "dark",
                "fontSize", "lg");
    }

    /** 誤りの応答の状態コードと code を確かめる。 */
    private void assertProblem(HttpResponse<String> r, int status, String code) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        assertThat(json(r).get("code").asString()).isEqualTo(code);
    }

    private long auditCount(String type, long invitationId) {
        return jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE event_type = ? AND target_invitation_id = ?"
                        + " AND actor_user_id = ? AND result = 'SUCCESS'")
                .params(type, invitationId, adminId)
                .query(Long.class)
                .single();
    }

    private String lastRegistrationFailure() {
        return jdbc.sql("SELECT failure_reason FROM audit_events WHERE event_type = 'REGISTRATION_FAILED'"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .query(String.class)
                .single();
    }

    @Test
    void invitesAndCompletesRegistration() throws Exception {
        String email = TestUsers.uniqueEmail("new");
        HttpResponse<String> r = call(
                "POST",
                "/api/admin/invitations",
                admin,
                Map.of("email", "  " + email.toUpperCase() + " ", "language", "en"));
        assertThat(r.statusCode()).isEqualTo(201);
        JsonNode body = json(r);
        assertThat(body.propertyNames())
                .containsExactly(
                        "invitationId",
                        "email",
                        "language",
                        "invitedBy",
                        "invitedAt",
                        "expiresAt",
                        "sendResult",
                        "expired");
        assertThat(body.get("email").asString()).isEqualTo(email);
        assertThat(body.get("sendResult").asString()).isEqualTo("SENT");
        assertThat(body.get("invitedBy").asString()).isEqualTo("招待 太郎");
        assertThat(r.body()).doesNotContain("token");
        MimeMessage message = greenMail.getReceivedMessages()[0];
        assertThat(message.getSubject()).isEqualTo("Invitation to MasterSmith");
        assertThat(GreenMailUtil.getBody(message).replace("=\r\n", "").replace("=3D", "="))
                .contains("https://app.example.com/register#token=");
        long id = body.get("invitationId").asLong();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE event_type = 'INVITATION_ISSUED'"
                                + " AND target_invitation_id = ? AND actor_user_id = ?")
                        .params(id, adminId)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);

        String token = lastToken();
        for (int i = 0; i < 2; i++) {
            HttpResponse<String> v = call("POST", "/api/registration/verify", null, Map.of("token", token));
            assertThat(v.statusCode()).isEqualTo(200);
            assertThat(json(v).get("email").asString()).isEqualTo(email);
            assertThat(json(v).get("language").asString()).isEqualTo("en");
        }
        assertThat(call("POST", "/api/registration/complete", null, completeBody(token))
                        .statusCode())
                .isEqualTo(204);
        Map<String, Object> user = jdbc.sql("SELECT * FROM users WHERE email = ?")
                .param(email)
                .query()
                .singleRow();
        assertThat(user.get("DISPLAY_NAME")).isEqualTo("新 規");
        assertThat(user.get("ADMIN_FLAG")).isEqualTo(false);
        assertThat(user.get("THEME")).isEqualTo("dark");
        assertThat(AuthHttp.login(http, email, "registered-pass").statusCode()).isEqualTo(200);

        HttpResponse<String> again = call("POST", "/api/registration/complete", null, completeBody(token));
        assertThat(again.statusCode()).isEqualTo(404);
        assertThat(json(again).get("code").asString()).isEqualTo("REGISTRATION_LINK_INVALID");
        assertThat(lastRegistrationFailure()).isEqualTo("INVITATION_ALREADY_USED");
        assertThat(json(call("GET", "/api/admin/invitations", admin, null)).toString())
                .doesNotContain(email);
    }

    @Test
    void validatesAndRejectsDuplicates() {
        HttpResponse<String> bad = call("POST", "/api/admin/invitations", admin, Map.of("email", "", "language", "fr"));
        assertProblem(bad, 400, "VALIDATION_FAILED");
        assertThat(fieldErrors(bad))
                .isEqualTo("[{\"field\":\"email\",\"reason\":\"REQUIRED\"},"
                        + "{\"field\":\"language\",\"reason\":\"INVALID_VALUE\"}]");
        String registered = TestUsers.uniqueEmail("exists");
        users.create(registered, false);
        assertProblem(invite(registered, "ja"), 409, "INVITATION_EMAIL_REGISTERED");

        String email = TestUsers.uniqueEmail("dup");
        long id = json(invite(email, "ja")).get("invitationId").asLong();
        HttpResponse<String> dup = invite(email, "ja");
        assertThat(dup.statusCode()).isEqualTo(409);
        assertThat(json(dup).get("code").asString()).isEqualTo("INVITATION_ALREADY_PENDING");
        assertThat(json(dup).get("invitationId").asLong()).isEqualTo(id);
        assertThat(json(dup).get("page").asLong()).isEqualTo(1);
    }

    @Test
    void replacesExpiredInvitation() {
        String email = TestUsers.uniqueEmail("expired");
        long first = json(invite(email, "ja")).get("invitationId").asLong();
        String oldToken = lastToken();
        clock.advance(Duration.ofHours(24));
        admin = AuthHttp.loginOk(
                        http,
                        jdbc.sql("SELECT email FROM users WHERE user_id = ?")
                                .param(adminId)
                                .query(String.class)
                                .single(),
                        TestUsers.PASSWORD)
                .accessToken();
        HttpResponse<String> r = invite(email, "ja");
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(json(r).get("invitationId").asLong()).isNotEqualTo(first);
        assertThat(jdbc.sql("SELECT state FROM invitations WHERE invitation_id = ?")
                        .param(first)
                        .query(String.class)
                        .single())
                .isEqualTo("REPLACED");
        assertProblem(
                call("POST", "/api/registration/complete", null, completeBody(oldToken)),
                404,
                "REGISTRATION_LINK_INVALID");
        // 招待が REPLACED のトークンの理由は INVITATION_EXPIRED（USR-023 の表）。
        assertThat(lastRegistrationFailure()).isEqualTo("INVITATION_EXPIRED");
    }

    @Test
    void resendReplacesTokenAndCancelEnds() {
        String email = TestUsers.uniqueEmail("resend");
        long id = json(invite(email, "ja")).get("invitationId").asLong();
        String t1 = lastToken();
        HttpResponse<String> r = call("POST", "/api/admin/invitations/" + id + "/resend", admin, null);
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(json(r).get("invitedBy").asString()).isEqualTo("招待 太郎");
        assertThat(auditCount("INVITATION_RESENT", id)).isEqualTo(1);
        String t2 = lastToken();
        assertThat(t2).isNotEqualTo(t1);
        assertProblem(
                call("POST", "/api/registration/verify", null, Map.of("token", t1)), 404, "REGISTRATION_LINK_INVALID");
        assertThat(call("POST", "/api/registration/verify", null, Map.of("token", t2))
                        .statusCode())
                .isEqualTo(200);

        assertThat(call("POST", "/api/admin/invitations/" + id + "/cancel", admin, null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(auditCount("INVITATION_CANCELLED", id)).isEqualTo(1);
        assertProblem(
                call("POST", "/api/admin/invitations/" + id + "/cancel", admin, null), 404, "INVITATION_NOT_FOUND");
        assertProblem(
                call("POST", "/api/admin/invitations/" + id + "/resend", admin, null), 404, "INVITATION_NOT_FOUND");
        // 失敗した取り消し・再送は監査を残さない
        assertThat(auditCount("INVITATION_CANCELLED", id)).isEqualTo(1);
        assertThat(auditCount("INVITATION_RESENT", id)).isEqualTo(1);
        assertProblem(
                call("POST", "/api/registration/complete", null, completeBody(t2)), 404, "REGISTRATION_LINK_INVALID");
        assertThat(lastRegistrationFailure()).isEqualTo("INVITATION_CANCELLED");
        assertProblem(call("POST", "/api/admin/invitations/999999/resend", admin, null), 404, "INVITATION_NOT_FOUND");
        assertProblem(call("POST", "/api/admin/invitations/abc/resend", admin, null), 400, "VALIDATION_FAILED");
    }

    @Test
    void completeValidatesBeforeLinkAndRejectsBadTokens() {
        HttpResponse<String> bad = call(
                "POST",
                "/api/registration/complete",
                null,
                Map.of(
                        "token",
                        "x",
                        "displayName",
                        "a",
                        "password",
                        "short",
                        "passwordConfirmation",
                        "x",
                        "language",
                        "ja",
                        "theme",
                        "auto",
                        "fontSize",
                        "md"));
        assertProblem(bad, 400, "VALIDATION_FAILED");
        assertThat(fieldErrors(bad))
                .isEqualTo("[{\"field\":\"password\",\"reason\":\"TOO_SHORT\"},"
                        + "{\"field\":\"passwordConfirmation\",\"reason\":\"MISMATCH\"},"
                        + "{\"field\":\"theme\",\"reason\":\"INVALID_VALUE\"}]");
        assertProblem(
                call("POST", "/api/registration/complete", null, completeBody("a".repeat(42))),
                404,
                "REGISTRATION_LINK_INVALID");
        assertThat(lastRegistrationFailure()).isEqualTo("INVITATION_NOT_FOUND");
        assertProblem(
                call("POST", "/api/registration/complete", null, completeBody("a".repeat(43))),
                404,
                "REGISTRATION_LINK_INVALID");
        assertThat(lastRegistrationFailure()).isEqualTo("INVITATION_NOT_FOUND");
        Map<String, Object> row = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'REGISTRATION_FAILED'"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .query()
                .singleRow();
        assertThat(row.get("TARGET_INVITATION_ID")).isNull();
        assertThat(call("GET", "/api/registration/verify", null, null).statusCode())
                .isEqualTo(401);
    }

    @Test
    void emailRegisteredAfterInvitationIsRejected() {
        String email = TestUsers.uniqueEmail("late");
        invite(email, "ja");
        String token = lastToken();
        users.create(email, false);
        assertProblem(
                call("POST", "/api/registration/complete", null, completeBody(token)),
                404,
                "REGISTRATION_LINK_INVALID");
        assertThat(lastRegistrationFailure()).isEqualTo("EMAIL_ALREADY_REGISTERED");
    }

    @Test
    void concurrentCompletionCreatesOneUser() throws Exception {
        String email = TestUsers.uniqueEmail("race");
        invite(email, "ja");
        String token = lastToken();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var f1 = CompletableFuture.supplyAsync(
                    () -> call("POST", "/api/registration/complete", null, completeBody(token)), executor);
            var f2 = CompletableFuture.supplyAsync(
                    () -> call("POST", "/api/registration/complete", null, completeBody(token)), executor);
            HttpResponse<String> r1 = f1.get();
            HttpResponse<String> r2 = f2.get();
            assertThat(List.of(r1.statusCode(), r2.statusCode())).containsExactlyInAnyOrder(204, 404);
            HttpResponse<String> loser = r1.statusCode() == 404 ? r1 : r2;
            assertThat(json(loser).get("code").asString()).isEqualTo("REGISTRATION_LINK_INVALID");
        }
        assertThat(jdbc.sql("SELECT COUNT(*) FROM users WHERE email = ?")
                        .param(email)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void rejectsNonAdmin() {
        String plain = loginNew("plain", false);
        String email = TestUsers.uniqueEmail("byplain");
        assertProblem(
                call("POST", "/api/admin/invitations", plain, Map.of("email", email, "language", "ja")),
                403,
                "ACCESS_DENIED");
        assertProblem(call("GET", "/api/admin/invitations", plain, null), 403, "ACCESS_DENIED");
        long id = json(invite(TestUsers.uniqueEmail("target"), "ja"))
                .get("invitationId")
                .asLong();
        assertProblem(call("POST", "/api/admin/invitations/" + id + "/resend", plain, null), 403, "ACCESS_DENIED");
        assertProblem(call("POST", "/api/admin/invitations/" + id + "/cancel", plain, null), 403, "ACCESS_DENIED");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM invitations WHERE email = ?")
                        .param(email)
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("SELECT state FROM invitations WHERE invitation_id = ?")
                        .param(id)
                        .query(String.class)
                        .single())
                .isEqualTo("PENDING");
    }

    @Test
    void listsPendingInvitationsWithPaging() {
        jdbc.sql("DELETE FROM invitations").update();
        for (int i = 0; i < 21; i++) {
            invite(TestUsers.uniqueEmail("page" + i), "ja");
        }
        JsonNode p1 = json(call("GET", "/api/admin/invitations?page=1", admin, null));
        assertThat(p1.get("items").size()).isEqualTo(20);
        assertThat(p1.get("total").asLong()).isEqualTo(21);
        assertThat(p1.get("invitationEnabled").asBoolean()).isTrue();
        assertThat(p1.get("unavailableReasons").size()).isZero();
        assertThat(json(call("GET", "/api/admin/invitations?page=2", admin, null))
                        .get("items")
                        .size())
                .isEqualTo(1);
        assertThat(json(call("GET", "/api/admin/invitations?page=3", admin, null))
                        .get("items")
                        .size())
                .isZero();
        String oldest = jdbc.sql("SELECT email FROM invitations ORDER BY invitation_id FETCH FIRST 1 ROWS ONLY")
                .query(String.class)
                .single();
        HttpResponse<String> dup = invite(oldest, "ja");
        assertThat(json(dup).get("page").asLong()).isEqualTo(2);
    }

    @Test
    void cleanupDeletesOldInvitations() {
        jdbc.sql("DELETE FROM invitations").update();
        String email = TestUsers.uniqueEmail("old");
        long id = json(invite(email, "ja")).get("invitationId").asLong();
        call("POST", "/api/admin/invitations/" + id + "/cancel", admin, null);
        clock.advance(Duration.ofDays(90).minusSeconds(1));
        assertThat(cleanup.run().deleted()).isZero();
        clock.advance(Duration.ofSeconds(1));
        assertThat(cleanup.run().ended()).isEqualTo(1);
    }
}
