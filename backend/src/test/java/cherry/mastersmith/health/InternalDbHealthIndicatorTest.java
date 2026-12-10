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
package cherry.mastersmith.health;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.health.contributor.Status;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class InternalDbHealthIndicatorTest {

    /** 接続を返す処理だけを差し替えた DataSource。 */
    interface ConnectionSupplier {
        Connection get() throws SQLException;
    }

    static DataSource dataSource(ConnectionSupplier supplier) {
        return (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getConnection" -> supplier.get();
                    case "getLogWriter" -> (PrintWriter) null;
                    case "getParentLogger" -> Logger.getGlobal();
                    default -> null;
                });
    }

    private final ch.qos.logback.classic.Logger logger =
            (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(InternalDbHealthIndicator.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseLogs() {
        logger.detachAppender(appender);
    }

    /** DOWN にしたときの WARN のキーと値（出た順）。 */
    private List<Map<String, Object>> downLogs() {
        return appender.list.stream()
                .peek(e -> {
                    assertThat(e.getLevel()).isEqualTo(Level.WARN);
                    assertThat(e.getFormattedMessage()).isEqualTo("Internal DB health check failed");
                })
                .map(e -> e.getKeyValuePairs().stream().collect(Collectors.toMap(p -> p.key, p -> p.value)))
                .toList();
    }

    static InternalDbHealthIndicator indicator(DataSource ds, long millis) {
        return new InternalDbHealthIndicator(ds, new HealthProperties(Duration.ofMillis(millis)));
    }

    @Test
    void upWhenSelectWorks() {
        DriverManagerDataSource h2 = new DriverManagerDataSource("jdbc:h2:mem:health");
        var indicator = indicator(h2, 2000);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        assertThat(appender.list).isEmpty();
        indicator.destroy();
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        assertThat(downLogs())
                .singleElement()
                .satisfies(kv -> assertThat(kv)
                        .containsEntry("reason", "submit-failed")
                        .containsEntry("errorType", RejectedExecutionException.class.getName()));
    }

    @Test
    void downWhenConnectionFails() {
        var indicator = indicator(
                dataSource(() -> {
                    throw new SQLException("connect failed", "08001");
                }),
                2000);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        assertThat(downLogs())
                .singleElement()
                .satisfies(kv -> assertThat(kv)
                        .containsEntry("reason", "error")
                        .containsEntry("errorType", SQLException.class.getName()));
        indicator.destroy();
    }

    @Test
    void downOnTimeout() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        var indicator = indicator(
                dataSource(() -> {
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    throw new SQLException("late");
                }),
                100);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        assertThat(downLogs())
                .singleElement()
                .satisfies(
                        kv -> assertThat(kv).containsEntry("reason", "timeout").containsEntry("timeoutMillis", 100L));
        release.countDown();
        indicator.destroy();
    }

    @Test
    void downWhilePreviousCheckIsStillRunning() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        var indicator = indicator(
                dataSource(() -> {
                    started.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        // 中断されても待ちを続ける
                        try {
                            release.await();
                        } catch (InterruptedException again) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    throw new SQLException("late");
                }),
                100);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        started.await();
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        assertThat(downLogs()).extracting(kv -> kv.get("reason")).containsExactly("timeout", "previous-check-running");
        release.countDown();
        indicator.destroy();
    }
}
