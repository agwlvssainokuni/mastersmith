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
import static org.assertj.core.api.Assertions.catchThrowable;

import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import cherry.mastersmith.targetdb.TargetDbContainers;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 内部DB を PostgreSQL にしたときの振る舞い（IDB-033・IDB-034・IDB-038）。 */
@Tag("internal-db-postgres")
@WebIntegrationTest
class InternalDbPostgresIT extends ApiTestBase {

    @Autowired
    HikariDataSource dataSource;

    static String url() {
        var pg = TargetDbContainers.postgres();
        return "jdbc:postgresql://" + pg.getHost() + ":" + pg.getFirstMappedPort() + "/internal_it";
    }

    @DynamicPropertySource
    static void internalDb(DynamicPropertyRegistry registry) {
        var pg = TargetDbContainers.postgres();
        TargetDbContainers.execute(
                pg, "DROP DATABASE IF EXISTS internal_it WITH (FORCE)", "CREATE DATABASE internal_it");
        registry.add("spring.datasource.url", InternalDbPostgresIT::url);
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
    }

    @Test
    void appliesAllMigrationsAndSetsLockTimeout() {
        assertThat(jdbc.sql("SHOW lock_timeout").query(String.class).single()).isEqualTo("2s");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL")
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
    }

    @Test
    void loginWorks() {
        String email = TestUsers.uniqueEmail("pg");
        users.create(email, true);
        var session = AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        assertThat(call("GET", "/api/admin/users", session.accessToken(), null).statusCode())
                .isEqualTo(200);
    }

    @Test
    void waitingForRowLockFailsAfterAboutTwoSeconds() throws Exception {
        String email = TestUsers.uniqueEmail("lock");
        long userId = users.create(email, false);
        var pg = TargetDbContainers.postgres();
        try (Connection holder = DriverManager.getConnection(url(), pg.getUsername(), pg.getPassword())) {
            holder.setAutoCommit(false);
            try (Statement s = holder.createStatement()) {
                s.execute("SELECT * FROM users WHERE user_id = " + userId + " FOR UPDATE");
            }
            Instant start = Instant.now();
            Throwable failure = catchThrowable(() -> jdbc.sql("UPDATE users SET display_name = 'x' WHERE user_id = ?")
                    .param(userId)
                    .update());
            Duration waited = Duration.between(start, Instant.now());
            holder.rollback();
            assertThat(failure).isNotNull();
            assertThat(DbFailures.isLockFailure(failure)).isTrue();
            assertThat(waited).isBetween(Duration.ofMillis(1500), Duration.ofMillis(5000));
        }
    }

    @Test
    void forUpdateTimeoutBecomesBusyAndLockTimeoutReturnsToTwoSeconds() throws Exception {
        String admin = TestUsers.uniqueEmail("pgadmin");
        users.create(admin, true);
        String token = AuthHttp.loginOk(http, admin, TestUsers.PASSWORD).accessToken();
        long targetId = users.create(TestUsers.uniqueEmail("pgtarget"), false);
        var pg = TargetDbContainers.postgres();
        try (Connection holder = DriverManager.getConnection(url(), pg.getUsername(), pg.getPassword())) {
            holder.setAutoCommit(false);
            try (Statement s = holder.createStatement()) {
                s.execute("SELECT * FROM users WHERE user_id = " + targetId + " FOR UPDATE");
            }
            Instant start = Instant.now();
            var response = call("POST", "/api/admin/users/" + targetId + "/suspend", token, null);
            Duration waited = Duration.between(start, Instant.now());
            holder.rollback();
            // FOR UPDATE の待ちの上限（3,000 ミリ秒）で切れ、混み合い（409）になる（IDB-034・IDB-035）
            assertThat(response.statusCode()).isEqualTo(409);
            assertThat(json(response).get("code").asString()).isEqualTo("USER_ADMIN_BUSY");
            assertThat(waited).isBetween(Duration.ofMillis(2500), Duration.ofMillis(8000));
        }
        // 上限切れの後も、接続の待ちの上限は 2 秒のまま（IDB-034: FOR UPDATE の上限は問い合わせの間だけ上書きし、
        // 終わると接続の 2 秒へ戻る）。プールの上限の数だけ接続を同時に借りて、プールのどの接続にも上書きが
        // 残っていないことを確かめる（同時に借りるので、プールにある接続をすべて見ることになる）。
        int poolSize = dataSource.getMaximumPoolSize();
        List<Connection> borrowed = new ArrayList<>();
        try {
            for (int i = 0; i < poolSize; i++) {
                borrowed.add(dataSource.getConnection());
            }
            for (Connection c : borrowed) {
                try (Statement s = c.createStatement();
                        ResultSet rs = s.executeQuery("SHOW lock_timeout")) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString(1)).isEqualTo("2s");
                }
            }
        } finally {
            for (Connection c : borrowed) {
                c.close();
            }
        }
        // 排他が解けた後は同じ操作が通る
        assertThat(call("POST", "/api/admin/users/" + targetId + "/suspend", token, null)
                        .statusCode())
                .isEqualTo(204);
    }
}
