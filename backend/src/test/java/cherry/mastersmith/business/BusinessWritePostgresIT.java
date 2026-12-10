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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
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
class BusinessWritePostgresIT extends ApiTestBase {

    @DynamicPropertySource
    static void target(DynamicPropertyRegistry registry) {
        var pg = TargetDbContainers.postgres();
        registry.add("mastersmith.target-db.type", () -> "postgresql");
        registry.add("mastersmith.target-db.host", pg::getHost);
        registry.add("mastersmith.target-db.port", () -> pg.getFirstMappedPort().toString());
        registry.add("mastersmith.target-db.database", () -> "app");
        registry.add("mastersmith.target-db.schema", () -> "bw");
        registry.add("mastersmith.target-db.username", pg::getUsername);
        registry.add("mastersmith.target-db.password", pg::getPassword);
        registry.add("mastersmith.target-db.write.username", pg::getUsername);
        registry.add("mastersmith.target-db.write.password", pg::getPassword);
    }

    @BeforeAll
    static void createTables() {
        TargetDbContainers.execute(
                TargetDbContainers.postgres(),
                "DROP SCHEMA IF EXISTS bw CASCADE",
                "CREATE SCHEMA bw",
                "CREATE TABLE bw.dept (code varchar(10) PRIMARY KEY, name varchar(40) NOT NULL)",
                "CREATE TABLE bw.emp (id serial PRIMARY KEY, email varchar(100), dept_code varchar(10) REFERENCES"
                        + " bw.dept(code), name varchar(10) NOT NULL, slow text, amount numeric(5,2) CHECK (amount < 900),"
                        + " qty int4 NOT NULL DEFAULT 1, at timestamptz(3), local_at timestamp, tt timetz, flag boolean,"
                        + " kind varchar(1), memo varchar(10), ro varchar(10))",
                "CREATE TABLE bw.nn (id int4 PRIMARY KEY, req varchar(10) NOT NULL)",
                "CREATE TABLE bw.unq (id int4 PRIMARY KEY, code varchar(10) UNIQUE)",
                "CREATE TABLE bw.comp (a int4, b int4, v text, PRIMARY KEY (a, b))",
                "CREATE TABLE bw.nopk (a int4)",
                "CREATE VIEW bw.v_emp AS SELECT id FROM bw.emp",
                "INSERT INTO bw.dept VALUES ('D1', '一課'), ('D2', '二課')",
                "INSERT INTO bw.unq VALUES (1, 'X')",
                "INSERT INTO bw.comp VALUES (1, 1, 'a'), (1, 2, 'b')");
    }

    @Autowired
    TestDsl dsl;

    @Autowired
    TestRoles roles;

    String token;
    long userId;
    long roleId;
    Map<String, Object> definitionId;

