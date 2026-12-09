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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 対象DB の結合テストのコンテナ（版を固定したイメージ。テストの間で使い回す）。 */
public final class TargetDbContainers {

    /** PostgreSQL 18.6（版のタグとダイジェストで固定）。 */
    public static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse(
                    "postgres:18.6@sha256:e3d24f6906d0760bf4da0dae872415391ededefad23fd471c47dc53b0ddf3c42")
            .asCompatibleSubstituteFor("postgres");

    /** MySQL 26.10.0（ダイジェストで固定）。 */
    public static final DockerImageName MYSQL_IMAGE = DockerImageName.parse(
                    "mysql@sha256:3819b2b23835c4a73c8b022fafc33c8095c0f81c929a8b7a84613d2fba6c52f5")
            .asCompatibleSubstituteFor("mysql");

    /** MariaDB 11.8.5（ダイジェストで固定）。 */
    public static final DockerImageName MARIADB_IMAGE = DockerImageName.parse(
                    "mariadb@sha256:345fa26d595e8c7fe298e0c4098ed400356f502458769c8902229b3437d6da2b")
            .asCompatibleSubstituteFor("mariadb");

    private static PostgreSQLContainer postgres;
    private static MySQLContainer mysql;
    private static MariaDBContainer mariadb;

    private TargetDbContainers() {}

    public static synchronized PostgreSQLContainer postgres() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer(POSTGRES_IMAGE)
                    .withDatabaseName("app")
                    .withUsername("admin")
                    .withPassword("admin-pass");
            postgres.start();
        }
        return postgres;
    }

    public static synchronized MySQLContainer mysql() {
        if (mysql == null) {
            mysql = new MySQLContainer(MYSQL_IMAGE)
                    .withDatabaseName("app")
                    .withUsername("admin")
                    .withPassword("admin-pass");
            mysql.start();
        }
        return mysql;
    }

    public static synchronized MariaDBContainer mariadb() {
        if (mariadb == null) {
            mariadb = new MariaDBContainer(MARIADB_IMAGE)
                    .withDatabaseName("app")
                    .withUsername("admin")
                    .withPassword("admin-pass");
            mariadb.start();
        }
        return mariadb;
    }

    /** 管理者の接続で SQL を流す。 */
    public static void execute(JdbcDatabaseContainer<?> container, String... sqls) {
        String user = container instanceof PostgreSQLContainer ? container.getUsername() : "root";
        try (Connection c = DriverManager.getConnection(container.getJdbcUrl(), user, container.getPassword());
                Statement s = c.createStatement()) {
            for (String sql : sqls) {
                s.execute(sql);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** アプリの設定（読み取りと書き込みのアカウントは管理者を使う）。 */
    public static TargetDbProperties properties(String type, JdbcDatabaseContainer<?> container, String schema) {
        String user = container instanceof PostgreSQLContainer ? container.getUsername() : "root";
        return new TargetDbProperties(
                type,
                container.getHost(),
                Integer.toString(container.getFirstMappedPort()),
                "app",
                schema,
                user,
                container.getPassword(),
                null,
                null,
                null,
                null,
                new TargetDbProperties.Write(user, container.getPassword(), null));
    }
}
