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
class BusinessReferencePostgresIT extends ApiTestBase {

    @DynamicPropertySource
    static void target(DynamicPropertyRegistry registry) {
        var pg = TargetDbContainers.postgres();
        registry.add("mastersmith.target-db.type", () -> "postgresql");
        registry.add("mastersmith.target-db.host", pg::getHost);
        registry.add("mastersmith.target-db.port", () -> pg.getFirstMappedPort().toString());
        registry.add("mastersmith.target-db.database", () -> "app");
        registry.add("mastersmith.target-db.schema", () -> "rf");
        registry.add("mastersmith.target-db.username", pg::getUsername);
        registry.add("mastersmith.target-db.password", pg::getPassword);
        registry.add("mastersmith.target-db.write.username", pg::getUsername);
        registry.add("mastersmith.target-db.write.password", pg::getPassword);
    }

    @BeforeAll
    static void createTables() {
        TargetDbContainers.execute(
                TargetDbContainers.postgres(),
                "DROP SCHEMA IF EXISTS rf CASCADE",
                "CREATE SCHEMA rf",
                "CREATE TABLE rf.customer (id int4 PRIMARY KEY, name varchar(40), secret varchar(10))",
                "INSERT INTO rf.customer SELECT g, 'cust' || lpad(g::text, 2, '0'), 's' FROM generate_series(1, 45) g",
                "UPDATE rf.customer SET name = '100%' WHERE id = 7",
                "CREATE TABLE rf.category (code varchar(10) PRIMARY KEY, label varchar(40))",
                "INSERT INTO rf.category VALUES ('B', 'ビー'), ('A', 'エー'), ('C', NULL), ('OLD', '古い')",
                "CREATE TABLE rf.tag (id int4 PRIMARY KEY, val varchar(10), label varchar(40))",
                "INSERT INTO rf.tag VALUES (1, 'x', 'エックス'), (2, 'x', 'エックス2'), (3, 'y', 'ワイ'), (4, NULL, 'なし')",
                "CREATE TABLE rf.big (id int4 PRIMARY KEY, name varchar(40))",
                "INSERT INTO rf.big SELECT g, 'b' || g FROM generate_series(1, 201) g",
                "CREATE TABLE rf.mid (id int4 PRIMARY KEY, name varchar(40))",
                "INSERT INTO rf.mid SELECT g, 'm' || g FROM generate_series(1, 200) g",
                "CREATE TABLE rf.orders (id serial PRIMARY KEY, customer_id int4, category varchar(10) NOT NULL,"
                        + " tag varchar(10), mid_id int4, big_id int4)",
                "CREATE TABLE rf.orders2 (id serial PRIMARY KEY, big_id int4 NOT NULL)");
    }

    @Autowired
    TestDsl dsl;

    @Autowired
    TestRoles roles;

    String token;
    long roleId;
    Map<String, Object> definitionId;

