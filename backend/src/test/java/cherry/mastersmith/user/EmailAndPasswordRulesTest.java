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

import org.junit.jupiter.api.Test;

class EmailAndPasswordRulesTest {

    @Test
    void normalizesEmail() {
        assertThat(EmailAddresses.normalize(" User@Example.COM ")).isEqualTo("user@example.com");
        assertThat(EmailAddresses.normalize("　a@example.com")).isEqualTo("　a@example.com");
    }

    @Test
    void validatesEmailInOrder() {
        assertThat(EmailAddresses.violation(null)).isEqualTo("REQUIRED");
        assertThat(EmailAddresses.violation("   ")).isEqualTo("REQUIRED");
        assertThat(EmailAddresses.violation("user@example.com\n")).isEqualTo("INVALID_CHARACTER");
        assertThat(EmailAddresses.violation("user@example")).isEqualTo("INVALID_VALUE");
        String local242 = "a".repeat(242);
        assertThat((local242 + "@example.com").length()).isEqualTo(254);
        assertThat(EmailAddresses.violation(local242 + "@example.com")).isNull();
        assertThat(EmailAddresses.violation("a" + local242 + "@example.com")).isEqualTo("TOO_LONG");
        // 複数の誤りを持つ値は、先に判定する誤りになる（改行 → 長さ → 形）
        assertThat(EmailAddresses.violation("user@example.com\r")).isEqualTo("INVALID_CHARACTER");
        assertThat(EmailAddresses.violation("a".repeat(300) + "\n")).isEqualTo("INVALID_CHARACTER");
        assertThat(EmailAddresses.violation("a".repeat(250) + "@example")).isEqualTo("TOO_LONG");
    }

    @Test
    void masksEmail() {
        assertThat(EmailAddresses.mask("admin@example.com")).isEqualTo("a***@example.com");
    }

    @Test
    void validatesNewPassword() {
        assertThat(Passwords.violation("a".repeat(11))).isEqualTo("TOO_SHORT");
        assertThat(Passwords.violation("a".repeat(12))).isNull();
        assertThat(Passwords.violation("a".repeat(72))).isNull();
        assertThat(Passwords.violation("a".repeat(73))).isEqualTo("TOO_LONG");
        assertThat(Passwords.violation("あ".repeat(24))).isNull();
        assertThat(Passwords.violation("あ".repeat(25))).isEqualTo("TOO_LONG");
        assertThat(Passwords.violation("")).isEqualTo("REQUIRED");
        assertThat(Passwords.confirmationViolation("abc", "abc ")).isEqualTo("MISMATCH");
        assertThat(Passwords.confirmationViolation("abc", "")).isEqualTo("REQUIRED");
    }
}
