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
package cherry.mastersmith.permission;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.TestDsl;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class PermissionApiIT extends ApiTestBase {

    @Autowired
    TestDsl dsl;

    String admin;

    @BeforeEach
    void setUp() {
        dsl.apply(TestDsl.sample());
        admin = loginNew("permadmin", true);
    }

    @AfterEach
    void tearDown() {
        dsl.clear();
    }

    private long role() {
        HttpResponse<String> r = call("POST", "/api/admin/roles", admin, Map.of("name", "R" + UUID.randomUUID()));
        return json(r).get("roleId").asLong();
    }

    private static Map<String, Object> entry(
            String s, String t, String c, String main, Boolean create, Boolean delete) {
        Map<String, Object> m = new HashMap<>();
        m.put("schemaName", s);
        m.put("tableName", t);
        m.put("columnName", c);
        m.put("main", main);
        m.put("create", create);
        m.put("delete", delete);
        return m;
    }

    private static Map<String, Object> scope(String s, String t) {
        Map<String, Object> m = new HashMap<>();
        m.put("schemaName", s);
        m.put("tableName", t);
        return m;
    }

    private HttpResponse<String> save(long role, Map<String, Object> scope, List<Map<String, Object>> entries) {
        return call(
                "PUT", "/api/admin/roles/" + role + "/permissions", admin, Map.of("scope", scope, "entries", entries));
    }

    @Test
    void savesAndReadsTree() {
        long r = role();
        HttpResponse<String> saved =
                save(r, scope("sales", "dept_mst"), List.of(entry("sales", "dept_mst", null, "READ", true, null)));
        assertThat(saved.statusCode()).isEqualTo(204);
        assertThat(json(save(
                                r,
                                scope("sales", "dept_mst"),
                                List.of(entry("sales", "dept_mst", null, "READ", true, null))))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NO_CHANGE");
        JsonNode tables = json(call("GET", "/api/admin/roles/" + r + "/permissions/tables?schema=sales", admin, null));
        JsonNode dept = tables.get("items").get(0);
        assertThat(dept.get("tableName").asString()).isEqualTo("dept_mst");
        assertThat(dept.get("explicit").toString()).isEqualTo("{\"main\":\"READ\",\"create\":true,\"delete\":null}");
        assertThat(dept.get("inMenu").asBoolean()).isTrue();
        assertThat(dept.get("inheritedFrom").asString()).isEqualTo("EXPLICIT");
        JsonNode emp = tables.get("items").get(1);
        assertThat(emp.get("effective").get("main").asString()).isEqualTo("NONE");

        JsonNode schemas = json(call("GET", "/api/admin/roles/" + r + "/permissions/schemas", admin, null));
        assertThat(schemas.get("items").get(0).get("displayName").asString()).isEqualTo("販売");
        JsonNode en = json(http.get(
                "/api/admin/roles/" + r + "/permissions/schemas",
                Map.of("Authorization", "Bearer " + admin, "Accept-Language", "en-US")));
        assertThat(en.get("items").get(0).get("displayName").asString()).isEqualTo("Sales");
        assertThat(fieldErrors(call("GET", "/api/admin/roles/" + r + "/permissions/tables?schema=", admin, null)))
                .isEqualTo("[{\"field\":\"schema\",\"reason\":\"REQUIRED\"}]");
        assertThat(json(call("GET", "/api/admin/roles/" + r + "/permissions/tables?schema=X", admin, null))
                        .get("items")
                        .size())
                .isZero();
        Map<String, Object> audit = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'ROLE_PERMISSION_CHANGED'"
                        + " AND target_role_id = ? AND result = 'SUCCESS'")
                .param(r)
                .query()
                .singleRow();
        assertThat((String) audit.get("DETAIL")).contains("\"changes\"").contains("\"after\":{\"main\":\"READ\"");
    }

    @Test
    void validatesSaveRequests() {
        long r = role();
        assertThat(fieldErrors(
                        save(r, scope("sales", null), List.of(entry("sales", "dept_mst", null, "READ", null, null)))))
                .isEqualTo("[{\"field\":\"entries[0]\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(fieldErrors(save(
                        r,
                        scope("sales", "dept_mst"),
                        List.of(entry("sales", "dept_mst", "kind", "READ", true, null)))))
                .isEqualTo("[{\"field\":\"entries[0].create\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(fieldErrors(save(
                        r, scope("sales", "dept_mst"), List.of(entry("sales", "dept_mst", null, "read", null, null)))))
                .isEqualTo("[{\"field\":\"entries[0].main\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(fieldErrors(save(
                        r,
                        scope("sales", "dept_mst"),
                        List.of(
                                entry("sales", "dept_mst", null, "READ", null, null),
                                entry("sales", "dept_mst", null, "FULL", null, null)))))
                .isEqualTo("[{\"field\":\"entries[1]\",\"reason\":\"INVALID_VALUE\"}]");
        Map<String, Object> scopeWithColumn = scope("sales", "dept_mst");
        scopeWithColumn.put("columnName", "x");
        assertThat(fieldErrors(save(r, scopeWithColumn, List.of(entry("sales", "dept_mst", null, "READ", null, null)))))
                .isEqualTo("[{\"field\":\"scope.columnName\",\"reason\":\"INVALID_VALUE\"}]");
        assertThat(fieldErrors(
                        save(r, scope("a".repeat(129), null), List.of(entry("a", null, null, "READ", null, null)))))
                .isEqualTo("[{\"field\":\"scope.schemaName\",\"reason\":\"TOO_LONG\"}]");
        HttpResponse<String> notInDsl = save(
                r,
                scope("sales", "dept_mst"),
                List.of(
                        entry("sales", "dept_mst", "dept_code", "NONE", null, null),
                        entry("sales", "dept_mst", "no_such", "READ", null, null)));
        assertThat(json(notInDsl).get("code").asString()).isEqualTo("PERMISSION_TARGET_NOT_IN_DSL");
        assertThat(json(save(99999999, scope("sales", null), List.of(entry("sales", null, null, "READ", null, null))))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NOT_FOUND");
    }

    @Test
    void workRoleAndNavigation() {
        String email = TestUsers.uniqueEmail("worker");
        long u = users.create(email, false);
        String token = AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
        JsonNode empty = json(call("GET", "/api/me/work-role", token, null));
        assertThat(empty.toString()).isEqualTo("{\"roles\":[],\"current\":null}");
        assertThat(json(call("GET", "/api/me/navigation", token, null)).toString())
                .isEqualTo("{\"items\":[],\"emptyReason\":\"NOTHING_VISIBLE\"}");

        long r1 = role();
        long r2 = role();
        save(r1, scope("sales", null), List.of(entry("sales", null, null, "READ", null, null)));
        save(r2, scope("sales", "dept_mst"), List.of(entry("sales", "dept_mst", null, "FULL", null, null)));
        call("POST", "/api/admin/roles/" + r1 + "/assignments", admin, Map.of("userId", u));
        call("POST", "/api/admin/roles/" + r2 + "/assignments", admin, Map.of("userId", u));
        JsonNode wr = json(call("GET", "/api/me/work-role", token, null));
        assertThat(wr.get("current").get("roleId").asLong()).isEqualTo(r1);
        JsonNode nav = json(call("GET", "/api/me/navigation", token, null));
        assertThat(nav.get("emptyReason").isNull()).isTrue();
        JsonNode group = nav.get("items").get(0);
        assertThat(group.get("id").asString()).isEqualTo("0");
        assertThat(group.get("navigable").asBoolean()).isFalse();
        assertThat(group.get("icon").asString()).isEqualTo("folder");
        JsonNode dept = group.get("items").get(0).get("items").get(0);
        assertThat(dept.get("id").asString()).isEqualTo("0.0.0");
        assertThat(dept.get("table").toString()).isEqualTo("{\"schemaName\":\"sales\",\"tableName\":\"dept_mst\"}");
        assertThat(dept.get("tableKind").asString()).isEqualTo("TABLE");
        assertThat(nav.get("items").get(1).get("tableKind").asString()).isEqualTo("VIEW");

        assertThat(call("PUT", "/api/me/work-role", token, Map.of("roleId", r2, "userId", 1))
                        .statusCode())
                .isEqualTo(204);
        Map<String, Object> audit = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'WORK_ROLE_SWITCHED'"
                        + " AND actor_user_id = ? ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .param(u)
                .query()
                .singleRow();
        assertThat((String) audit.get("DETAIL")).startsWith("{\"fromRoleId\":" + r1);
        assertThat(call("PUT", "/api/me/work-role", token, Map.of("roleId", r2)).statusCode())
                .isEqualTo(204);
        JsonNode nav2 = json(call("GET", "/api/me/navigation", token, null));
        assertThat(nav2.get("items").size()).isEqualTo(1);
        assertThat(nav2.get("items").get(0).get("items").get(0).get("items").size())
                .isEqualTo(1);
        assertThat(json(call("PUT", "/api/me/work-role", token, Map.of("roleId", 99999999)))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NOT_ASSIGNED");
        assertThat(fieldErrors(call("PUT", "/api/me/work-role", token, Map.of())))
                .isEqualTo("[{\"field\":\"roleId\",\"reason\":\"REQUIRED\"}]");

        JsonNode mine = json(call("GET", "/api/me/permissions/columns?schema=sales&table=dept_mst", token, null));
        assertThat(mine.get("workRole").get("roleId").asLong()).isEqualTo(r2);
        assertThat(mine.get("items").get(0).get("effective").get("main").asString())
                .isEqualTo("FULL");

        dsl.clear();
        assertThat(json(call("GET", "/api/me/navigation", token, null))
                        .get("emptyReason")
                        .asString())
                .isEqualTo("NOT_CONFIGURED");
        assertThat(json(call("GET", "/api/me/permissions/schemas", token, null))
                        .get("items")
                        .size())
                .isZero();
        assertThat(json(call("GET", "/api/admin/roles/" + r1 + "/permissions/schemas", admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("DSL_NOT_APPLIED");
    }

    @Test
    void clearsSettingsNotInDsl() {
        long r = role();
        jdbc.sql("INSERT INTO permission_settings (role_id, schema_name, table_name, column_name, main_permission,"
                        + " updated_at) VALUES (?, 'OLD', '', '', 'FULL', CURRENT_TIMESTAMP)")
                .param(r)
                .update();
        JsonNode schemas = json(call("GET", "/api/admin/roles/" + r + "/permissions/schemas", admin, null));
        JsonNode old = schemas.get("items").get(schemas.get("items").size() - 1);
        assertThat(old.get("schemaName").asString()).isEqualTo("OLD");
        assertThat(old.get("inCurrentDsl").asBoolean()).isFalse();
        assertThat(old.get("effective").get("main").asString()).isEqualTo("NONE");
        Map<String, Object> sales = scope("sales", null);
        assertThat(fieldErrors(call(
                        "POST",
                        "/api/admin/roles/" + r + "/permissions/clear",
                        admin,
                        Map.of("targets", List.of(sales)))))
                .isEqualTo("[{\"field\":\"targets[0]\",\"reason\":\"INVALID_VALUE\"}]");
        Map<String, Object> oldTarget = scope("OLD", null);
        Map<String, Object> old2 = scope("OLD2", null);
        assertThat(call(
                                "POST",
                                "/api/admin/roles/" + r + "/permissions/clear",
                                admin,
                                Map.of("targets", List.of(oldTarget, old2)))
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(call(
                                "POST",
                                "/api/admin/roles/" + r + "/permissions/clear",
                                admin,
                                Map.of("targets", List.of(oldTarget))))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NO_CHANGE");
    }
}
