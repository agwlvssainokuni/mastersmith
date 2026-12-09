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

package cherry.mastersmith.business;

import cherry.mastersmith.support.WebIntegrationTest;
import cherry.mastersmith.targetdb.TargetDbContainers;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@WebIntegrationTest
class BusinessReadMariadbIT extends BusinessReadMysqlFamilyTestBase {

    @DynamicPropertySource
    static void target(DynamicPropertyRegistry registry) {
        register(registry, "mariadb", TargetDbContainers.mariadb());
    }

    @BeforeAll
    static void tables() {
        createTables(TargetDbContainers.mariadb());
    }
}
