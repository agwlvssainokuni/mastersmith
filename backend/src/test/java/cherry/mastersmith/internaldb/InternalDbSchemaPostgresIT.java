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

import cherry.mastersmith.support.WebIntegrationTest;
import cherry.mastersmith.targetdb.TargetDbContainers;
import org.junit.jupiter.api.Tag;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 内部DB（PostgreSQL）のスキーマの確かめ（IDB-002・IDB-004・IDB-025・IDB-027）。 */
@Tag("internal-db-postgres")
@WebIntegrationTest
class InternalDbSchemaPostgresIT extends InternalDbSchemaChecks {

    @DynamicPropertySource
    static void internalDb(DynamicPropertyRegistry registry) {
        var pg = TargetDbContainers.postgres();
        TargetDbContainers.execute(
                pg, "DROP DATABASE IF EXISTS internal_schema_it WITH (FORCE)", "CREATE DATABASE internal_schema_it");
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:postgresql://" + pg.getHost() + ":" + pg.getFirstMappedPort() + "/internal_schema_it");
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
    }
}
