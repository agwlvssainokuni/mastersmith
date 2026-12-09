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

import cherry.mastersmith.targetdb.TargetDbErrors.Kind;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.Test;

class TargetDbErrorsTest {

    static SQLException sql(String state, int code) {
        return new SQLException("x", state, code);
    }

    @Test
    void classifiesReads() {
        assertThat(TargetDbErrors.classifyRead(new SQLTransientConnectionException("x")))
                .isEqualTo(Kind.BORROW);
        assertThat(TargetDbErrors.classifyRead(new SQLTimeoutException("x"))).isEqualTo(Kind.TIMEOUT);
        assertThat(TargetDbErrors.classifyRead(new RuntimeException(new SocketTimeoutException())))
                .isEqualTo(Kind.TIMEOUT);
        assertThat(TargetDbErrors.classifyRead(sql("57014", 0))).isEqualTo(Kind.TIMEOUT);
        assertThat(TargetDbErrors.classifyRead(sql("70100", 0))).isEqualTo(Kind.TIMEOUT);
        assertThat(TargetDbErrors.classifyRead(sql("08006", 0))).isEqualTo(Kind.DISCONNECTED);
        assertThat(TargetDbErrors.classifyRead(new RuntimeException(new IOException())))
                .isEqualTo(Kind.DISCONNECTED);
        assertThat(TargetDbErrors.classifyRead(sql("42P01", 0))).isEqualTo(Kind.MISSING_OBJECT);
        assertThat(TargetDbErrors.classifyRead(sql("42000", 1146))).isEqualTo(Kind.MISSING_OBJECT);
        assertThat(TargetDbErrors.classifyRead(sql("22P02", 0))).isEqualTo(Kind.VALUE_TYPE);
        assertThat(TargetDbErrors.classifyRead(sql("HY000", 1366))).isEqualTo(Kind.VALUE_TYPE);
        assertThat(TargetDbErrors.classifyRead(sql("HY000", 1))).isEqualTo(Kind.OTHER);
        assertThat(TargetDbErrors.classifyRead(sql(null, 0))).isEqualTo(Kind.OTHER);
        assertThat(TargetDbErrors.classifyRead(new IllegalStateException())).isEqualTo(Kind.OTHER);
    }

    @Test
    void classifiesWrites() {
        assertThat(TargetDbErrors.classifyWrite(sql("23505", 0))).isEqualTo(Kind.UNIQUE);
        assertThat(TargetDbErrors.classifyWrite(sql("23000", 1062))).isEqualTo(Kind.UNIQUE);
        assertThat(TargetDbErrors.classifyWrite(sql("23503", 0))).isEqualTo(Kind.FOREIGN_KEY);
        assertThat(TargetDbErrors.classifyWrite(sql("23000", 1451))).isEqualTo(Kind.FOREIGN_KEY);
        assertThat(TargetDbErrors.classifyWrite(sql("23000", 1452))).isEqualTo(Kind.FOREIGN_KEY);
        assertThat(TargetDbErrors.classifyWrite(sql("23502", 0))).isEqualTo(Kind.NOT_NULL);
        assertThat(TargetDbErrors.classifyWrite(sql("23000", 1048))).isEqualTo(Kind.NOT_NULL);
        assertThat(TargetDbErrors.classifyWrite(sql("HY000", 1364))).isEqualTo(Kind.NOT_NULL);
        assertThat(TargetDbErrors.classifyWrite(sql("42703", 0))).isEqualTo(Kind.MISSING_OBJECT);
        assertThat(TargetDbErrors.classifyWrite(sql("42000", 1054))).isEqualTo(Kind.MISSING_OBJECT);
        assertThat(TargetDbErrors.classifyWrite(sql("40001", 0))).isEqualTo(Kind.CONFLICT);
        assertThat(TargetDbErrors.classifyWrite(sql("40P01", 0))).isEqualTo(Kind.CONFLICT);
        assertThat(TargetDbErrors.classifyWrite(sql("HY000", 1205))).isEqualTo(Kind.CONFLICT);
        assertThat(TargetDbErrors.classifyWrite(sql("23514", 0))).isEqualTo(Kind.REJECTED);
        assertThat(TargetDbErrors.classifyWrite(sql("22001", 1406))).isEqualTo(Kind.REJECTED);
        assertThat(TargetDbErrors.classifyWrite(sql("HY000", 3819))).isEqualTo(Kind.REJECTED);
        assertThat(TargetDbErrors.classifyWrite(sql("57014", 0))).isEqualTo(Kind.TIMEOUT);
        assertThat(TargetDbErrors.classifyWrite(sql("08S01", 0))).isEqualTo(Kind.DISCONNECTED);
        assertThat(TargetDbErrors.classifyWrite(sql("XX000", 0))).isEqualTo(Kind.OTHER);
        assertThat(TargetDbErrors.classifyWrite(sql(null, 0))).isEqualTo(Kind.OTHER);
        assertThat(TargetDbErrors.classifyWrite(new IllegalStateException())).isEqualTo(Kind.OTHER);
        assertThat((Object) TargetDbErrors.sqlException(new RuntimeException("x")))
                .isNull();
    }
}
