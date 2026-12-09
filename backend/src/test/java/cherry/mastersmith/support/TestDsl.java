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
package cherry.mastersmith.support;

import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dslmanage.DslStartupLoader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** テストで DSL を適用中にする（履歴に1行足して読み直す）。 */
@Component
public class TestDsl {

    private final JdbcClient jdbc;
    private final DslStartupLoader loader;

    public TestDsl(JdbcClient jdbc, DslStartupLoader loader) {
        this.jdbc = jdbc;
        this.loader = loader;
    }

    public static String sample() {
        try (InputStream in = TestDsl.class.getResourceAsStream("/cherry/mastersmith/dsl/valid-sample.yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public void apply(String yaml) {
        byte[] bytes = yaml.getBytes(StandardCharsets.UTF_8);
        jdbc.sql("INSERT INTO dsl_applied_revisions (revision_id, yaml_bytes, dsl_hash, source, applied_by_user_id,"
                        + " applied_at) VALUES (CAST(? AS UUID), ?, ?, 'UPLOAD', 1, ?)")
                .params(
                        UUID.randomUUID().toString(),
                        bytes,
                        DslLoader.hash(bytes),
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).plusYears(1))
                .update();
        loader.reload();
    }

    public void clear() {
        jdbc.sql("DELETE FROM dsl_applied_revisions").update();
        loader.reload();
    }
}
