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
import cherry.mastersmith.targetdb.TargetDbContainers;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.JdbcDatabaseContainer;
import tools.jackson.databind.JsonNode;

/** MySQL・MariaDB の業務データの読み取りの共通のテスト。 */
abstract class BusinessReadMysqlFamilyTestBase extends ApiTestBase {

    static void register(DynamicPropertyRegistry registry, String type, JdbcDatabaseContainer<?> c) {
        registry.add("mastersmith.target-db.type", () -> type);
        registry.add("mastersmith.target-db.host", c::getHost);
        registry.add("mastersmith.target-db.port", () -> c.getFirstMappedPort().toString());
        registry.add("mastersmith.target-db.database", () -> "app");
        registry.add("mastersmith.target-db.schema", () -> "biz");
        registry.add("mastersmith.target-db.username", () -> "root");
        registry.add("mastersmith.target-db.password", c::getPassword);
        registry.add("mastersmith.target-db.write.username", () -> "root");
        registry.add("mastersmith.target-db.write.password", c::getPassword);
    }

    static void createTables(JdbcDatabaseContainer<?> c) {
        TargetDbContainers.execute(
                c,
                "DROP DATABASE IF EXISTS biz",
                "CREATE DATABASE biz",
                "CREATE TABLE biz.items (id bigint unsigned PRIMARY KEY, name varchar(200), dt datetime(3),"
                        + " dt0 datetime, ts timestamp NULL, flag tinyint(1), d date, t time, price decimal(10,2))",
                "CREATE TABLE biz.bad (id int PRIMARY KEY, flag tinyint(1))",
                "CREATE TABLE biz.auto (id int AUTO_INCREMENT PRIMARY KEY, ts timestamp(3) NULL, flag tinyint(1))",
                "CREATE TABLE biz.auto2 (a int AUTO_INCREMENT, b int NOT NULL DEFAULT 0, PRIMARY KEY (a, b))",
                "SET time_zone = '+00:00'",
                "INSERT INTO biz.items VALUES (18446744073709551615, 'max', '2026-03-08 02:30:00.120',"
                        + " '2026-03-08 02:30:00', '2026-01-01 00:00:00', 1, '2026-02-28', '838:59:59', 1.5)",
                "INSERT INTO biz.items (id, name, flag) VALUES (1, '50%off', 0), (2, 'a_b', NULL), (3, 'axb', 1),"
                        + " (4, 'hey!', 0), (5, NULL, 0), (6, 'back\\\\slash', 0)",
                "INSERT INTO biz.bad VALUES (1, 0), (2, 2)");
    }

    @Autowired
    TestDsl dsl;

    @Autowired
    TestRoles roles;

    String token;

