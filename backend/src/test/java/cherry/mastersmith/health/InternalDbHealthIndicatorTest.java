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

import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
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

    static InternalDbHealthIndicator indicator(DataSource ds, long millis) {
        return new InternalDbHealthIndicator(ds, new HealthProperties(Duration.ofMillis(millis)));
    }

    @Test
    void upWhenSelectWorks() {
        DriverManagerDataSource h2 = new DriverManagerDataSource("jdbc:h2:mem:health");
        var indicator = indicator(h2, 2000);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        indicator.destroy();
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void downWhenConnectionFails() {
        var indicator = indicator(
                dataSource(() -> {
                    throw new SQLException("connect failed", "08001");
                }),
                2000);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        indicator.destroy();
    }

    @Test
    void downOnTimeoutAndWhilePreviousCheckRuns() throws Exception {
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
        release.countDown();
        indicator.destroy();
    }
}
