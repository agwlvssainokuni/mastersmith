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
import cherry.mastersmith.targetdb.TargetDbContainers;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class BusinessReadPostgresIT extends ApiTestBase {

    @DynamicPropertySource
    static void target(DynamicPropertyRegistry registry) {
        var pg = TargetDbContainers.postgres();
        registry.add("mastersmith.target-db.type", () -> "postgresql");
        registry.add("mastersmith.target-db.host", pg::getHost);
        registry.add("mastersmith.target-db.port", () -> pg.getFirstMappedPort().toString());
        registry.add("mastersmith.target-db.database", () -> "app");
        registry.add("mastersmith.target-db.schema", () -> "biz");
        registry.add("mastersmith.target-db.username", pg::getUsername);
        registry.add("mastersmith.target-db.password", pg::getPassword);
        registry.add("mastersmith.target-db.write.username", pg::getUsername);
        registry.add("mastersmith.target-db.write.password", pg::getPassword);
    }

    @BeforeAll
    static void createTables() {
        List<String> sql = new ArrayList<>(List.of(
                "DROP SCHEMA IF EXISTS biz CASCADE",
                "CREATE SCHEMA biz",
                "CREATE TABLE biz.items (id int4 PRIMARY KEY, name varchar(200), secret varchar(20), price numeric(10,2),"
                        + " at timestamptz(6), flag boolean, status varchar(10), note text, pw varchar(20), tt timetz,"
                        + " meta json, uid uuid)",
                "CREATE TABLE biz.nopk (a int4)",
                "CREATE TABLE biz.dup (k int4 NOT NULL)",
                "CREATE VIEW biz.v_items AS SELECT id FROM biz.items",
                "INSERT INTO biz.dup VALUES (1), (1)",
                "INSERT INTO biz.items (id, name, secret, price, at, flag, status, note, pw, tt, meta, uid) VALUES"
                        + " (1, 'VALUE-1', 'SECRET-VALUE', 1.5, '2026-01-01 09:00:00+09', true, 'NEW', '"
                        + "x".repeat(10_001) + "', 'PW-VALUE', '10:00:00+05:45', '{\"a\":1}',"
                        + " 'a3bb189e-8bf9-3888-9912-ace4e6543002')",
                "INSERT INTO biz.items (id, name) VALUES (2, '50%off'), (3, 'a_b'), (4, 'axb'), (5, 'hey!'), (6, NULL),"
                        + " (7, '" + "y".repeat(101) + "')"));
        StringBuilder more = new StringBuilder("INSERT INTO biz.items (id, name, price) VALUES ");
        for (int i = 10; i < 28; i++) {
            more.append(i == 10 ? "" : ", ")
                    .append("(")
                    .append(i)
                    .append(", 'n")
                    .append(i)
                    .append("', ")
                    .append(i)
                    .append(")");
        }
        sql.add(more.toString());
        TargetDbContainers.execute(TargetDbContainers.postgres(), sql.toArray(String[]::new));
    }

    @Autowired
    TestDsl dsl;

    @Autowired
    TestRoles roles;

    String token;
    long roleId;

    static String yaml() throws Exception {
        try (InputStream in = BusinessReadPostgresIT.class.getResourceAsStream("biz-postgresql.yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        dsl.apply(yaml());
        String email = TestUsers.uniqueEmail("biz");
        long userId = users.create(email, false);
        roleId = roles.roleFor(userId);
        roles.set(roleId, "biz", null, null, "FULL", true, true);
        roles.set(roleId, "biz", "items", "secret", "NONE", null, null);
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

    private HttpResponse<String> post(String path, Object body) {
        return call("POST", path, token, body);
    }

    private JsonNode ok(String path, Object body) {
        HttpResponse<String> r = post(path, body);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json(r);
    }

    /** 誤りの応答の HTTP 状態と code（"404 BUSINESS_ROW_NOT_FOUND" の形。両方を一度に確かめる）。 */
    private String problem(HttpResponse<String> r) {
        return r.statusCode() + " " + json(r).get("code").asString();
    }

    /** 400 VALIDATION_FAILED であることを確かめてから fieldErrors を返す。 */
    private String validationErrors(HttpResponse<String> r) {
        assertThat(problem(r)).as(r.body()).isEqualTo("400 VALIDATION_FAILED");
        return fieldErrors(r);
    }

    @Test
    void definition() {
        JsonNode def = ok("/api/tables/definition", req("items"));
        assertThat(def.toString()).doesNotContain("secret").doesNotContain("SECRET");
        assertThat(def.get("definitionChanged").asBoolean()).isFalse();
        assertThat(def.get("definitionId").get("workRoleId").asLong()).isEqualTo(roleId);
        assertThat(def.get("operations").toString())
                .isEqualTo("[\"LIST\",\"DETAIL\",\"CREATE\",\"UPDATE\",\"DELETE\"]");
        assertThat(def.get("restrictionReason").isNull()).isTrue();
        assertThat(def.get("writeConfigured").asBoolean()).isTrue();
        assertThat(def.get("primaryKeyColumns").toString()).isEqualTo("[\"id\"]");
        assertThat(def.get("rowLabelColumns").toString()).isEqualTo("[\"id\"]");
        List<String> list = new ArrayList<>();
        def.get("listColumns").forEach(c -> list.add(c.get("column").asString()));
        assertThat(list).containsExactly("id", "name", "price", "at", "flag", "status", "pw", "tt", "meta");
        JsonNode name = def.get("listColumns").get(1);
        assertThat(name.get("maxLength").asLong()).isEqualTo(200);
        assertThat(name.get("minLength").asLong()).isEqualTo(2);
        assertThat(name.get("hasPattern").asBoolean()).isTrue();
        assertThat(name.get("width").asLong()).isEqualTo(120);
        assertThat(name.get("reference").isNull()).isTrue();
        JsonNode price = def.get("listColumns").get(2);
        assertThat(price.get("valueType").asString()).isEqualTo("DECIMAL");
        assertThat(price.get("precision").asLong()).isEqualTo(10);
        assertThat(price.get("max").asString()).isEqualTo("99999.5");
        assertThat(price.get("min").asString()).isEqualTo("0");
        JsonNode meta = def.get("listColumns").get(8);
        assertThat(meta.get("valueType").asString()).isEqualTo("OTHER");
        assertThat(meta.get("editableOnCreate").asBoolean()).isFalse();
        assertThat(def.get("listColumns").get(6).get("masked").asBoolean()).isTrue();
        List<String> search = new ArrayList<>();
        def.get("searchFields")
                .forEach(f -> search.add(
                        f.get("column").asString() + ":" + f.get("operator").asString()));
        assertThat(search)
                .containsExactly(
                        "id:EQUALS",
                        "name:CONTAINS",
                        "price:RANGE",
                        "at:RANGE",
                        "flag:CHOICE",
                        "status:CHOICE",
                        "tt:EQUALS",
                        "uid:EQUALS");
        assertThat(def.get("searchFields").get(1).get("defaultValue").asString())
                .isEqualTo("初め");
        assertThat(def.get("searchFields").get(2).get("collapsed").asBoolean()).isTrue();
        assertThat(def.get("searchFields").get(5).get("options").size()).isEqualTo(2);
        assertThat(def.get("searchFields")
                        .get(4)
                        .get("options")
                        .get(0)
                        .get("value")
                        .asString())
                .isEqualTo("true");
        assertThat(def.get("sortableColumns").toString())
                .isEqualTo("[\"id\",\"name\",\"price\",\"at\",\"flag\",\"tt\"]");
        assertThat(def.get("defaultSort").toString()).isEqualTo("[{\"column\":\"at\",\"direction\":\"DESC\"}]");

        HttpResponse<String> bad = post("/api/tables/definition", req("items", "purpose", "view"));
        assertThat(problem(bad)).isEqualTo("400 VALIDATION_FAILED");
        assertThat(json(bad).has("fieldErrors")).isFalse();
        assertThat(json(bad).get("definitionChanged").asBoolean()).isFalse();
        Map<String, Object> other = new LinkedHashMap<>();
        other.put("dslHash", def.get("definitionId").get("dslHash").asString());
        other.put("workRoleId", roleId + 1);
        assertThat(ok("/api/tables/definition", req("items", "definitionId", other))
                        .get("definitionChanged")
                        .asBoolean())
                .isTrue();
        other.put("workRoleId", roleId);
        assertThat(ok("/api/tables/definition", req("items", "definitionId", other))
                        .get("definitionChanged")
                        .asBoolean())
                .isFalse();

        JsonNode view = ok("/api/tables/definition", req("v_items"));
        assertThat(view.get("restrictionReason").asString()).isEqualTo("VIEW");
        assertThat(view.get("operations").toString()).isEqualTo("[\"LIST\"]");
        JsonNode nopk = ok("/api/tables/definition", req("nopk"));
        assertThat(nopk.get("restrictionReason").asString()).isEqualTo("NO_PRIMARY_KEY");
        assertThat(nopk.get("operations").toString()).isEqualTo("[\"LIST\",\"CREATE\"]");
        assertThat(nopk.get("rowLabelColumns").toString()).isEqualTo("[]");
    }

    @Test
    void tableChecks() {
        assertThat(problem(post("/api/tables/definition", req("no_such")))).isEqualTo("404 BUSINESS_TABLE_NOT_FOUND");
        assertThat(problem(post("/api/tables/rows/search", Map.of("table", "items"))))
                .isEqualTo("404 BUSINESS_TABLE_NOT_FOUND");
        roles.set(roleId, "biz", "dup", null, "NONE", null, null);
        assertThat(problem(post("/api/tables/rows/search", req("dup")))).isEqualTo("403 ACCESS_DENIED");
        assertThat(problem(call("POST", "/api/tables/rows/search", null, req("items"))))
                .isEqualTo("401 AUTHENTICATION_REQUIRED");
        HttpResponse<String> ghost = post("/api/tables/rows/search", req("ghost"));
        assertThat(problem(ghost)).isEqualTo("409 BUSINESS_TARGET_DB_MISMATCH");
        assertThat(problem(post("/api/tables/rows/get", req("v_items", "key", "bad"))))
                .isEqualTo("409 BUSINESS_ROW_OPERATION_NOT_ALLOWED");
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

    private List<String> ids(JsonNode res) {
        List<String> ids = new ArrayList<>();
        res.get("items").forEach(i -> ids.add(i.get("key").get("id").asString()));
        return ids;
    }

    @Test
    void searchPagesAndValues() {
        JsonNode p2 =
                ok("/api/tables/rows/search", req("items", "page", 2, "size", 20, "sort", Map.of("column", "id")));
        assertThat(p2.get("total").asLong()).isEqualTo(25);
        assertThat(p2.get("items").size()).isEqualTo(5);
        assertThat(ids(p2)).containsExactly("23", "24", "25", "26", "27");
        JsonNode p3 = ok("/api/tables/rows/search", req("items", "page", 3, "size", 20));
        assertThat(p3.get("items").size()).isZero();
        assertThat(p3.get("total").asLong()).isEqualTo(25);
        assertThat(ok("/api/tables/rows/search", req("items", "page", 2.0, "size", 50.0))
                        .get("size")
                        .asInt())
                .isEqualTo(50);
        // 数字だけの文字も数として受ける（元のアプリに合わせる）
        assertThat(ok("/api/tables/rows/search", req("items", "page", "2", "size", "50"))
                        .get("page")
                        .asInt())
                .isEqualTo(2);

        JsonNode first = ok(
                "/api/tables/rows/search", req("items", "conditions", List.of(Map.of("column", "id", "value", "1"))));
        JsonNode row = first.get("items").get(0);
        assertThat(row.get("key").toString()).isEqualTo("{\"id\":\"1\"}");
        JsonNode v = row.get("values");
        assertThat(v.get("price").asString()).isEqualTo("1.50");
        assertThat(v.get("at").asString()).isEqualTo("2026-01-01T00:00:00.000000+00:00");
        assertThat(v.get("flag").asString()).isEqualTo("true");
        assertThat(v.get("tt").asString()).isEqualTo("10:00:00+05:45");
        assertThat(v.get("meta").asString()).isEqualTo("{\"a\":1}");
        assertThat(v.has("pw")).isFalse();
        assertThat(v.has("note")).isFalse();
        assertThat(first.toString()).doesNotContain("SECRET").doesNotContain("PW-VALUE");

        JsonNode longRow = ok(
                        "/api/tables/rows/search",
                        req("items", "conditions", List.of(Map.of("column", "id", "value", "7"))))
                .get("items")
                .get(0);
        assertThat(longRow.get("values").get("name").asString()).hasSize(100);
        assertThat(longRow.get("truncatedColumns").toString()).isEqualTo("[\"name\"]");
    }

    @Test
    void searchConditions() {
        assertThat(names(ok(
                        "/api/tables/rows/search",
                        req("items", "conditions", List.of(Map.of("column", "name", "value", "50%"))))))
                .containsExactly("50%off");
        assertThat(names(ok(
                        "/api/tables/rows/search",
                        req("items", "conditions", List.of(Map.of("column", "name", "value", "a_b"))))))
                .containsExactly("a_b");
        assertThat(names(ok(
                        "/api/tables/rows/search",
                        req("items", "conditions", List.of(Map.of("column", "name", "value", "!"))))))
                .containsExactly("hey!");
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of("column", "price", "from", "10", "to", "20"))))
                        .get("total")
                        .asLong())
                .isEqualTo(11);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req("items", "conditions", List.of(Map.of("column", "price", "from", "20"))))
                        .get("total")
                        .asLong())
                .isEqualTo(8);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of("column", "status", "values", List.of("", "NEW")))))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of(
                                                "column",
                                                "at",
                                                "from",
                                                "2026-01-01T09:00:00+09:00",
                                                "to",
                                                "2026-01-01T00:00:00Z"))))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req("items", "conditions", List.of(Map.of("column", "tt", "value", "04:15:00Z"))))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of(
                                                "column", "uid", "value", "a3bb189e-8bf9-3888-9912-ace4e6543002"))))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of("column", "flag", "values", List.of("true")))))
                        .get("total")
                        .asLong())
                .isEqualTo(1);
        assertThat(ok(
                                "/api/tables/rows/search",
                                req("items", "conditions", List.of(Map.of("column", "name", "value", ""))))
                        .get("total")
                        .asLong())
                .isEqualTo(25);
        // 名前と値は SQL として解釈されない
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of("column", "name", "value", "'; DROP TABLE biz.items; --"))))
                        .get("total")
                        .asLong())
                .isZero();
        assertThat(problem(post("/api/tables/rows/search", Map.of("schema", "biz", "table", "items\"; --"))))
                .isEqualTo("404 BUSINESS_TABLE_NOT_FOUND");
    }

    @Test
    void searchErrors() {
        HttpResponse<String> r = post(
                "/api/tables/rows/search",
                req(
                        "items",
                        "conditions",
                        List.of(
                                Map.of("column", "price", "from", "20", "to", "10"),
                                Map.of("column", "status", "values", List.of("X")),
                                Map.of("column", "no_such", "value", "1"),
                                Map.of("column", "secret", "value", "1"),
                                Map.of("column", "id", "value", "1a"),
                                Map.of("column", "name", "value", "z".repeat(1_001)),
                                Map.of("column", "price", "from", "1"))));
        assertThat(validationErrors(r))
                .isEqualTo(
                        "[{\"field\":\"price\",\"reason\":\"RANGE_REVERSED\"},"
                                + "{\"field\":\"status\",\"reason\":\"NOT_A_CHOICE\"},{\"field\":\"\",\"reason\":\"NOT_ALLOWED\"},"
                                + "{\"field\":\"\",\"reason\":\"NOT_ALLOWED\"},{\"field\":\"id\",\"reason\":\"INVALID_VALUE\"},"
                                + "{\"field\":\"name\",\"reason\":\"INVALID_VALUE\"},{\"field\":\"price\",\"reason\":\"NOT_ALLOWED\"}]");
        assertThat(json(r).get("definitionChanged").asBoolean()).isFalse();
        assertThat(ok(
                                "/api/tables/rows/search",
                                req(
                                        "items",
                                        "conditions",
                                        List.of(Map.of("column", "name", "value", "z".repeat(1_000)))))
                        .get("total")
                        .asLong())
                .isZero();
        for (Object[] ps : new Object[][] {{1_000_001, 20}, {0, 20}, {1.5, 20}, {1, 10}, {1, 30}, {1, 101}}) {
            HttpResponse<String> bad = post("/api/tables/rows/search", req("items", "page", ps[0], "size", ps[1]));
            assertThat(problem(bad)).as(ps[0] + "/" + ps[1]).isEqualTo("400 VALIDATION_FAILED");
            assertThat(json(bad).has("fieldErrors")).isFalse();
        }
        assertThat(post("/api/tables/rows/search", req("items", "page", 1_000_000, "size", 100))
                        .statusCode())
                .isEqualTo(200);
        assertThat(validationErrors(post(
                        "/api/tables/rows/search",
                        req("items", "sort", Map.of("column", "name", "direction", "desc")))))
                .isEqualTo("[{\"field\":\"name\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(validationErrors(post("/api/tables/rows/search", req("items", "sort", Map.of("column", "pw")))))
                .isEqualTo("[{\"field\":\"pw\",\"reason\":\"NOT_ALLOWED\"}]");
        assertThat(validationErrors(post("/api/tables/rows/search", req("items", "sort", Map.of("column", "secret")))))
                .isEqualTo("[{\"field\":\"\",\"reason\":\"NOT_ALLOWED\"}]");
    }

    @Test
    void sorting() {
        JsonNode desc = ok(
                "/api/tables/rows/search",
                req("items", "size", 100, "sort", Map.of("column", "name", "direction", "DESC")));
        List<String> names = names(desc);
        assertThat(names.get(0)).isEqualTo("NULL");
        assertThat(names.get(1)).startsWith("yyy");
        JsonNode byDefault = ok("/api/tables/rows/search", req("items", "size", 100));
        // 既定の並びは at の降順（NULL が先）、同じ値は主キーの昇順
        assertThat(ids(byDefault).subList(0, 3)).containsExactly("2", "3", "4");
        assertThat(ids(byDefault).get(ids(byDefault).size() - 1)).isEqualTo("1");
        JsonNode nopk = ok("/api/tables/rows/search", req("nopk"));
        assertThat(nopk.get("total").asLong()).isZero();
    }

    @Test
    void detail() {
        JsonNode one = ok("/api/tables/rows/get", req("items", "key", Map.of("id", "1")));
        assertThat(one.get("key").toString()).isEqualTo("{\"id\":\"1\"}");
        assertThat(one.get("values").get("note").asString()).hasSize(10_000);
        assertThat(one.get("truncatedColumns").toString()).isEqualTo("[\"note\"]");
        assertThat(one.get("values").get("uid").asString()).isEqualTo("a3bb189e-8bf9-3888-9912-ace4e6543002");
        assertThat(one.toString()).doesNotContain("SECRET").doesNotContain("PW-VALUE");
        assertThat(validationErrors(post("/api/tables/rows/get", req("items", "key", Map.of()))))
                .isEqualTo("[{\"field\":\"id\",\"reason\":\"KEY_MISMATCH\"}]");
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("id", "1");
        extra.put("name", "x");
        extra.put("secret", "y");
        assertThat(validationErrors(post("/api/tables/rows/get", req("items", "key", extra))))
                .isEqualTo("[{\"field\":\"name\",\"reason\":\"KEY_MISMATCH\"},{\"field\":\"\",\"reason\":"
                        + "\"KEY_MISMATCH\"}]");
        assertThat(validationErrors(post("/api/tables/rows/get", req("items", "key", Map.of("id", "x")))))
                .isEqualTo("[{\"field\":\"id\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(problem(post("/api/tables/rows/get", req("items", "key", Map.of("id", "999")))))
                .isEqualTo("404 BUSINESS_ROW_NOT_FOUND");
        assertThat(problem(post("/api/tables/rows/get", req("dup", "key", Map.of("k", "1")))))
                .isEqualTo("409 BUSINESS_ROW_NOT_UNIQUE");
        assertThat(validationErrors(post("/api/tables/rows/get", req("items", "key", Map.of("id", "3000000000")))))
                .isEqualTo("[{\"field\":\"id\",\"reason\":\"INVALID_VALUE\"}]");
    }

    @Test
    void unreadableStoredValueIsMismatch() throws Exception {
        // DSL は int4 だが、カラムは numeric で 1.5 を持つ → 切り捨てず、要求全体を 409（BIZ-065・BIZ-017）
        String intPrice = yaml().replace(
                        "dbType: { name: numeric, precision: 10, scale: 2, nullable: true }",
                        "dbType: { name: int4, nullable: true }");
        assertThat(intPrice).isNotEqualTo(yaml());
        dsl.apply(intPrice);
        HttpResponse<String> r = post(
                "/api/tables/rows/search", req("items", "conditions", List.of(Map.of("column", "id", "value", "1"))));
        assertThat(problem(r)).as(r.body()).isEqualTo("409 BUSINESS_TARGET_DB_MISMATCH");
        HttpResponse<String> detail = post("/api/tables/rows/get", req("items", "key", Map.of("id", "1")));
        assertThat(problem(detail)).as(detail.body()).isEqualTo("409 BUSINESS_TARGET_DB_MISMATCH");
        // 整数の値（10.00）は整数として読める
        JsonNode ten = ok(
                        "/api/tables/rows/search",
                        req("items", "conditions", List.of(Map.of("column", "id", "value", "10"))))
                .get("items")
                .get(0);
        assertThat(ten.get("values").get("price").asString()).isEqualTo("10");
    }

    @Test
    void definitionWithoutDsl() {
        dsl.clear();
        try {
            assertThat(problem(post("/api/tables/rows/search", req("no_such"))))
                    .isEqualTo("404 BUSINESS_DSL_NOT_APPLIED");
        } finally {
            try {
                dsl.apply(yaml());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
