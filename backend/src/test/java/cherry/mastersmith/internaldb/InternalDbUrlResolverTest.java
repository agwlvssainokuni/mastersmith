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
package cherry.mastersmith.internaldb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class InternalDbUrlResolverTest {

    @Test
    void resolvesH2() {
        assertThat(InternalDbUrlResolver.resolve("jdbc:h2:file:./data/mastersmith;DEFRAG_ALWAYS=TRUE"))
                .isEqualTo(InternalDbKind.H2);
    }

    @Test
    void resolvesPostgresql() {
        InternalDbKind kind = InternalDbUrlResolver.resolve("jdbc:postgresql://db:5432/x");
        assertThat(kind).isEqualTo(InternalDbKind.POSTGRESQL);
        assertThat(kind.migrationLocation()).isEqualTo("classpath:db/migration-postgresql");
        assertThat(kind.connectionInitSql()).isEqualTo("SET lock_timeout = '2s'");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rejectsEmptyUrl(String url) {
        assertThatThrownBy(() -> InternalDbUrlResolver.resolve(url))
                .isInstanceOfSatisfying(
                        InternalDbStartupException.class,
                        e -> assertThat(e.failureKind()).isEqualTo(InternalDbFailureKind.EMPTY_URL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:mysql://db:3306/x", "JDBC:H2:mem:x", " jdbc:h2:mem:x", "jdbc:mariadb://db/x"})
    void rejectsUnsupportedKinds(String url) {
        assertThatThrownBy(() -> InternalDbUrlResolver.resolve(url))
                .isInstanceOfSatisfying(InternalDbStartupException.class, e -> {
                    assertThat(e.failureKind()).isEqualTo(InternalDbFailureKind.UNSUPPORTED_KIND);
                    assertThat(e.getMessage()).isEqualTo("Internal DB startup failed: UNSUPPORTED_KIND");
                    assertThat(e.getCause()).isNull();
                });
    }
}
