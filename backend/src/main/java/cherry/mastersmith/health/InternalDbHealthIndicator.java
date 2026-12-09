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

import java.sql.Connection;
import java.sql.Statement;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * 制限時間付きの内部DB の確認（PLT-051）。
 *
 * <p>専用のスレッド1本で接続を借りて {@code SELECT 1} を流す。前の確認が終わっていなければ、新しい確認を始めずに DOWN にする。
 */
public class InternalDbHealthIndicator implements HealthIndicator, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(InternalDbHealthIndicator.class);

    private final DataSource dataSource;
    private final long timeoutMillis;
    private final ExecutorService executor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public InternalDbHealthIndicator(DataSource dataSource, HealthProperties properties) {
        this.dataSource = dataSource;
        this.timeoutMillis = properties.dbTimeout().toMillis();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "internal-db-health");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public Health health() {
        if (!running.compareAndSet(false, true)) {
            log.atWarn()
                    .setMessage("Internal DB health check failed")
                    .addKeyValue("reason", "previous-check-running")
                    .log();
            return Health.down().build();
        }
        Future<?> future;
        try {
            future = executor.submit(this::check);
        } catch (RejectedExecutionException e) {
            running.set(false);
            log.atWarn()
                    .setMessage("Internal DB health check failed")
                    .addKeyValue("reason", "submit-failed")
                    .addKeyValue("errorType", e.getClass().getName())
                    .log();
            return Health.down().build();
        }
        try {
            future.get(timeoutMillis, TimeUnit.MILLISECONDS);
            return Health.up().build();
        } catch (TimeoutException e) {
            future.cancel(true);
            log.atWarn()
                    .setMessage("Internal DB health check failed")
                    .addKeyValue("reason", "timeout")
                    .addKeyValue("timeoutMillis", timeoutMillis)
                    .log();
            return Health.down().build();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return error(e);
        } catch (ExecutionException e) {
            return error(e.getCause() != null ? e.getCause() : e);
        }
    }

    private Health error(Throwable cause) {
        log.atWarn()
                .setMessage("Internal DB health check failed")
                .addKeyValue("reason", "error")
                .addKeyValue("errorType", cause.getClass().getName())
                .log();
        return Health.down().build();
    }

    private Void check() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.setQueryTimeout((int) Math.max(1, (timeoutMillis + 999) / 1000));
            statement.execute("SELECT 1");
            return null;
        } finally {
            running.set(false);
        }
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