    @BeforeEach
    void setUp() throws Exception {
        TargetDbContainers.execute(
                TargetDbContainers.postgres(), "INSERT INTO rf.category VALUES ('OLD', '古い') ON CONFLICT DO NOTHING");
        try (InputStream in = getClass().getResourceAsStream("biz-ref-postgresql.yaml")) {
            dsl.apply(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        String email = TestUsers.uniqueEmail("rf");
        long userId = users.create(email, false);
        roleId = roles.roleFor(userId);
        roles.set(roleId, "rf", null, null, "FULL", true, true);
        roles.set(roleId, "rf", "customer", "secret", "NONE", null, null);
        token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        JsonNode def = json(call("POST", "/api/tables/definition", token, Map.of("schema", "rf", "table", "orders")));
        definitionId = new LinkedHashMap<>();
        definitionId.put("dslHash", def.get("definitionId").get("dslHash").asString());
        definitionId.put("workRoleId", roleId);
    }

    private JsonNode column(JsonNode def, String name) {
        for (JsonNode c : def.get("detailColumns")) {
            if (c.get("column").asString().equals(name)) {
                return c;
            }
        }
        return null;
    }

    private HttpResponse<String> refRows(Map<String, Object> body) {
        Map<String, Object> map = new LinkedHashMap<>(Map.of("schema", "rf", "table", "orders"));
        map.putAll(body);
        return call("POST", "/api/tables/reference/rows", token, map);
    }

    /** 誤りの応答の HTTP 状態と code（"403 ACCESS_DENIED" の形。両方を一度に確かめる）。 */
    private String problem(HttpResponse<String> r) {
        return r.statusCode() + " " + json(r).get("code").asString();
    }

    private HttpResponse<String> create(String table, Map<String, Object> values) {
        return call(
                "POST",
                "/api/tables/rows",
                token,
                Map.of("schema", "rf", "table", table, "definitionId", definitionId, "values", values));
    }

    @Test
    void definitionReferences() {
        JsonNode view = json(call("POST", "/api/tables/definition", token, Map.of("schema", "rf", "table", "orders")));
        assertThat(column(view, "customer_id").get("reference").isNull()).isTrue();
        assertThat(column(view, "customer_id").get("formPart").asString()).isEqualTo("text");
        JsonNode def = json(call(
                "POST",
                "/api/tables/definition",
                token,
                Map.of("schema", "rf", "table", "orders", "purpose", "CREATE")));
        JsonNode customer = column(def, "customer_id");
        assertThat(customer.get("formPart").asString()).isEqualTo("lookup");
        assertThat(customer.get("reference").toString())
                .isEqualTo("{\"kind\":\"LOOKUP\",\"status\":\"AVAILABLE\","
                        + "\"picker\":{\"searchFields\":[{\"column\":\"name\",\"displayName\":{\"ja\":\"Name\",\"en\":\"Name\"},"
                        + "\"operator\":\"CONTAINS\",\"valueType\":\"STRING\"},{\"column\":\"id\",\"displayName\":{\"ja\":\"ID\","
                        + "\"en\":\"ID\"},\"operator\":\"EQUALS\",\"valueType\":\"INTEGER\"}],\"listColumns\":[{\"column\":\"id\","
                        + "\"displayName\":{\"ja\":\"ID\",\"en\":\"ID\"},\"valueType\":\"INTEGER\"},{\"column\":\"name\","
                        + "\"displayName\":{\"ja\":\"Name\",\"en\":\"Name\"},\"valueType\":\"STRING\"}]},"
                        + "\"labelValueType\":\"STRING\"}");
        JsonNode category = column(def, "category").get("reference");
        assertThat(category.get("options").toString())
                .isEqualTo("[{\"value\":\"A\",\"label\":\"エー\"},"
                        + "{\"value\":\"B\",\"label\":\"ビー\"},{\"value\":\"OLD\",\"label\":\"古い\"},"
                        + "{\"value\":\"C\",\"label\":null}]");
        assertThat(column(def, "tag").get("reference").get("options").toString())
                .isEqualTo("[{\"value\":\"x\",\"label\":\"エックス\"},{\"value\":\"y\",\"label\":\"ワイ\"}]");
        assertThat(column(def, "mid_id").get("reference").get("options").size()).isEqualTo(200);
        assertThat(column(def, "big_id").get("reference").toString())
                .isEqualTo("{\"kind\":\"REFERENCE\",\"status\":\"TOO_MANY\"}");

        roles.set(roleId, "rf", "category", null, "NONE", null, null);
        JsonNode denied = json(call(
                "POST",
                "/api/tables/definition",
                token,
                Map.of("schema", "rf", "table", "orders", "purpose", "UPDATE")));
        assertThat(column(denied, "category").get("reference").toString())
                .isEqualTo("{\"kind\":\"REFERENCE\",\"status\":\"NO_PERMISSION\"}");
    }

    private List<String> values(JsonNode res) {
        List<String> list = new ArrayList<>();
        res.get("rows").forEach(r -> list.add(r.get("value").asString()));
        return list;
    }

    @Test
    void pickerSearchAndLabel() {
        Map<String, Object> cond = Map.of("conditions", List.of(Map.of("column", "name", "value", "cust")));
        Map<String, Object> page2 = new LinkedHashMap<>(cond);
        page2.put("column", "customer_id");
        page2.put("page", 2);
        JsonNode p2 = json(refRows(page2));
        assertThat(p2.get("rows").size()).isEqualTo(20);
        assertThat(p2.get("hasNext").asBoolean()).isTrue();
        assertThat(p2.get("page").asInt()).isEqualTo(2);
        assertThat(p2.get("rows").get(0).get("cells").size()).isEqualTo(2);
        page2.put("page", 3);
        JsonNode p3 = json(refRows(page2));
        assertThat(p3.get("rows").size()).isEqualTo(4);
        assertThat(p3.get("hasNext").asBoolean()).isFalse();
        assertThat(values(json(refRows(Map.of(
                        "column",
                        "customer_id",
                        "page",
                        1,
                        "conditions",
                        List.of(Map.of("column", "name", "value", "%")))))))
                .containsExactly("7");
        HttpResponse<String> badId = refRows(Map.of(
                "column", "customer_id", "page", 1, "conditions", List.of(Map.of("column", "id", "value", "abc"))));
        assertThat(problem(badId)).isEqualTo("400 VALIDATION_FAILED");
        assertThat(fieldErrors(badId)).isEqualTo("[{\"field\":\"id\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(problem(refRows(Map.of(
                        "column",
                        "customer_id",
                        "page",
                        1,
                        "conditions",
                        List.of(Map.of("column", "secret", "value", "s"), Map.of("column", "id", "value", "abc"))))))
                .isEqualTo("403 ACCESS_DENIED");
        for (Map<String, Object> bad : List.<Map<String, Object>>of(
                Map.of(
                        "column",
                        "customer_id",
                        "page",
                        1,
                        "value",
                        "1",
                        "conditions",
                        List.of(Map.of("column", "name", "value", "c"))),
                Map.of(
                        "column",
                        "customer_id",
                        "page",
                        0,
                        "conditions",
                        List.of(Map.of("column", "name", "value", "c"))),
                Map.of(
                        "column",
                        "customer_id",
                        "page",
                        1,
                        "conditions",
                        List.of(Map.of("column", "name", "value", ""))),
                Map.of("column", "customer_id"))) {
            HttpResponse<String> r = refRows(bad);
            assertThat(problem(r)).as(bad.toString()).isEqualTo("400 VALIDATION_FAILED");
            assertThat(json(r).has("fieldErrors")).isFalse();
            assertThat(json(r).has("definitionChanged")).isFalse();
        }
        assertThat(problem(refRows(Map.of(
                        "column",
                        "category",
                        "page",
                        1,
                        "conditions",
                        List.of(Map.of("column", "label", "value", "x"))))))
                .isEqualTo("403 ACCESS_DENIED");

