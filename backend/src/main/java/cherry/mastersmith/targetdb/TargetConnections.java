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

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.DisposableBean;

/**
 * 対象DB の読み取りと書き込みの接続プール（BIZ-004）。起動時には接続せず、初めて借りるときに作る。
 */
public class TargetConnections implements DisposableBean {

    private final TargetDbSettings settings;
    private final ExecutorService networkTimeoutExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "target-db-network-timeout");
        t.setDaemon(true);
        return t;
    });
    private volatile HikariDataSource read;
    private volatile HikariDataSource write;

    public TargetConnections(TargetDbSettings settings) {
        this.settings = settings;
    }

    public TargetDbSettings settings() {
        return settings;
    }

    /** 読み取りの接続を借りる（目的の上限 + 5 秒を通信の待ちに付け直す）。 */
    public Connection borrowRead(TargetDbSettings.Purpose purpose) throws SQLException {
        HikariDataSource ds = readPool();
        Connection c = ds.getConnection();
        try {
            c.setNetworkTimeout(networkTimeoutExecutor, (int)
                    settings.timeout(purpose).plusSeconds(5).toMillis());
        } catch (SQLException | RuntimeException e) {
            c.close();
            throw e;
        }
        return c;
    }

    /** 書き込みの接続を借りる（自動の確定を切り、READ COMMITTED にする）。 */
    public Connection borrowWrite() throws SQLException {
        HikariDataSource ds = writePool();
        Connection c = ds.getConnection();
        try {
            c.setNetworkTimeout(networkTimeoutExecutor, (int) settings.timeout(TargetDbSettings.Purpose.WRITE)
                    .plusSeconds(5)
                    .toMillis());
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
        } catch (SQLException | RuntimeException e) {
            c.close();
            throw e;
        }
        return c;
    }

    /** 時間切れ・通信の断絶で失敗した接続をプールへ戻さずに捨てる。 */
    public void evict(Connection connection) {
        HikariDataSource r = read;
        HikariDataSource w = write;
        try {
            if (r != null) {
                r.evictConnection(connection);
            }
            if (w != null) {
                w.evictConnection(connection);
            }
        } catch (RuntimeException e) {
            // 捨てられなくても応答は変えない
        }
    }

    private synchronized HikariDataSource readPool() {
        if (read == null) {
            read = create(
                    "mastersmith-target-read",
                    settings.username(),
                    settings.password(),
                    settings.poolMaximumSize(),
                    true,
                    settings.readSocketTimeout(),
                    readInitSql());
        }
        return read;
    }

    private synchronized HikariDataSource writePool() {
        if (write == null) {
            write = create(
                    "mastersmith-target-write",
                    settings.writeUsername(),
                    settings.writePassword(),
                    settings.writePoolMaximumSize(),
                    false,
                    settings.timeout(TargetDbSettings.Purpose.WRITE).plusSeconds(5),
                    writeInitSql());
        }
        return write;
    }

    private String readInitSql() {
        return settings.product() == DbProduct.POSTGRESQL ? "SET TIME ZONE 'UTC'" : "SET time_zone = '+00:00'";
    }

    private String writeInitSql() {
        return settings.product() == DbProduct.POSTGRESQL
                ? "SET TIME ZONE 'UTC'"
                : "SET time_zone = '+00:00', sql_mode = CONCAT_WS(',', NULLIF(@@sql_mode, ''), 'STRICT_ALL_TABLES')";
    }

    private HikariDataSource create(
            String name,
            String username,
            String password,
            int maxSize,
            boolean readOnly,
            Duration socketTimeout,
            String initSql) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(name);
        config.setJdbcUrl(settings.jdbcUrl());
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(maxSize);
        config.setMinimumIdle(0);
        config.setReadOnly(readOnly);
        config.setInitializationFailTimeout(-1);
        config.setConnectionTimeout(settings.connectTimeout().toMillis());
        config.setValidationTimeout(Math.max(250, settings.connectTimeout().toMillis()));
        config.setIdleTimeout(settings.poolIdleTimeout().toMillis());
        config.setConnectionInitSql(initSql);
        config.setRegisterMbeans(false);
        long connectMillis = settings.connectTimeout().plusSeconds(2).toMillis();
        Properties props = new Properties();
        switch (settings.product()) {
            case MYSQL -> {
                props.setProperty("connectTimeout", Long.toString(connectMillis));
                props.setProperty("socketTimeout", Long.toString(socketTimeout.toMillis()));
                props.setProperty("allowLoadLocalInfile", "false");
                props.setProperty("allowUrlInLocalInfile", "false");
                props.setProperty("useAffectedRows", "false");
                // 時点の値を JVM のタイムゾーンで変換しない（セッションは UTC。BIZ-076）
                props.setProperty("connectionTimeZone", "UTC");
                props.setProperty("forceConnectionTimeZoneToSession", "false");
            }
            case MARIADB -> {
                props.setProperty("connectTimeout", Long.toString(connectMillis));
                props.setProperty("socketTimeout", Long.toString(socketTimeout.toMillis()));
                props.setProperty("allowLocalInfile", "false");
                props.setProperty("useAffectedRows", "false");
            }
            case POSTGRESQL -> {
                props.setProperty("connectTimeout", Long.toString(Math.max(1, (connectMillis + 999) / 1000)));
                props.setProperty("socketTimeout", Long.toString(Math.max(1, (socketTimeout.toMillis() + 999) / 1000)));
                // 文字の値を型の決まっていない値として送り、uuid などの列とも比べられるようにする
                props.setProperty("stringtype", "unspecified");
            }
        }
        config.setDataSourceProperties(props);
        return new HikariDataSource(config);
    }

    @Override
    public void destroy() {
        if (read != null) {
            read.close();
        }
        if (write != null) {
            write.close();
        }
        networkTimeoutExecutor.shutdownNow();
    }
}
