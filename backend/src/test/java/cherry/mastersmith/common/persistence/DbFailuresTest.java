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

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;

class DbFailuresTest {

    @Test
    void detectsLockFailures() {
        assertThat(DbFailures.isLockFailure(new CannotAcquireLockException("x")))
                .isTrue();
        assertThat(DbFailures.isLockFailure(new RuntimeException(new SQLException("x", "55P03"))))
                .isTrue();
        assertThat(DbFailures.isLockFailure(new RuntimeException(new SQLException("x", "HY000", 50200))))
                .isTrue();
        assertThat(DbFailures.isLockFailure(new RuntimeException("x"))).isFalse();
    }

    @Test
    void detectsConstraintViolationsByName() {
        SQLException unique = new SQLException("Unique index violation: PUBLIC.UK_USERS_EMAIL ...", "23505");
        RuntimeException wrapped = new DataIntegrityViolationException("x", unique);
        assertThat(DbFailures.isUniqueViolation(wrapped)).isTrue();
        assertThat(DbFailures.isUniqueViolationOf(wrapped, "uk_users_email")).isTrue();
        assertThat(DbFailures.isUniqueViolationOf(wrapped, "uk_roles_name_key")).isFalse();
        assertThat(DbFailures.isIntegrityViolation(wrapped)).isTrue();
        SQLException fk = new SQLException("violates foreign key constraint \"fk_group_members_group\"", "23503");
        assertThat(DbFailures.isForeignKeyViolationOf(fk, "FK_GROUP_MEMBERS_GROUP"))
                .isTrue();
    }
}