    @BeforeEach
    void setUp() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("biz-write-postgresql.yaml")) {
            dsl.apply(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        String email = TestUsers.uniqueEmail("bw");
        userId = users.create(email, false);
        roleId = roles.roleFor(userId);
        roles.set(roleId, "bw", null, null, "FULL", true, true);
        roles.set(roleId, "bw", "emp", "ro", "READ", null, null);
        token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        JsonNode def = json(call("POST", "/api/tables/definition", token, Map.of("schema", "bw", "table", "emp")));
        definitionId = new HashMap<>();
        definitionId.put("dslHash", def.get("definitionId").get("dslHash").asString());
        definitionId.put("workRoleId", def.get("definitionId").get("workRoleId").asLong());
    }

    private Map<String, Object> req(String table, Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("schema", "bw");
        map.put("table", table);
        map.put("definitionId", definitionId);
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private static Map<String, Object> values(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private HttpResponse<String> create(String table, Map<String, Object> values) {
        return call("POST", "/api/tables/rows", token, req(table, "values", values));
    }

    private HttpResponse<String> update(String table, Map<String, Object> key, Map<String, Object> values) {
        return call("PATCH", "/api/tables/rows", token, req(table, "key", key, "values", values));
    }

    private HttpResponse<String> delete(String table, Map<String, Object> key) {
        return call("POST", "/api/tables/rows/delete", token, req(table, "key", key));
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

    private static String scalar(String sql) {
        var pg = TargetDbContainers.postgres();
        try (Connection c = DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
                Statement s = c.createStatement();
                ResultSet rs = s.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> lastAudit() {
        return jdbc
                .sql("SELECT event_type, result, failure_reason, detail, target_schema, target_table, work_role_id,"
                        + " request_path FROM audit_events WHERE actor_user_id = ? ORDER BY audit_event_id DESC")
                .param(userId)
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElse(null);
    }

    private long auditCount() {
        return jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE actor_user_id = ?")
                .param(userId)
                .query(Long.class)
                .single();
    }

    @Test
    void createReadUpdateDelete() {
        HttpResponse<String> created = create(
                "emp",
                values(
                        "email",
                        "a@example.com",
                        "dept_code",
                        "D1",
                        "name",
                        "山田",
                        "amount",
                        "12.5",
                        "at",
                        "2026-03-31T15:00:00Z",
                        "local_at",
                        "2026-03-31T15:00:00",
                        "tt",
                        "10:00:00+05:45",
                        "flag",
                        "true",
                        "kind",
                        "A"));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        String id = json(created).get("key").get("id").asString();
        Map<String, Object> audit = lastAudit();
        assertThat(audit.get("EVENT_TYPE")).isEqualTo("BUSINESS_ROW_CREATED");
        assertThat(audit.get("RESULT")).isEqualTo("SUCCESS");
        assertThat(audit.get("DETAIL")).isEqualTo("{\"key\":{\"id\":\"" + id + "\"},\"keyTruncated\":false}");
        assertThat(audit.get("TARGET_SCHEMA")).isEqualTo("bw");
        assertThat(audit.get("TARGET_TABLE")).isEqualTo("emp");
        assertThat(((Number) audit.get("WORK_ROLE_ID")).longValue()).isEqualTo(roleId);
        assertThat(audit.get("REQUEST_PATH")).isEqualTo("/api/tables/rows");

        JsonNode row = json(call(
                        "POST",
                        "/api/tables/rows/get",
                        token,
                        Map.of("schema", "bw", "table", "emp", "key", Map.of("id", id))))
                .get("values");
        assertThat(row.get("at").asString()).isEqualTo("2026-03-31T15:00:00.000+00:00");
        assertThat(row.get("local_at").asString()).isEqualTo("2026-03-31T15:00:00.000000");
        assertThat(row.get("tt").asString()).isEqualTo("10:00:00+05:45");
        assertThat(row.get("amount").asString()).isEqualTo("12.50");
        assertThat(row.get("qty").asString()).isEqualTo("1");

        // 読んだ値を送り返しても変わらない
        HttpResponse<String> same =
                update("emp", Map.of("id", id), values("at", row.get("at").asString(), "email", "a@example.com"));
        assertThat(same.statusCode()).as(same.body()).isEqualTo(200);
        assertThat(scalar("SELECT to_char(at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.MS') FROM bw.emp WHERE id = "
                        + id))
                .isEqualTo("2026-03-31 15:00:00.000");
        assertThat(update("emp", Map.of("id", id), values("name", "佐藤")).statusCode())
                .isEqualTo(200);
        assertThat(update("emp", Map.of("id", id), values("name", "鈴木")).statusCode())
                .isEqualTo(200);
        assertThat(scalar("SELECT name FROM bw.emp WHERE id = " + id)).isEqualTo("鈴木");
        assertThat(lastAudit().get("DETAIL")).isEqualTo("{\"key\":{\"id\":\"" + id + "\"},\"keyTruncated\":false}");
        assertThat(delete("emp", Map.of("id", id)).statusCode()).isEqualTo(200);
        assertThat(lastAudit().get("EVENT_TYPE")).isEqualTo("BUSINESS_ROW_DELETED");
        HttpResponse<String> gone = update("emp", Map.of("id", id), values("name", "再び"));
        assertThat(problem(gone)).isEqualTo("404 BUSINESS_ROW_NOT_FOUND");
        assertThat(lastAudit().get("FAILURE_REASON")).isEqualTo("BUSINESS_ROW_NOT_FOUND");
        assertThat(problem(delete("emp", Map.of("id", id)))).isEqualTo("404 BUSINESS_ROW_NOT_FOUND");
        assertThat(lastAudit().get("DETAIL")).isEqualTo("{\"key\":{\"id\":\"" + id + "\"},\"keyTruncated\":false}");

        HttpResponse<String> withKey = create("dept", values("code", "D9", "name", "九課"));
        assertThat(withKey.statusCode()).isEqualTo(201);
        assertThat(json(withKey).get("key").toString()).isEqualTo("{\"code\":\"D9\"}");
        HttpResponse<String> noKey = create("nopk", values("a", "1"));
        assertThat(noKey.statusCode()).isEqualTo(201);
        assertThat(json(noKey).has("key")).isFalse();
        HttpResponse<String> composite = update("comp", values("a", "1", "b", "2"), values("v", "B"));
        assertThat(composite.statusCode()).isEqualTo(200);
        assertThat(scalar("SELECT v FROM bw.comp WHERE a = 1 AND b = 2")).isEqualTo("B");
        assertThat(scalar("SELECT v FROM bw.comp WHERE a = 1 AND b = 1")).isEqualTo("a");
    }

    @Test
    void validation() {
        HttpResponse<String> r = create(
                "emp",
                values(
                        "email", "x".repeat(101),
                        "name", "a",
                        "amount", "1000.00",
                        "qty", "101",
                        "at", "2026-01-01T00:00:00.1234Z",
                        "flag", "1",
                        "kind", "C",
                        "memo", "😀".repeat(10),
                        "ro", "x",
                        "no_such", "x",
                        "id", ""));
        assertThat(validationErrors(r))
                .isEqualTo("[{\"field\":\"email\",\"reason\":\"TOO_LONG\"},"
                        + "{\"field\":\"name\",\"reason\":\"TOO_SHORT\"},{\"field\":\"amount\",\"reason\":\"TOO_MANY_DIGITS\"},"
                        + "{\"field\":\"qty\",\"reason\":\"OUT_OF_RANGE\"},{\"field\":\"at\",\"reason\":\"TOO_MANY_DIGITS\"},"
                        + "{\"field\":\"flag\",\"reason\":\"INVALID_VALUE\"},{\"field\":\"kind\",\"reason\":\"NOT_A_CHOICE\"},"
                        + "{\"field\":\"ro\",\"reason\":\"NOT_ALLOWED\"},{\"field\":\"\",\"reason\":\"NOT_ALLOWED\"},"
                        + "{\"field\":\"id\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(json(r).get("definitionChanged").asBoolean()).isFalse();
        assertThat(validationErrors(create("emp", values("dept_code", "D1"))))
                .isEqualTo("[{\"field\":\"name\",\"reason\":\"REQUIRED\"}]");
        assertThat(validationErrors(create("emp", values("name", "", "qty", null))))
                .isEqualTo(
                        "[{\"field\":\"name\",\"reason\":\"REQUIRED\"},{\"field\":\"qty\",\"reason\":\"NOT_NULL\"}]");
        HttpResponse<String> pattern = create("emp", values("name", "ab1"));
        assertThat(validationErrors(pattern))
                .isEqualTo("[{\"field\":\"name\",\"reason\":\"PATTERN_MISMATCH\","
                        + "\"message\":{\"ja\":\"数字は使えません\",\"en\":\"No digits\"}}]");
        long start = System.nanoTime();
        HttpResponse<String> slow = create("emp", values("name", "遅い", "slow", "a".repeat(10_000)));
        assertThat(validationErrors(slow)).isEqualTo("[{\"field\":\"slow\",\"reason\":\"PATTERN_TIMEOUT\"}]");
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(3_000);
        HttpResponse<String> valid = create(
                "emp", values("name", "ok", "amount", "1.230", "at", "2026-01-01T00:00:00.1230Z", "slow", "aab"));
        assertThat(valid.statusCode()).as(valid.body()).isEqualTo(201);
        assertThat(fieldErrors(valid)).isNull();
        assertThat(validationErrors(update("emp", Map.of("id", "1"), values())))
                .isEqualTo("[{\"field\":\"\",\"reason\":\"NO_CHANGE\"}]");
        assertThat(validationErrors(update("emp", Map.of("id", "1"), values("id", "2"))))
                .isEqualTo("[{\"field\":\"id\",\"reason\":\"NOT_ALLOWED\"}]");
        long audits = auditCount();
        create("emp", values("name", "a"));
        assertThat(auditCount()).isEqualTo(audits);
    }

    @Test
    void decisionOrder() {
        Map<String, Object> noDefinition =
                new LinkedHashMap<>(Map.of("schema", "bw", "table", "emp", "values", Map.of("name", "a")));
        assertThat(problem(call("POST", "/api/tables/rows", token, noDefinition)))
                .isEqualTo("409 BUSINESS_DEFINITION_CHANGED");
        Map<String, Object> stale = new LinkedHashMap<>(noDefinition);
        stale.put("definitionId", Map.of("dslHash", "0".repeat(64), "workRoleId", roleId));
        assertThat(problem(call("POST", "/api/tables/rows", token, stale)))
                .isEqualTo("409 BUSINESS_DEFINITION_CHANGED");
        assertThat(problem(create("v_emp", values("id", "1")))).isEqualTo("409 BUSINESS_ROW_OPERATION_NOT_ALLOWED");
        assertThat(lastAudit().get("FAILURE_REASON")).isEqualTo("BUSINESS_ROW_OP_NOT_ALLOWED");
        assertThat(lastAudit().get("DETAIL")).isNull();
        assertThat(problem(update("nopk", values("a", "1"), values("a", "2"))))
                .isEqualTo("409 BUSINESS_ROW_OPERATION_NOT_ALLOWED");
        assertThat(problem(call("POST", "/api/tables/rows", null, req("emp", "values", Map.of()))))
                .isEqualTo("401 AUTHENTICATION_REQUIRED");
    }

    @Test
    void permissions() {
        String email = TestUsers.uniqueEmail("reader");
        long reader = users.create(email, false);
        long readerRole = roles.roleFor(reader);
        roles.set(readerRole, "bw", null, null, "READ", null, null);
        roles.set(readerRole, "bw", "emp", "id", "FULL", null, null);
        String readerToken = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        JsonNode def =
                json(call("POST", "/api/tables/definition", readerToken, Map.of("schema", "bw", "table", "emp")));
        Map<String, Object> id =
                Map.of("dslHash", def.get("definitionId").get("dslHash").asString(), "workRoleId", readerRole);
        Map<String, Object> base = new LinkedHashMap<>(Map.of("schema", "bw", "table", "emp", "definitionId", id));
        Map<String, Object> createReq = new LinkedHashMap<>(base);
        createReq.put("values", Map.of("name", "x"));
        assertThat(problem(call("POST", "/api/tables/rows", readerToken, createReq)))
                .isEqualTo("403 ACCESS_DENIED");
        Map<String, Object> updateReq = new LinkedHashMap<>(base);
        updateReq.put("key", Map.of("id", "1"));
        updateReq.put("values", Map.of("name", "x"));
        assertThat(problem(call("PATCH", "/api/tables/rows", readerToken, updateReq)))
                .isEqualTo("403 ACCESS_DENIED");
        Map<String, Object> deleteReq = new LinkedHashMap<>(base);
        deleteReq.put("key", Map.of("id", "1"));
        assertThat(problem(call("POST", "/api/tables/rows/delete", readerToken, deleteReq)))
                .isEqualTo("403 ACCESS_DENIED");
        Map<String, Object> viewReq = new LinkedHashMap<>(base);
        viewReq.put("table", "v_emp");
        viewReq.put("values", Map.of());
        assertThat(problem(call("POST", "/api/tables/rows", readerToken, viewReq)))
                .isEqualTo("409 BUSINESS_ROW_OPERATION_NOT_ALLOWED");
    }

    @Test
    void constraintViolations() {
        HttpResponse<String> first = create("emp", values("email", "dup@example.com", "name", "一人目"));
        assertThat(first.statusCode()).isEqualTo(201);
        String id = json(first).get("key").get("id").asString();
        long before = Long.parseLong(scalar("SELECT COUNT(*) FROM bw.emp"));
        HttpResponse<String> dup = create("emp", values("email", "dup@example.com", "name", "二人目"));
        assertThat(problem(dup)).isEqualTo("409 BUSINESS_DUPLICATE_VALUE");
        assertThat(fieldErrors(dup)).isEqualTo("[{\"field\":\"email\",\"reason\":\"DUPLICATE\"}]");
        assertThat(lastAudit().get("FAILURE_REASON")).isEqualTo("BUSINESS_DUPLICATE_VALUE");
        assertThat(lastAudit().get("DETAIL")).isNull();
        assertThat(Long.parseLong(scalar("SELECT COUNT(*) FROM bw.emp"))).isEqualTo(before);
        assertThat(update("emp", Map.of("id", id), values("email", "dup@example.com"))
                        .statusCode())
                .isEqualTo(200);

        // DSL に unique の無い DB の一意の制約: 候補が無いため field は ""（BIZ-049）
        HttpResponse<String> dbUnique = create("unq", values("id", "2", "code", "X"));
        assertThat(problem(dbUnique)).isEqualTo("409 BUSINESS_DUPLICATE_VALUE");
        assertThat(fieldErrors(dbUnique)).isEqualTo("[{\"field\":\"\",\"reason\":\"DUPLICATE\"}]");

        HttpResponse<String> fk = create("emp", values("name", "所属", "dept_code", "NONE"));
        assertThat(problem(fk)).isEqualTo("409 BUSINESS_REFERENCE_NOT_FOUND");
        assertThat(fieldErrors(fk)).isEqualTo("[{\"field\":\"dept_code\",\"reason\":\"REFERENCE_NOT_FOUND\"}]");

        create("emp", values("name", "所属", "dept_code", "D2"));
        HttpResponse<String> parent = delete("dept", Map.of("code", "D2"));
        assertThat(problem(parent)).isEqualTo("409 BUSINESS_SAVE_REJECTED");
        assertThat(json(parent).has("fieldErrors")).isFalse();
        assertThat(scalar("SELECT COUNT(*) FROM bw.dept WHERE code = 'D2'")).isEqualTo("1");

        HttpResponse<String> nn = create("nn", values("id", "1"));
        assertThat(problem(nn)).isEqualTo("409 BUSINESS_SAVE_REJECTED");
        assertThat(fieldErrors(nn)).isEqualTo("[{\"field\":\"\",\"reason\":\"NOT_EDITABLE_NOT_NULL\"}]");

        HttpResponse<String> check = update("emp", Map.of("id", id), values("amount", "950"));
        assertThat(problem(check)).isEqualTo("409 BUSINESS_SAVE_REJECTED");
        assertThat(lastAudit().get("FAILURE_REASON")).isEqualTo("BUSINESS_SAVE_REJECTED");
        assertThat(scalar("SELECT amount FROM bw.emp WHERE id = " + id)).isNull();
        // トレース ID（乱数の 16 進数）にたまたま 950 が入ることがあるため、外してから確かめる
        assertThat(check.body().replaceAll("\"traceId\":\"[0-9a-f]+\"", ""))
                .doesNotContain("950")
                .doesNotContain("amount_check");
    }

    @Test
    void largeBodyLimit() {
        String pad = "x".repeat(4_194_304);
        String big = "{\"schema\":\"bw\",\"table\":\"emp\",\"pad\":\"" + pad + "\"}";
        assertThat(problem(call("POST", "/api/tables/rows", token, big))).isEqualTo("413 PAYLOAD_TOO_LARGE");
        String prefix = "{\"schema\":\"bw\",\"table\":\"emp\",\"pad\":\"";
        String exact = prefix + "x".repeat(4_194_304 - prefix.length() - 2) + "\"}";
        // 上限ちょうどは受け付け、本文に定義の ID が無いので定義の照合で 409 になる
        assertThat(problem(call("PATCH", "/api/tables/rows", token, exact)))
                .isEqualTo("409 BUSINESS_DEFINITION_CHANGED");
    }

    @Test
    void auditDetailIsTruncated() {
        String detail = AuditKeyDetail.of(Map.of("id", "x".repeat(20_000)));
        assertThat(detail.length()).isLessThanOrEqualTo(16_384);
        assertThat(detail).endsWith("\"},\"keyTruncated\":true}");
        Map<String, String> pair = new LinkedHashMap<>();
        pair.put("a", "\"\n" + "😀".repeat(5_000));
        pair.put("b", "😀".repeat(5_000));
        String two = AuditKeyDetail.of(pair);
        assertThat(two.length()).isLessThanOrEqualTo(16_384);
        assertThat(two).contains("\\\"\\n");
        assertThat(Character.isHighSurrogate(two.charAt(two.indexOf("\"},\"keyTruncated") - 1)))
                .isFalse();
        assertThat(List.of(AuditKeyDetail.of(Map.of("id", "7"))))
                .containsExactly("{\"key\":{\"id\":\"7\"},\"keyTruncated\":false}");
    }
}
