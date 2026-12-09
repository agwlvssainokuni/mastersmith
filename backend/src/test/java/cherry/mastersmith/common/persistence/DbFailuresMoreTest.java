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
package cherry.mastersmith.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.common.error.ErrorLogging;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class DbFailuresMoreTest {

    static class LockTimeoutException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    @Test
    void detectsLockFailuresAndViolations() {
        assertThat(DbFailures.isLockFailure(new SQLException("x", "HYT00"))).isTrue();
        assertThat(DbFailures.isLockFailure(new SQLException("x", "55P03"))).isTrue();
        assertThat(DbFailures.isLockFailure(new SQLException("x", "40P01"))).isTrue();
        assertThat(DbFailures.isLockFailure(new SQLException("x", null, 50200))).isTrue();
        assertThat(DbFailures.isLockFailure(new RuntimeException(new LockTimeoutException())))
                .isTrue();
        assertThat(DbFailures.isLockFailure(new SQLException("x", "23505"))).isFalse();
        assertThat(DbFailures.isLockFailure(new IllegalStateException())).isFalse();
        var unique = new DataIntegrityViolationException("x", new SQLException("dup UK_USERS_EMAIL", "23505"));
        assertThat(DbFailures.isUniqueViolation(unique)).isTrue();
        assertThat(DbFailures.isForeignKeyViolation(unique)).isFalse();
        assertThat(DbFailures.isForeignKeyViolation(new SQLException("fk", "23503")))
                .isTrue();
        assertThat(DbFailures.isIntegrityViolation(unique)).isTrue();
        assertThat(DbFailures.isIntegrityViolation(new IllegalStateException())).isFalse();
    }

    @Test
    void logsFailuresWithoutExceptionTextForLocks() {
        ErrorLogging.expected("VALIDATION_FAILED", 400, null);
        ErrorLogging.expected("VALIDATION_FAILED", 400, new IllegalArgumentException("x"));
        ErrorLogging.unexpected("INTERNAL_ERROR", 500, new SQLException("row values", "55P03"));
        ErrorLogging.unexpected("INTERNAL_ERROR", 500, new IllegalStateException("boom"));
        ErrorLogging.unexpected("INTERNAL_ERROR", 500, null);
    }
}