    @BeforeEach
    void setUp() throws Exception {
        try (InputStream in = BusinessReadMysqlFamilyTestBase.class.getResourceAsStream("biz-mysql.yaml")) {
            dsl.apply(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        String email = TestUsers.uniqueEmail("biz");
        long userId = users.create(email, false);
        long roleId = roles.roleFor(userId);
        roles.set(roleId, "biz", null, null, "FULL", true, true);
        token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
    }

    private Map<String, Object> req(String table, Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("schema", "biz");
        map.put("table", table);
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private JsonNode ok(String path, Object body) {
        HttpResponse<String> r = call("POST", path, token, body);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json(r);
    }

    private List<String> names(JsonNode res) {
        List<String> names = new ArrayList<>();
        res.get("items")
                .forEach(i -> names.add(
                        i.get("values").get("name").isNull()
                                ? "NULL"
                                : i.get("values").get("name").asString()));
        return names;
    }

    private JsonNode search(String column, String value) {
        return ok(
                "/api/tables/rows/search",
                req("items", "conditions", List.of(Map.of("column", column, "value", value))));
    }

    @Test
    void writesWithGeneratedKeys() {
        JsonNode def = ok("/api/tables/definition", req("auto"));
        Map<String, Object> definitionId = new LinkedHashMap<>();
        definitionId.put("dslHash", def.get("definitionId").get("dslHash").asString());
        definitionId.put("workRoleId", def.get("definitionId").get("workRoleId").asLong());
        HttpResponse<String> created = call(
                "POST",
                "/api/tables/rows",
                token,
                req(
                        "auto",
                        "definitionId",
                        definitionId,
                        "values",
                        Map.of("ts", "2026-03-31T15:00:00Z", "flag", "true")));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        String id = json(created).get("key").get("id").asString();
        JsonNode row =
                ok("/api/tables/rows/get", req("auto", "key", Map.of("id", id))).get("values");
        assertThat(row.get("ts").asString()).isEqualTo("2026-03-31T15:00:00.000+00:00");
        assertThat(row.get("flag").asString()).isEqualTo("true");
        HttpResponse<String> both =
                call("POST", "/api/tables/rows", token, req("auto2", "definitionId", definitionId, "values", Map.of()));
        assertThat(both.statusCode()).as(both.body()).isEqualTo(201);
        assertThat(json(both).has("key")).isFalse();
        HttpResponse<String> updated = call(
                "PATCH",
                "/api/tables/rows",
                token,
                req("auto", "definitionId", definitionId, "key", Map.of("id", id), "values", Map.of("flag", "true")));
        assertThat(updated.statusCode()).as("値が変わらない行も一致した1行と数える").isEqualTo(200);
    }

    @Test
    void valuesAreRepresentedAsText() {
        JsonNode row = ok("/api/tables/rows/get", req("items", "key", Map.of("id", "18446744073709551615")));
        JsonNode v = row.get("values");
        assertThat(row.get("key").get("id").asString()).isEqualTo("18446744073709551615");
        assertThat(v.get("dt").asString()).isEqualTo("2026-03-08T02:30:00.120");
        assertThat(v.get("dt0").asString()).isEqualTo("2026-03-08T02:30:00");
        assertThat(v.get("ts").asString()).isEqualTo("2026-01-01T00:00:00+00:00");
        assertThat(v.get("flag").asString()).isEqualTo("true");
        assertThat(v.get("d").asString()).isEqualTo("2026-02-28");
        assertThat(v.get("t").asString()).isEqualTo("838:59:59");
        assertThat(v.get("price").asString()).isEqualTo("1.50");
        assertThat(search("ts", "2026-01-01T09:00:00+09:00").get("total").asLong())
                .isEqualTo(1);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of("column", "flag", "values", List.of("false")))))
                        .get("total")
                        .asLong())
                .isEqualTo(4);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of(
                                                "column",
                                                "dt",
                                                "from",
                                                "2026-03-08T02:30:00.12",
                                                "to",
                                                "2026-03-08T02:30:00.120"))))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
    }

    @Test
    void unreadableBooleanIsMismatch() {
        HttpResponse<String> r = call("POST", "/api/tables/rows/search", token, req("bad"));
        assertThat(r.statusCode()).isEqualTo(409);
        assertThat(json(r).get("code").asString()).isEqualTo("BUSINESS_TARGET_DB_MISMATCH");
        JsonNode okRow = ok("/api/tables/rows/get", req("bad", "key", Map.of("id", "1")));
        assertThat(okRow.get("values").get("flag").asString()).isEqualTo("false");
    }

    @Test
    void likeEscapesAndNullOrdering() {
        assertThat(names(search("name", "50%"))).containsExactly("50%off");
        assertThat(names(search("name", "a_b"))).containsExactly("a_b");
        assertThat(names(search("name", "!"))).containsExactly("hey!");
        assertThat(names(search("name", "\\"))).containsExactly("back\\slash");
        List<String> desc = names(
                ok("/api/tables/rows/search", req("items", "sort", Map.of("column", "name", "direction", "DESC"))));
        assertThat(desc.get(0)).isEqualTo("NULL");
        List<String> asc = names(ok("/api/tables/rows/search", req("items", "sort", Map.of("column", "name"))));
        assertThat(asc.get(asc.size() - 1)).isEqualTo("NULL");
        JsonNode range = ok(
                "/api/tables/rows/search",
                req("items", "conditions", List.of(Map.of("column", "id", "from", "18446744073709551615"))));
        assertThat(range.get("total").asLong()).isEqualTo(1);
    }
}
