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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.mastersmith.config.WebProperties;
import cherry.mastersmith.mail.AppMailProperties;
import cherry.mastersmith.mail.MailSettings;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.mail.autoconfigure.MailProperties;

class InvitationSettingsTest {

    private static InvitationSettings settings(Duration validity, Duration retention) {
        return new InvitationSettings(
                new InvitationProperties(validity, retention, null),
                new WebProperties(null, false, null),
                MailSettings.evaluate(new MailProperties(), new AppMailProperties(null, null)));
    }

    @Test
    void usableBaseUrl() {
        assertThat(InvitationSettings.usableBaseUrl("https://app.example.com/")).isEqualTo("https://app.example.com");
        assertThat(InvitationSettings.usableBaseUrl("https://example.com/mastersmith//"))
                .isEqualTo("https://example.com/mastersmith");
        assertThat(InvitationSettings.usableBaseUrl("ftp://example.com")).isNull();
        assertThat(InvitationSettings.usableBaseUrl("https://example.com/?a=1")).isNull();
        assertThat(InvitationSettings.usableBaseUrl("https://user@example.com")).isNull();
        assertThat(InvitationSettings.usableBaseUrl("")).isNull();
    }

    @Test
    void validatesDurations() {
        assertThat(settings(Duration.ofHours(48), Duration.ofDays(90)).validity())
                .isEqualTo(Duration.ofHours(48));
        assertThatThrownBy(() -> settings(Duration.ofMinutes(90), Duration.ofDays(90)))
                .hasMessageContaining("MASTERSMITH_INVITATION_VALIDITY");
        assertThatThrownBy(() -> settings(Duration.ofHours(24), Duration.ofHours(36)))
                .hasMessageContaining("MASTERSMITH_INVITATION_RETENTION");
        assertThatThrownBy(() -> settings(Duration.ZERO, Duration.ofDays(1))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reasonsAreOrdered() {
        assertThat(settings(Duration.ofHours(24), Duration.ofDays(90)).unavailableReasons())
                .containsExactly("BASE_URL_NOT_CONFIGURED", "SMTP_NOT_CONFIGURED");
    }
}
