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
import static org.assertj.core.api.Assertions.tuple;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cherry.mastersmith.common.error.ErrorLogging;
import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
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
        Logger logger = (Logger) LoggerFactory.getLogger(ErrorLogging.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            ErrorLogging.expected("VALIDATION_FAILED", 400, null);
            ErrorLogging.expected("VALIDATION_FAILED", 400, new IllegalArgumentException("x"));
            ErrorLogging.unexpected("INTERNAL_ERROR", 500, new SQLException("row values", "55P03"));
            ErrorLogging.unexpected("INTERNAL_ERROR", 500, new IllegalStateException("boom"));
            ErrorLogging.unexpected("INTERNAL_ERROR", 500, null);
        } finally {
            logger.detachAppender(appender);
        }

        var events = appender.list;
        assertThat(events)
                .extracting(ILoggingEvent::getLevel, ILoggingEvent::getFormattedMessage)
                .containsExactly(
                        tuple(Level.WARN, "Request failed"),
                        tuple(Level.WARN, "Request failed"),
                        tuple(Level.ERROR, "Request failed"),
                        tuple(Level.ERROR, "Request failed"),
                        tuple(Level.ERROR, "Request failed"));
        // 想定内の失敗: スタックトレースなし。例外があれば型だけ
        assertThat(events.get(0).getThrowableProxy()).isNull();
        assertThat(keyValues(events.get(0)))
                .containsEntry("code", "VALIDATION_FAILED")
                .containsEntry("status", 400)
                .doesNotContainKey("exceptionType");
        assertThat(events.get(1).getThrowableProxy()).isNull();
        assertThat(keyValues(events.get(1))).containsEntry("exceptionType", IllegalArgumentException.class.getName());
        // 排他の失敗: 例外の文（row values）とスタックトレースを出さず、例外の型だけ
        assertThat(events.get(2).getThrowableProxy()).isNull();
        assertThat(keyValues(events.get(2)))
                .containsEntry("code", "INTERNAL_ERROR")
                .containsEntry("status", 500)
                .containsEntry("exceptionClass", SQLException.class.getName());
        assertThat(keyValues(events.get(2)).values())
                .noneMatch(v -> String.valueOf(v).contains("row values"));
        // ほかの想定外の失敗: 例外（文とスタックトレース）を付ける
        assertThat(events.get(3).getThrowableProxy()).isNotNull();
        assertThat(events.get(3).getThrowableProxy().getClassName()).isEqualTo(IllegalStateException.class.getName());
        assertThat(events.get(3).getThrowableProxy().getMessage()).isEqualTo("boom");
        assertThat(keyValues(events.get(3))).doesNotContainKey("exceptionClass");
        // 例外が無いとき: 例外なしの ERROR
        assertThat(events.get(4).getThrowableProxy()).isNull();
        assertThat(keyValues(events.get(4))).containsEntry("code", "INTERNAL_ERROR");
    }

    private static Map<String, Object> keyValues(ILoggingEvent event) {
        return event.getKeyValuePairs().stream().collect(Collectors.toMap(p -> p.key, p -> p.value));
    }
}
