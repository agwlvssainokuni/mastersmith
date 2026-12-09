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
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

    private static List<String> errorLines(CapturedOutput output) {
        return Arrays.stream(output.getOut().split("\n"))
                .filter(line -> line.contains("\"level\":\"ERROR\""))
                .toList();
    }

    @Test
    void stopsWithSingleErrorForUnsupportedKind(CapturedOutput output) {
        assertThatThrownBy(() -> start("--spring.datasource.url=jdbc:mysql://secret-host.example.com:3306/x"));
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
        assertThatThrownBy(() -> start("--spring.datasource.url="));
        List<String> errors = errorLines(output);
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst()).contains("\"failureKind\":\"EMPTY_URL\"");
    }

    @Test
    void stopsWithConnectionFailureForUnreachablePostgresql(CapturedOutput output) {
        assertThatThrownBy(() -> start(
                "--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/secretdb?connectTimeout=1",
                "--spring.datasource.username=secretuser",
                "--spring.datasource.password=secretpass",
                "--spring.datasource.hikari.connection-timeout=1000"));
        List<String> errors = errorLines(output);
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst())
                .contains("\"failureKind\":\"CONNECTION_FAILED\"")
                .contains("\"sqlState\":\"08");
        assertThat(output.getAll()).doesNotContain("secretdb", "secretuser", "secretpass");
    }
}
