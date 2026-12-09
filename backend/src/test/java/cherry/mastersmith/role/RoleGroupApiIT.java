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
package cherry.mastersmith.role;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class RoleGroupApiIT extends ApiTestBase {

    String admin;

    @BeforeEach
    void setUp() {
        admin = loginNew("roleadmin", true);
    }

    private String unique(String prefix) {
        return prefix + UUID.randomUUID().toString().substring(0, 6);
    }

    private long createRole(String name) {
        HttpResponse<String> r = call("POST", "/api/admin/roles", admin, Map.of("name", name));
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
        return json(r).get("roleId").asLong();
    }

    private long createGroup(String name) {
        HttpResponse<String> r = call("POST", "/api/admin/groups", admin, Map.of("name", name));
        assertThat(r.statusCode()).isEqualTo(201);
        return json(r).get("groupId").asLong();
    }

    private Map<String, Object> lastAudit(String type) {
        return jdbc.sql(
                        "SELECT * FROM audit_events WHERE event_type = ? ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .param(type)
                .query()
                .singleRow();
    }

    @Test
    void createsRenamesAndDeletesRoles() {
        String base = unique("営業");
        HttpResponse<String> created = call(
                "POST",
                "/api/admin/roles",
                admin,
                Map.of("name", "  " + base + "　", "roleId", 999, "createdAt", "2000-01-01T00:00:00Z"));
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode role = json(created);
        long id = role.get("roleId").asLong();
        assertThat(id).isNotEqualTo(999);
        assertThat(role.get("name").asString()).isEqualTo(base);
        assertThat(role.get("createdAt").asString()).doesNotStartWith("2000");
        assertThat(lastAudit("ROLE_CREATED").get("DETAIL")).isEqualTo("{\"name\":\"" + base + "\"}");

        HttpResponse<String> dup = call("POST", "/api/admin/roles", admin, Map.of("name", base));
        assertThat(json(dup).get("code").asString()).isEqualTo("ROLE_NAME_DUPLICATE");
        assertThat(lastAudit("ROLE_CREATED").get("FAILURE_REASON")).isEqualTo("ROLE_NAME_DUPLICATE");

        assertThat(call("PUT", "/api/admin/roles/" + id, admin, Map.of("name", base + "部"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(lastAudit("ROLE_RENAMED").get("DETAIL"))
                .isEqualTo("{\"before\":\"" + base + "\",\"after\":\"" + base + "部\"}");
        assertThat(json(call("PUT", "/api/admin/roles/" + id, admin, Map.of("name", " " + base + "部 ")))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NO_CHANGE");
        assertThat(call("GET", "/api/admin/roles/0", admin, null).statusCode()).isEqualTo(404);
        assertThat(call("GET", "/api/admin/roles/abc", admin, null).statusCode())
                .isEqualTo(400);
        assertThat(json(call("POST", "/api/admin/roles", admin, "{\"name\":"))
                        .get("code")
                        .asString())
                .isEqualTo("MALFORMED_REQUEST");

        assertThat(call("DELETE", "/api/admin/roles/" + id, admin, null).statusCode())
                .isEqualTo(204);
        assertThat(call("DELETE", "/api/admin/roles/" + id, admin, null).statusCode())
                .isEqualTo(404);
        Map<String, Object> notFound = lastAudit("ROLE_DELETED");
        assertThat(notFound.get("FAILURE_REASON")).isEqualTo("ROLE_NOT_FOUND");
        assertThat(notFound.get("DETAIL")).isNull();
        assertThat(notFound.get("TARGET_ROLE_ID")).isEqualTo(id);
    }

    @Test
    void validatesNames() {
        Object[][] cases = {
            {"a".repeat(65), "TOO_LONG"},
            {"　", "REQUIRED"},
            {"​", "REQUIRED"},
            {"営業\n部", "INVALID_CHARACTER"},
        };
        for (Object[] c : cases) {
            HttpResponse<String> r = call("POST", "/api/admin/roles", admin, Map.of("name", c[0]));
            assertThat(fieldErrors(r)).isEqualTo("[{\"field\":\"name\",\"reason\":\"" + c[1] + "\"}]");
        }
        assertThat(call("POST", "/api/admin/roles", admin, Map.of("name", unique("a") + "​b"))
                        .statusCode())
                .isEqualTo(201);
        String sales = unique("Sales");
        createRole(sales);
        assertThat(json(call("POST", "/api/admin/roles", admin, Map.of("name", sales.toLowerCase())))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NAME_DUPLICATE");
    }

    @Test
    void groupsMembersAndDeletion() {
        long group = createGroup(unique("G"));
        String email = TestUsers.uniqueEmail("member");
        long user = users.create(email, false);
        users.setSuspended(user, true);
        long other = users.create(TestUsers.uniqueEmail("member2"), false);
        assertThat(call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", user))
                        .statusCode())
                .isEqualTo(204);
        assertThat(call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", other))
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", user)))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NO_CHANGE");
        assertThat(fieldErrors(call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of())))
                .isEqualTo("[{\"field\":\"userId\",\"reason\":\"REQUIRED\"}]");
        HttpResponse<String> missingUser =
                call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", 99999999));
        assertThat(json(missingUser).get("code").asString()).isEqualTo("USER_NOT_FOUND");
        assertThat(lastAudit("GROUP_MEMBER_ADDED").get("TARGET_USER_ID")).isEqualTo(99999999L);
        assertThat(json(call("POST", "/api/admin/groups/99999999/members", admin, Map.of("userId", 99999999)))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NOT_FOUND");
        JsonNode detail = json(call("GET", "/api/admin/groups/" + group, admin, null));
        assertThat(detail.get("members").get(0).get("userId").asLong()).isEqualTo(user);
        assertThat(detail.get("members").get(0).get("suspended").asBoolean()).isTrue();
        assertThat(detail.get("members").get(1).get("userId").asLong()).isEqualTo(other);

        long role = createRole(unique("R"));
        assertThat(call("POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of("groupId", group))
                        .statusCode())
                .isEqualTo(204);
        HttpResponse<String> inUse = call("DELETE", "/api/admin/groups/" + group, admin, null);
        assertThat(json(inUse).get("code").asString()).isEqualTo("GROUP_IN_USE");
        assertThat(json(inUse).get("members").asInt()).isEqualTo(2);
        assertThat(json(inUse).get("assignedRoles").asInt()).isEqualTo(1);
        assertThat(json(call("DELETE", "/api/admin/groups/" + group + "/members/" + 99999999, admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NO_CHANGE");
    }

    @Test
    void assignmentsAndSources() {
        long role = createRole(unique("R"));
        long group = createGroup(unique("G"));
        long u = users.create(TestUsers.uniqueEmail("u"), false);
        long v = users.create(TestUsers.uniqueEmail("v"), false);
        call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", u));
        call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", v));
        assertThat(call("POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of("userId", u))
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(call("POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of("userId", u)))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NO_CHANGE");
        assertThat(fieldErrors(call("POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of())))
                .isEqualTo("[{\"field\":\"userId\",\"reason\":\"REQUIRED\"}]");
        assertThat(fieldErrors(call(
                        "POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of("userId", 1, "groupId", 2))))
                .isEqualTo("[{\"field\":\"groupId\",\"reason\":\"INVALID_VALUE\"}]");
        call("POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of("groupId", group));
        JsonNode assignments = json(call("GET", "/api/admin/roles/" + role + "/assignments", admin, null));
        assertThat(assignments.get("users").size()).isEqualTo(2);
        assertThat(assignments.get("users").get(0).get("sources").toString())
                .isEqualTo(
                        "[{\"type\":\"DIRECT\",\"groupId\":null,\"name\":null},{\"type\":\"GROUP\",\"groupId\":" + group
                                + ",\"name\":\""
                                + json(call("GET", "/api/admin/groups/" + group, admin, null))
                                        .get("name")
                                        .asString()
                                + "\"}]");
        assertThat(assignments.get("groups").get(0).get("groupId").asLong()).isEqualTo(group);
        JsonNode rolesOfU = json(call("GET", "/api/admin/users/" + u + "/roles", admin, null));
        assertThat(rolesOfU.get(0).get("roleId").asLong()).isEqualTo(role);
        assertThat(json(call("GET", "/api/admin/users/99999999/roles", admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("USER_NOT_FOUND");
        assertThat(json(call("GET", "/api/admin/groups/" + group + "/roles", admin, null))
                        .get(0)
                        .get("roleId")
                        .asLong())
                .isEqualTo(role);
        JsonNode list = json(call("GET", "/api/admin/roles?page=000000001", admin, null));
        assertThat(list.get("size").asInt()).isEqualTo(20);
        HttpResponse<String> inUse = call("DELETE", "/api/admin/roles/" + role, admin, null);
        assertThat(json(inUse).get("assignedUsers").asInt()).isEqualTo(1);
        assertThat(json(inUse).get("assignedGroups").asInt()).isEqualTo(1);
        assertThat(call("DELETE", "/api/admin/roles/" + role + "/assignments/users/" + u, admin, null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(call("DELETE", "/api/admin/roles/" + role + "/assignments/groups/99999999", admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NO_CHANGE");
        assertThat(json(call("DELETE", "/api/admin/roles/99999999/assignments/groups/1", admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("ROLE_NOT_FOUND");
    }

    @Test
    void nonAdminCannotUseRoleApis() {
        String user = loginNew("plainrole", false);
        assertThat(call("GET", "/api/admin/roles", user, null).statusCode()).isEqualTo(403);
        assertThat(call("POST", "/api/admin/groups", user, Map.of("name", "x")).statusCode())
                .isEqualTo(403);
        assertThat(call("GET", "/api/admin/roles", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void groupLifecycle() {
        String name = unique("班");
        long group = createGroup(name);
        assertThat(call("GET", "/api/admin/groups?page=1", admin, null).statusCode())
                .isEqualTo(200);
        assertThat(json(call("POST", "/api/admin/groups", admin, Map.of("name", name)))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NAME_DUPLICATE");
        assertThat(call("PUT", "/api/admin/groups/" + group, admin, Map.of("name", name + "改"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(call("PUT", "/api/admin/groups/" + group, admin, Map.of("name", name + "改")))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NO_CHANGE");
        assertThat(fieldErrors(call("PUT", "/api/admin/groups/" + group, admin, Map.of("name", " "))))
                .contains("name");
        assertThat(json(call("PUT", "/api/admin/groups/99999999", admin, Map.of("name", unique("x"))))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NOT_FOUND");
        assertThat(call("GET", "/api/admin/groups/99999999", admin, null).statusCode())
                .isEqualTo(404);
        assertThat(call("GET", "/api/admin/groups/99999999/roles", admin, null).statusCode())
                .isEqualTo(404);
        long user = users.create(TestUsers.uniqueEmail("member"), false);
        call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", user));
        assertThat(call("DELETE", "/api/admin/groups/" + group + "/members/" + user, admin, null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(json(call("DELETE", "/api/admin/groups/" + group + "/members/" + user, admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NO_CHANGE");
        long role = createRole(unique("割当"));
        call("POST", "/api/admin/roles/" + role + "/assignments", admin, Map.of("groupId", group));
        assertThat(call("DELETE", "/api/admin/roles/" + role + "/assignments/groups/" + group, admin, null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(call("DELETE", "/api/admin/groups/" + group, admin, null).statusCode())
                .isEqualTo(204);
        assertThat(lastAudit("GROUP_DELETED").get("RESULT")).isEqualTo("SUCCESS");
        assertThat(json(call("DELETE", "/api/admin/groups/" + group, admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NOT_FOUND");
        assertThat(json(call("POST", "/api/admin/groups/" + group + "/members", admin, Map.of("userId", user)))
                        .get("code")
                        .asString())
                .isEqualTo("GROUP_NOT_FOUND");
        assertThat(call("GET", "/api/admin/groups?page=0", admin, null).statusCode())
                .isEqualTo(400);
        assertThat(call("GET", "/api/admin/roles?page=x", admin, null).statusCode())
                .isEqualTo(400);
    }
}