        JsonNode label = json(refRows(Map.of("column", "customer_id", "value", "7")));
        assertThat(label.toString())
                .isEqualTo("{\"rows\":[{\"value\":\"7\",\"label\":\"100%\",\"cells\":[]}],"
                        + "\"page\":null,\"hasNext\":false}");
        assertThat(json(refRows(Map.of("column", "category", "value", "A")))
                        .get("rows")
                        .get(0)
                        .get("label")
                        .asString())
                .isEqualTo("エー");
        // ラベルの1件読みで、当たる行が無い・値のカラムの型として読めない値は 400・404 でなく 403（BIZ-072・BIZ-074）
        assertThat(problem(refRows(Map.of("column", "customer_id", "value", "999"))))
                .isEqualTo("403 ACCESS_DENIED");
        assertThat(problem(refRows(Map.of("column", "customer_id", "value", "abc"))))
                .isEqualTo("403 ACCESS_DENIED");
        assertThat(problem(refRows(Map.of("column", "id", "value", "1")))).isEqualTo("403 ACCESS_DENIED");
        roles.set(roleId, "rf", "orders", "customer_id", "READ", null, null);
        assertThat(problem(refRows(Map.of("column", "customer_id", "value", "7"))))
                .isEqualTo("403 ACCESS_DENIED");
    }

    @Test
    void lookupWithoutLabelColumn() throws Exception {
        // LOOKUP の labelColumn は任意（DSL-014・DSL-052）。無ければラベルは null で、権限は値のカラムなどで決める
        String yaml;
        try (InputStream in = getClass().getResourceAsStream("biz-ref-postgresql.yaml")) {
            yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String noLabel = yaml.replace(
                "options: { source: LOOKUP, table: customer, valueColumn: id, labelColumn: name, ",
                "options: { source: LOOKUP, table: customer, valueColumn: id, ");
        assertThat(noLabel).isNotEqualTo(yaml);
        dsl.apply(noLabel);
        JsonNode def = json(call(
                "POST",
                "/api/tables/definition",
                token,
                Map.of("schema", "rf", "table", "orders", "purpose", "CREATE")));
        JsonNode reference = column(def, "customer_id").get("reference");
        assertThat(reference.get("status").asString()).isEqualTo("AVAILABLE");
        assertThat(reference.has("picker")).isTrue();
        assertThat(reference.has("labelValueType")).isFalse();
        definitionId.put("dslHash", def.get("definitionId").get("dslHash").asString());

        JsonNode found = json(refRows(Map.of(
                "column", "customer_id", "page", 1, "conditions", List.of(Map.of("column", "id", "value", "7")))));
        assertThat(found.get("rows").toString())
                .isEqualTo("[{\"value\":\"7\",\"label\":null,\"cells\":[\"7\",\"100%\"]}]");
        assertThat(json(refRows(Map.of("column", "customer_id", "value", "7"))).toString())
                .isEqualTo("{\"rows\":[{\"value\":\"7\",\"label\":null,\"cells\":[]}],"
                        + "\"page\":null,\"hasNext\":false}");

        HttpResponse<String> ok = create("orders", Map.of("category", "A", "customer_id", "7"));
        assertThat(ok.statusCode()).as(ok.body()).isEqualTo(201);
        HttpResponse<String> missing = create("orders", Map.of("category", "A", "customer_id", "999"));
        assertThat(problem(missing)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        assertThat(fieldErrors(missing)).isEqualTo("[{\"field\":\"customer_id\",\"reason\":\"REFERENCE_NOT_FOUND\"}]");

        // 値のカラムが読めなければ従来どおり NO_PERMISSION
        roles.set(roleId, "rf", "customer", "id", "NONE", null, null);
        JsonNode denied = json(call(
                "POST",
                "/api/tables/definition",
                token,
                Map.of("schema", "rf", "table", "orders", "purpose", "CREATE")));
        assertThat(column(denied, "customer_id").get("reference").toString())
                .isEqualTo("{\"kind\":\"LOOKUP\",\"status\":\"NO_PERMISSION\"}");
    }

    @Test
    void checksReferencesBeforeSaving() {
        HttpResponse<String> ok = create("orders", Map.of("category", "A", "customer_id", "7", "tag", "x"));
        assertThat(ok.statusCode()).as(ok.body()).isEqualTo(201);
        String id = json(ok).get("key").get("id").asString();

        HttpResponse<String> missing = create("orders", Map.of("category", "Z", "customer_id", "999"));
        assertThat(problem(missing)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        assertThat(fieldErrors(missing))
                .isEqualTo("[{\"field\":\"customer_id\",\"reason\":\"REFERENCE_NOT_FOUND\"},"
                        + "{\"field\":\"category\",\"reason\":\"REFERENCE_NOT_FOUND\"}]");
        HttpResponse<String> lower = create("orders", Map.of("category", "a"));
        assertThat(problem(lower)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        assertThat(fieldErrors(lower)).isEqualTo("[{\"field\":\"category\",\"reason\":\"REFERENCE_NOT_FOUND\"}]");
        HttpResponse<String> required = create("orders", Map.of("tag", "y"));
        assertThat(problem(required)).isEqualTo("400 VALIDATION_FAILED");
        assertThat(fieldErrors(required)).isEqualTo("[{\"field\":\"category\",\"reason\":\"REQUIRED\"}]");
        HttpResponse<String> tooMany = create("orders2", Map.of());
        // 参照先が選べない（TOO_MANY）必須のカラムに値が無い: 409 BUSINESS_REFERENCE_NOT_FOUND・NOT_EDITABLE_NOT_NULL（BIZ-075 の 3・4）
        assertThat(problem(tooMany)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        assertThat(fieldErrors(tooMany)).isEqualTo("[{\"field\":\"big_id\",\"reason\":\"NOT_EDITABLE_NOT_NULL\"}]");
        HttpResponse<String> tooManyValue = create("orders2", Map.of("big_id", "1"));
        assertThat(problem(tooManyValue)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        assertThat(fieldErrors(tooManyValue)).isEqualTo("[{\"field\":\"big_id\",\"reason\":\"REFERENCE_NOT_FOUND\"}]");

        // 前と同じ値の参照は確かめない（参照先から消えていても通る）
        TargetDbContainers.execute(
                TargetDbContainers.postgres(),
                "UPDATE rf.orders SET category = 'OLD' WHERE id = " + id,
                "DELETE FROM rf.category WHERE code = 'OLD'");
        HttpResponse<String> same = call(
                "PATCH",
                "/api/tables/rows",
                token,
                Map.of(
                        "schema",
                        "rf",
                        "table",
                        "orders",
                        "definitionId",
                        definitionId,
                        "key",
                        Map.of("id", id),
                        "values",
                        Map.of("category", "OLD")));
        assertThat(same.statusCode()).as(same.body()).isEqualTo(200);
        HttpResponse<String> changed = call(
                "PATCH",
                "/api/tables/rows",
                token,
                Map.of(
                        "schema",
                        "rf",
                        "table",
                        "orders",
                        "definitionId",
                        definitionId,
                        "key",
                        Map.of("id", id),
                        "values",
                        Map.of("category", "Z")));
        assertThat(problem(changed)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        HttpResponse<String> noRow = call(
                "PATCH",
                "/api/tables/rows",
                token,
                Map.of(
                        "schema",
                        "rf",
                        "table",
                        "orders",
                        "definitionId",
                        definitionId,
                        "key",
                        Map.of("id", "99999"),
                        "values",
                        Map.of("category", "Z")));
        assertThat(problem(noRow)).isEqualTo("404 BUSINESS_ROW_NOT_FOUND");
    }
}
