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

import cherry.mastersmith.MasterSmithApplication;
import cherry.mastersmith.support.WebIntegrationTest;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

/** 空の H2 の内部DB では 14 の版が当たり、2回目の起動では当たらない（AC-IDB-038-3・AC-IDB-003-1 の相当）。 */
@ExtendWith(OutputCaptureExtension.class)
class InternalDbMigrationRestartIT {

    private static ConfigurableApplicationContext start(Path dir) {
        return new SpringApplicationBuilder(MasterSmithApplication.class)
                .run(
                        "--server.port=0",
                        "--spring.datasource.hikari.register-mbeans=false",
                        "--spring.datasource.url=jdbc:h2:file:"
                                + dir.resolve("mastersmith").toAbsolutePath() + ";DEFRAG_ALWAYS=TRUE",
                        "--mastersmith.auth.signing-key=" + WebIntegrationTest.SIGNING_KEY,
                        "--mastersmith.auth.password-bcrypt-cost=4");
    }

    private static List<String> migrationLines(CapturedOutput output) {
        return Arrays.stream(output.getOut().split("\n"))
                .filter(line -> line.contains("\"message\":\"Internal DB migration finished\""))
                .toList();
    }

    @Test
    void appliesFourteenMigrationsThenNoneOnRestart(@TempDir Path dir, CapturedOutput output) {
        try (ConfigurableApplicationContext first = start(dir)) {
            assertThat(first.isActive()).isTrue();
        }
        List<String> afterFirst = migrationLines(output);
        assertThat(afterFirst).hasSize(1);
        assertThat(afterFirst.getFirst()).contains("\"migrationCount\":14").contains("\"migrationMillis\":");

        try (ConfigurableApplicationContext second = start(dir)) {
            assertThat(second.isActive()).isTrue();
        }
        List<String> afterSecond = migrationLines(output);
        assertThat(afterSecond).hasSize(2);
        assertThat(afterSecond.get(1)).contains("\"migrationCount\":0");
    }
}
