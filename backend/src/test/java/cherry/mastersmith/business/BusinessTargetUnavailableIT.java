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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.TestDsl;
import cherry.mastersmith.support.TestRoles;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** 対象DB に接続できないときの読み取り（BIZ-007・BIZ-015・BIZ-017）。 */
class BusinessTargetUnavailableIT {

    abstract static class Base extends ApiTestBase {

        @Autowired
        TestDsl dsl;

        @Autowired
        TestRoles roles;

        String token;

        @BeforeEach
        void setUp() {
            dsl.apply(TestDsl.sample());
            String email = TestUsers.uniqueEmail("biz");
            long userId = users.create(email, false);
            long roleId = roles.roleFor(userId);
            roles.set(roleId, "sales", null, null, "FULL", true, true);
            token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        }

        /** 同じ文脈を使うほかのテストに、適用した DSL を残さない。 */
        @AfterEach
        void tearDown() {
            dsl.clear();
        }

        HttpResponse<String> post(String path, Object body) {
            return call("POST", path, token, body);
        }

        /** 誤りの応答の HTTP 状態と code（"503 BUSINESS_TARGET_DB_UNAVAILABLE" の形）。 */
        String problem(HttpResponse<String> r) {
            return r.statusCode() + " " + json(r).get("code").asString();
        }
    }

    @Nested
    @WebIntegrationTest
    class NotConfigured extends Base {

        @Test
        void definitionWorksButListIsUnavailable() {
            HttpResponse<String> def = post("/api/tables/definition", Map.of("schema", "sales", "table", "dept_mst"));
            assertThat(def.statusCode()).isEqualTo(200);
            assertThat(json(def).get("writeConfigured").asBoolean()).isFalse();
            assertThat(json(def).get("operations").toString()).isEqualTo("[\"LIST\",\"DETAIL\"]");
            HttpResponse<String> list = post("/api/tables/rows/search", Map.of("schema", "sales", "table", "dept_mst"));
            assertThat(problem(list)).isEqualTo("503 BUSINESS_TARGET_DB_UNAVAILABLE");
            assertThat(problem(post(
                            "/api/tables/rows/get",
                            Map.of("schema", "sales", "table", "dept_mst", "key", Map.of("dept_code", "A")))))
                    .isEqualTo("503 BUSINESS_TARGET_DB_UNAVAILABLE");
        }

        @Test
        void writeNotConfigured() {
            var def = json(post("/api/tables/definition", Map.of("schema", "sales", "table", "dept_mst")))
                    .get("definitionId");
            Map<String, Object> id = Map.of(
                    "dslHash",
                    def.get("dslHash").asString(),
                    "workRoleId",
                    def.get("workRoleId").asLong());
            HttpResponse<String> r = post(
                    "/api/tables/rows",
                    Map.of(
                            "schema",
                            "sales",
                            "table",
                            "dept_mst",
                            "definitionId",
                            id,
                            "values",
                            Map.of("dept_code", "x".repeat(50))));
            assertThat(problem(r)).isEqualTo("409 BUSINESS_WRITE_NOT_CONFIGURED");
            String email = TestUsers.uniqueEmail("nocreate");
            long other = users.create(email, false);
            long role = roles.roleFor(other);
            roles.set(role, "sales", null, null, "FULL", false, false);
            String otherToken =
                    AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
            Map<String, Object> otherId = Map.of("dslHash", def.get("dslHash").asString(), "workRoleId", role);
            HttpResponse<String> denied = call(
                    "POST",
                    "/api/tables/rows",
                    otherToken,
                    Map.of("schema", "sales", "table", "dept_mst", "definitionId", otherId, "values", Map.of()));
            assertThat(problem(denied)).isEqualTo("403 ACCESS_DENIED");
        }

        @Test
        void bodyLimit() {
            String big = "{\"schema\":\"sales\",\"table\":\"dept_mst\",\"pad\":\"" + "x".repeat(65_536) + "\"}";
            assertThat(problem(post("/api/tables/rows/search", big))).isEqualTo("413 PAYLOAD_TOO_LARGE");
            assertThat(problem(call("POST", "/api/tables/rows/search", null, big)))
                    .isEqualTo("401 AUTHENTICATION_REQUIRED");
            String exact = "{\"schema\":\"sales\",\"table\":\"dept_mst\",\"pad\":\"";
            exact = exact + "x".repeat(65_536 - exact.length() - 2) + "\"}";
            assertThat(exact.length()).isEqualTo(65_536);
            assertThat(problem(post("/api/tables/rows/search", exact))).isEqualTo("503 BUSINESS_TARGET_DB_UNAVAILABLE");
        }
    }

    @Nested
    @WebIntegrationTest
    @TestPropertySource(
            properties = {
                "mastersmith.target-db.type=postgresql",
                "mastersmith.target-db.host=127.0.0.1",
                "mastersmith.target-db.port=1",
                "mastersmith.target-db.database=app",
                "mastersmith.target-db.schema=sales",
                "mastersmith.target-db.username=USER-SECRET-123",
                "mastersmith.target-db.password=PASS-SECRET-456",
                "mastersmith.target-db.connect-timeout=500ms",
            })
    class Unreachable extends Base {

        @Test
        void unavailableWithoutLeakingCredentials() {
            HttpResponse<String> list = post("/api/tables/rows/search", Map.of("schema", "sales", "table", "dept_mst"));
            assertThat(problem(list)).isEqualTo("503 BUSINESS_TARGET_DB_UNAVAILABLE");
            assertThat(list.body()).doesNotContain("SECRET").doesNotContain("127.0.0.1");
        }
    }
}
