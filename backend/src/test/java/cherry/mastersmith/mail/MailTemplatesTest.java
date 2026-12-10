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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MailTemplatesTest {

    @Test
    void rendersBothLanguagesWithEscaping() {
        MailTemplates templates = MailTemplates.load();
        assertThat(templates.names()).containsExactly("invitation_ja", "invitation_en");
        String url = "https://app.example.com/register#token=abc";
        String ja = templates.render("invitation", "ja", Map.of("registrationUrl", url, "validityHours", "24"));
        assertThat(MailService.subject(ja)).isEqualTo("MasterSmith への招待");
        assertThat(ja).doesNotContain("{{").doesNotContain("Licensed under");
        assertThat(ja).contains("<a href=\"" + url + "\">").contains("このリンクは 24 時間有効です。");
        assertThat(ja.split(java.util.regex.Pattern.quote(url), -1)).hasSize(3);
        String en = templates.render("invitation", "en", Map.of("registrationUrl", "<x>&\"", "validityHours", "48"));
        assertThat(MailService.subject(en)).isEqualTo("Invitation to MasterSmith");
        assertThat(en).doesNotContain("<x>").contains("&lt;x&gt;&amp;&quot;");
    }

    @Test
    void failsWhenALanguageIsMissing() {
        assertThatThrownBy(() -> MailTemplates.of(Map.of("invitation_ja.html", "<html lang=\"ja\"></html>")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mail template is missing: invitation_en.html");
    }

    @Test
    void failsOnSyntaxError() {
        assertThatThrownBy(() -> MailTemplates.of(
                        Map.of("invitation_ja.html", "{{#a}}", "invitation_en.html", "<html lang=\"en\"></html>")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mail template has a syntax error: invitation_ja.html");
    }
}
