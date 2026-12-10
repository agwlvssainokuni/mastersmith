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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.mastersmith.MasterSmithApplication;
import cherry.mastersmith.support.WebIntegrationTest;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class InternalDbStartupFailureIT {

    private static void start(String... args) {
        String[] all = new String[args.length + 2];
        all[0] = "--server.port=0";
        all[1] = "--spring.datasource.hikari.register-mbeans=false";
        System.arraycopy(args, 0, all, 2, args.length);
        new SpringApplicationBuilder(MasterSmithApplication.class).run(all);
    }

    /** 一時の置き場の H2 のファイルの接続先。 */
    private static String h2Url(Path dir) {
        return "jdbc:h2:file:" + dir.resolve("mastersmith").toAbsolutePath() + ";DEFRAG_ALWAYS=TRUE";
    }

    /** 一時の置き場の H2 で1度起動して移行を当て、止める。 */
    private static void startAndStop(String url) {
        new SpringApplicationBuilder(MasterSmithApplication.class)
                .run(
                        "--server.port=0",
                        "--spring.datasource.hikari.register-mbeans=false",
                        "--spring.datasource.url=" + url,
                        "--mastersmith.auth.signing-key=" + WebIntegrationTest.SIGNING_KEY,
                        "--mastersmith.auth.password-bcrypt-cost=4")
                .close();
    }

    private static void execute(String url, String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    /** 内部DB の起動の失敗として分類した ERROR の行。 */
    private static List<String> startupFailureLines(CapturedOutput output) {
        return errorLines(output).stream()
                .filter(line -> line.contains("\"logger\":\"" + InternalDbStartupFailure.class.getName() + "\""))
                .toList();
    }

    private static List<String> errorLines(CapturedOutput output) {
        return Arrays.stream(output.getOut().split("\n"))
                .filter(line -> line.contains("\"level\":\"ERROR\""))
                .toList();
    }

    @Test
    void stopsWithSingleErrorForUnsupportedKind(CapturedOutput output) {
        assertThatThrownBy(() -> start("--spring.datasource.url=jdbc:mysql://secret-host.example.com:3306/x"))
                .hasRootCauseInstanceOf(InternalDbStartupException.class)
                .rootCause()
                .hasMessage("Internal DB startup failed: UNSUPPORTED_KIND");
        List<String> errors = errorLines(output);
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst())
                .contains("\"message\":\"Internal DB startup failed\"")
                .contains("\"failureKind\":\"UNSUPPORTED_KIND\"")
                .contains("\"settingName\":\"spring.datasource.url\"")
                .contains("\"supportedKinds\":\"H2,POSTGRESQL\"");
        assertThat(output.getAll()).doesNotContain("secret-host");
    }

    @Test
    void stopsWithSingleErrorForEmptyUrl(CapturedOutput output) {
        assertThatThrownBy(() -> start("--spring.datasource.url="))
                .hasRootCauseInstanceOf(InternalDbStartupException.class)
                .rootCause()
                .hasMessage("Internal DB startup failed: EMPTY_URL");
        List<String> errors = errorLines(output);
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst())
                .contains("\"message\":\"Internal DB startup failed\"")
                .contains("\"failureKind\":\"EMPTY_URL\"")
                .contains("\"settingName\":\"spring.datasource.url\"")
                .contains("\"supportedKinds\":\"H2,POSTGRESQL\"");
    }

    @Test
    void stopsWithConnectionFailureForUnreachablePostgresql(CapturedOutput output) {
        assertThatThrownBy(() -> start(
                        "--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/secretdb?connectTimeout=1",
                        "--spring.datasource.username=secretuser",
                        "--spring.datasource.password=secretpass",
                        "--spring.datasource.hikari.connection-timeout=1000"))
                .hasRootCauseInstanceOf(InternalDbStartupException.class)
                .rootCause()
                .hasMessage("Internal DB startup failed: CONNECTION_FAILED");
        List<String> errors = errorLines(output);
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst())
                .contains("\"message\":\"Internal DB startup failed\"")
                .contains("\"failureKind\":\"CONNECTION_FAILED\"")
                .contains("\"sqlState\":\"08");
        assertThat(output.getAll()).doesNotContain("secretdb", "secretuser", "secretpass");
    }

    @Test
    void stopsWithMigrationFailedWhenMigrationCannotBeApplied(@TempDir Path dir, CapturedOutput output)
            throws SQLException {
        String url = h2Url(dir);
        startAndStop(url);
        // 移行の記録だけを消すと、次の起動で版 1 を当て直そうとし、表がもうあるので失敗する
        execute(url, "DELETE FROM \"flyway_schema_history\"");
        int before = startupFailureLines(output).size();

        assertThatThrownBy(() -> start(
                        "--spring.datasource.url=" + url,
                        "--mastersmith.auth.signing-key=" + WebIntegrationTest.SIGNING_KEY,
                        "--mastersmith.auth.password-bcrypt-cost=4"))
                .hasRootCauseInstanceOf(InternalDbStartupException.class)
                .rootCause()
                .hasMessage("Internal DB startup failed: MIGRATION_FAILED");
        // 分類した ERROR は1件。移行の失敗では Flyway（DbMigrate）も ERROR を1件出すため、ERROR の行の総数は見ない
        // （「ERROR を1件だけ」と食い違うかは仕様の判断が要る）
        List<String> errors = startupFailureLines(output);
        assertThat(errors).hasSize(before + 1);
        assertThat(errors.getLast())
                .contains("\"message\":\"Internal DB startup failed\"")
                .contains("\"failureKind\":\"MIGRATION_FAILED\"")
                .contains("\"migrationVersion\":\"1\"")
                .contains("\"exceptionTypes\":\"")
                .contains("FlywayMigrateException");
    }

    @Test
    void stopsWithMigrationValidationFailedWhenAppliedMigrationDiffers(@TempDir Path dir, CapturedOutput output)
            throws SQLException {
        String url = h2Url(dir);
        startAndStop(url);
        // 当てた版 1 の検査値を変えると、次の起動の検証（validate-on-migrate）で食い違う
        execute(url, "UPDATE \"flyway_schema_history\" SET \"checksum\" = 12345 WHERE \"version\" = '1'");
        int before = errorLines(output).size();

        assertThatThrownBy(() -> start(
                        "--spring.datasource.url=" + url,
                        "--mastersmith.auth.signing-key=" + WebIntegrationTest.SIGNING_KEY,
                        "--mastersmith.auth.password-bcrypt-cost=4"))
                .hasRootCauseInstanceOf(InternalDbStartupException.class)
                .rootCause()
                .hasMessage("Internal DB startup failed: MIGRATION_VALIDATION_FAILED");
        List<String> errors = errorLines(output);
        assertThat(errors).hasSize(before + 1);
        assertThat(errors.getLast())
                .contains("\"failureKind\":\"MIGRATION_VALIDATION_FAILED\"")
                .contains("\"migrationVersion\":\"1\"")
                .contains("FlywayValidateException");
    }
}
