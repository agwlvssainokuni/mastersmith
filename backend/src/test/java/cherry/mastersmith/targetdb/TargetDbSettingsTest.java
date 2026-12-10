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
package cherry.mastersmith.targetdb;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TargetDbSettingsTest {

    static TargetDbProperties props(
            String type,
            String host,
            String port,
            String database,
            String connectTimeout,
            String list,
            String idle,
            String writeUser,
            String writePass) {
        return new TargetDbProperties(
                type,
                host,
                port,
                database,
                "app",
                "reader",
                "secret-pass",
                connectTimeout,
                new TargetDbProperties.QueryTimeout(null, null, list, null, null, null),
                null,
                new TargetDbProperties.Pool(null, idle),
                new TargetDbProperties.Write(writeUser, writePass, null));
    }

    static TargetDbProperties ok(String type) {
        return props(type, "db.example.com", "5432", "app", null, null, null, null, null);
    }

    @Test
    void notUsedWhenAllBlank() {
        TargetDbSettings s = TargetDbSettings.evaluate(
                new TargetDbProperties(" ", null, "", null, null, null, null, null, null, null, null, null));
        assertThat(s.state()).isEqualTo(TargetDbSettings.State.NOT_USED);
        assertThat(s.invalidItems()).isEmpty();
    }

    @Test
    void usableWithValidValues() {
        assertThat(TargetDbSettings.evaluate(ok("postgresql")).usable()).isTrue();
        assertThat(TargetDbSettings.evaluate(ok("POSTGRESQL")).usable()).isTrue();
        assertThat(TargetDbSettings.evaluate(props("mysql", "db", "65535", "app", "250ms", null, "10s", null, null))
                        .usable())
                .isTrue();
    }

    @Test
    void reportsInvalidItemsByName() {
        assertThat(TargetDbSettings.evaluate(ok("oracle")).invalidItems())
                .containsExactly("mastersmith.target-db.type");
        for (String port : new String[] {"0", "65536", "abc"}) {
            assertThat(TargetDbSettings.evaluate(props("mysql", "db", port, "app", null, null, null, null, null))
                            .invalidItems())
                    .containsExactly("mastersmith.target-db.port");
        }
        assertThat(TargetDbSettings.evaluate(
                                props("mysql", "db.example.com:5432", "1", "app", null, null, null, null, null))
                        .invalidItems())
                .containsExactly("mastersmith.target-db.host");
        assertThat(TargetDbSettings.evaluate(props("mysql", "db", "1", "app?user=x", null, null, null, null, null))
                        .invalidItems())
                .containsExactly("mastersmith.target-db.database");
        assertThat(TargetDbSettings.evaluate(props("mysql", "db", "1", "app", "249ms", null, null, null, null))
                        .invalidItems())
                .containsExactly("mastersmith.target-db.connect-timeout");
        assertThat(TargetDbSettings.evaluate(props("mysql", "db", "1", "app", null, "999ms", null, null, null))
                        .invalidItems())
                .containsExactly("mastersmith.target-db.query-timeout.list");
        assertThat(TargetDbSettings.evaluate(props("mysql", "db", "1", "app", null, null, "9s", null, null))
                        .invalidItems())
                .containsExactly("mastersmith.target-db.pool.idle-timeout");
    }

    @Test
    void writeSettings() {
        TargetDbSettings none = TargetDbSettings.evaluate(ok("mysql"));
        assertThat(none.writeEnabled()).isFalse();
        assertThat(none.invalidWriteItems()).isEmpty();
        TargetDbSettings half =
                TargetDbSettings.evaluate(props("mysql", "db", "1", "app", null, null, null, "w", null));
        assertThat(half.writeEnabled()).isFalse();
        assertThat(half.invalidWriteItems()).containsExactly("mastersmith.target-db.write.password");
        assertThat(TargetDbSettings.evaluate(props("mysql", "db", "1", "app", null, null, null, "w", "p"))
                        .writeEnabled())
                .isTrue();
    }

    @Test
    void toStringHidesSecrets() {
        TargetDbSettings settings = TargetDbSettings.evaluate(
                props("mysql", "db.example.com", "3306", "app", null, null, null, "write-user", "write-secret"));
        // 書き込みの利用者とパスワードがそろい、書き込みが有効な設定でも隠す
        assertThat(settings.writeEnabled()).isTrue();
        String text = settings.toString();
        assertThat(text)
                .doesNotContain("db.example.com")
                .doesNotContain("secret-pass")
                .doesNotContain("write-user")
                .doesNotContain("write-secret")
                .doesNotContain("3306")
                .doesNotContain("reader");
    }
}
