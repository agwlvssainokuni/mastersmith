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

import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class InternalDbStartupFailureTest {

    /** Flyway の移行の文の失敗に見立てた例外（分類はクラスの単純な名前で行う）。 */
    static class FlywayMigrateException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        FlywayMigrateException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Flyway の検証の失敗に見立てた例外。 */
    static class FlywayValidateException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        FlywayValidateException(String message) {
            super(message);
        }
    }

    @Test
    void classifiesConnectionFailuresBySqlState() {
        for (String state : new String[] {"08001", "28P01", "3D000"}) {
            var c = InternalDbStartupFailure.classify(
                    new RuntimeException("wrapped", new SQLException("secret host", state)));
            assertThat(c.kind()).isEqualTo(InternalDbFailureKind.CONNECTION_FAILED);
            assertThat(c.sqlState()).isEqualTo(state);
        }
    }

    @Test
    void classifiesMigrationFailureWithVersion() {
        var c = InternalDbStartupFailure.classify(new FlywayMigrateException(
                "Migration V9__u1_user_suspension.sql failed", new SQLException("bad", "42S22")));
        assertThat(c.kind()).isEqualTo(InternalDbFailureKind.MIGRATION_FAILED);
        assertThat(c.migrationVersion()).isEqualTo("9");
        assertThat(c.sqlState()).isEqualTo("42S22");
    }

    @Test
    void classifiesLockTimeoutAsMigrationFailureWithoutVersion() {
        var c = InternalDbStartupFailure.classify(new RuntimeException(new SQLException("lock", "55P03")));
        assertThat(c.kind()).isEqualTo(InternalDbFailureKind.MIGRATION_FAILED);
        assertThat(c.migrationVersion()).isNull();
        assertThat(c.sqlState()).isEqualTo("55P03");
    }

    @Test
    void classifiesValidationFailureWithVersion() {
        var c = InternalDbStartupFailure.classify(
                new FlywayValidateException(
                        "Validate failed: Migrations have failed validation\nMigration checksum mismatch for migration version 3"));
        assertThat(c.kind()).isEqualTo(InternalDbFailureKind.MIGRATION_VALIDATION_FAILED);
        assertThat(c.migrationVersion()).isEqualTo("3");
        assertThat(c.sqlState()).isNull();
    }

    @Test
    void classifiesOthersAsUnknown() {
        var c = InternalDbStartupFailure.classify(new IllegalStateException("x"));
        assertThat(c.kind()).isEqualTo(InternalDbFailureKind.UNKNOWN);
        assertThat(c.sqlState()).isNull();
    }

    @Test
    void listsExceptionTypesUpToDepthTen() {
        Throwable t = new IllegalStateException("leaf");
        for (int i = 0; i < 15; i++) {
            t = new RuntimeException(t);
        }
        String types = InternalDbStartupFailure.exceptionTypes(t);
        assertThat(types.split(",")).hasSize(10);
        assertThat(types).startsWith("java.lang.RuntimeException");
    }

    @Test
    void reportReturnsExceptionWithoutCause() {
        InternalDbStartupException e = InternalDbStartupFailure.report(new SQLException("x", "08001"));
        assertThat(e.getMessage()).isEqualTo("Internal DB startup failed: CONNECTION_FAILED");
        assertThat(e.getCause()).isNull();
    }
}
