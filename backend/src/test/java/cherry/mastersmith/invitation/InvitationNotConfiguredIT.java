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
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;

@WebIntegrationTest
class InvitationNotConfiguredIT extends ApiTestBase {

    @Test
    void invitationIsUnavailableWithoutBaseUrlAndMail() {
        String admin = loginNew("noconf", true);
        HttpResponse<String> r =
                call("POST", "/api/admin/invitations", admin, Map.of("email", "someone@example.com", "language", "ja"));
        assertThat(r.statusCode()).isEqualTo(503);
        assertThat(json(r).get("code").asString()).isEqualTo("INVITATION_NOT_CONFIGURED");
        assertThat(json(r).get("unavailableReasons").toString())
                .isEqualTo("[\"BASE_URL_NOT_CONFIGURED\",\"SMTP_NOT_CONFIGURED\"]");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM invitations WHERE email = 'someone@example.com'")
                        .query(Long.class)
                        .single())
                .isZero();
        HttpResponse<String> bad = call("POST", "/api/admin/invitations", admin, Map.of("email", "", "language", "ja"));
        assertThat(bad.statusCode()).isEqualTo(400);
        assertThat(json(bad).get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(fieldErrors(bad)).isEqualTo("[{\"field\":\"email\",\"reason\":\"REQUIRED\"}]");
        HttpResponse<String> resend = call("POST", "/api/admin/invitations/999999/resend", admin, null);
        assertThat(resend.statusCode()).isEqualTo(503);
        assertThat(json(resend).get("code").asString()).isEqualTo("INVITATION_NOT_CONFIGURED");
        HttpResponse<String> list = call("GET", "/api/admin/invitations", admin, null);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(json(list).get("invitationEnabled").asBoolean()).isFalse();
    }
}
