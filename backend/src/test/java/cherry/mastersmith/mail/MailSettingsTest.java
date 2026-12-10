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
package cherry.mastersmith.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.mail.autoconfigure.MailProperties;

class MailSettingsTest {

    private static MailProperties mail(String host, Integer port) {
        MailProperties p = new MailProperties();
        p.setHost(host);
        p.setPort(port);
        return p;
    }

    @Test
    void notConfiguredWhenNothingIsSet() {
        MailSettings s = MailSettings.evaluate(new MailProperties(), new AppMailProperties(null, null));
        assertThat(s.state()).isEqualTo(MailSettings.State.NOT_CONFIGURED);
        assertThat(s.invalidSettings()).isEmpty();
    }

    @Test
    void configuredWithHostPortAndFrom() {
        MailSettings s =
                MailSettings.evaluate(mail("mailpit", 1025), new AppMailProperties("noreply@example.com", null));
        assertThat(s.state()).isEqualTo(MailSettings.State.CONFIGURED);
        assertThat(s.encryption()).isEqualTo(MailSettings.Encryption.NONE);
        assertThat(s.fromName()).isEqualTo("MasterSmith");
        assertThat(s.javaMailProperties().getProperty("mail.smtp.connectiontimeout"))
                .isEqualTo("3000");
    }

    @Test
    void invalidCases() {
        AppMailProperties from = new AppMailProperties("noreply@example.com", null);
        MailProperties userOnly = mail("mailpit", 1025);
        userOnly.setUsername("u");
        assertThat(MailSettings.evaluate(userOnly, from).invalidSettings()).containsExactly("spring.mail.password");

        MailProperties both = mail("mailpit", 1025);
        both.setUsername("u");
        both.setPassword("p");
        // 資格情報があるのに暗号化なしは spring.mail.username で示す（USR-027 の AC）。
        assertThat(MailSettings.evaluate(both, from).invalidSettings()).containsExactly("spring.mail.username");

        assertThat(MailSettings.evaluate(mail("mailpit", 1025), new AppMailProperties("NoReply@example.com", null))
                        .invalidSettings())
                .containsExactly("mastersmith.mail.from");
        assertThat(MailSettings.evaluate(mail("mailpit", 1025), new AppMailProperties(null, null))
                        .invalidSettings())
                .containsExactly("mastersmith.mail.from");
        assertThat(MailSettings.evaluate(mail("mailpit", 70000), from).invalidSettings())
                .containsExactly("spring.mail.port");

        MailProperties timeout = mail("mailpit", 1025);
        timeout.getProperties().put("mail.smtp.connectiontimeout", "0");
        assertThat(MailSettings.evaluate(timeout, from).invalidSettings())
                .containsExactly("spring.mail.properties.mail.smtp.connectiontimeout");

        MailProperties protocol = mail("mailpit", 1025);
        protocol.setProtocol("");
        assertThat(MailSettings.evaluate(protocol, from).state()).isEqualTo(MailSettings.State.INVALID);
    }

    @Test
    void classifiesEncryption() {
        AppMailProperties from = new AppMailProperties("noreply@example.com", null);
        MailProperties starttls = mail("smtp.example.com", 587);
        starttls.getProperties().put("mail.smtp.starttls.enable", "true");
        starttls.getProperties().put("mail.smtp.starttls.required", "true");
        starttls.setUsername("u");
        starttls.setPassword("p");
        MailSettings s = MailSettings.evaluate(starttls, from);
        assertThat(s.state()).isEqualTo(MailSettings.State.CONFIGURED);
        assertThat(s.encryption()).isEqualTo(MailSettings.Encryption.STARTTLS);
        assertThat(s.javaMailProperties().getProperty("mail.smtp.ssl.checkserveridentity"))
                .isEqualTo("true");

        MailProperties enableOnly = mail("smtp.example.com", 587);
        enableOnly.getProperties().put("mail.smtp.starttls.enable", "true");
        assertThat(MailSettings.evaluate(enableOnly, from).encryption()).isEqualTo(MailSettings.Encryption.NONE);

        MailProperties smtps = mail("smtp.example.com", null);
        smtps.setProtocol("smtps");
        assertThat(MailSettings.evaluate(smtps, from).encryption()).isEqualTo(MailSettings.Encryption.SMTPS);
    }
}
