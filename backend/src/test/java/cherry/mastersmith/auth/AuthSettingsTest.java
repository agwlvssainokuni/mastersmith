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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AuthSettingsTest {

    private static AuthProperties props(String key, Integer threshold, Integer cost) {
        return new AuthProperties(
                key,
                Duration.ofMinutes(5),
                Duration.ofHours(24),
                threshold,
                Duration.ofMinutes(30),
                cost,
                null,
                null,
                Duration.ofDays(7),
                null);
    }

    private static String key(int bytes) {
        return Base64.getEncoder().encodeToString(new byte[bytes]);
    }

    @Test
    void requiresSigningKeyOfAtLeast32Bytes() {
        assertThatThrownBy(() -> new AuthSettings(props("", 5, 12)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MASTERSMITH_AUTH_SIGNING_KEY");
        String short31 = key(31);
        assertThatThrownBy(() -> new AuthSettings(props(short31, 5, 12)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(short31));
        assertThatThrownBy(() -> new AuthSettings(props("not base64!", 5, 12)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(new AuthSettings(props(key(32), 5, 12)).lockThreshold()).isEqualTo(5);
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertThatThrownBy(() -> new AuthSettings(props(key(32), 0, 12)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MASTERSMITH_AUTH_LOCK_THRESHOLD");
        assertThatThrownBy(() -> new AuthSettings(props(key(32), 5, 3)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MASTERSMITH_AUTH_PASSWORD_BCRYPT_COST");
        assertThatThrownBy(() -> new AuthSettings(props(key(32), 5, 32)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MASTERSMITH_AUTH_PASSWORD_BCRYPT_COST");
    }

    @Test
    void acceptsBoundaryValues() {
        assertThat(new AuthSettings(props(key(32), 1, 12)).lockThreshold()).isEqualTo(1);
        assertThat(new AuthSettings(props(key(32), 5, 4)).bcryptCost()).isEqualTo(4);
        assertThat(new AuthSettings(props(key(32), 5, 31)).bcryptCost()).isEqualTo(31);
    }
}
