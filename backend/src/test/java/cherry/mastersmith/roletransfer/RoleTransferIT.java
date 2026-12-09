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
package cherry.mastersmith.roletransfer;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.TestDsl;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class RoleTransferIT extends ApiTestBase {

    @Autowired
    TestDsl dsl;

    String admin;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM permission_settings").update();
        jdbc.sql("DELETE FROM work_role_selections").update();
        jdbc.sql("DELETE FROM user_role_assignments").update();
        jdbc.sql("DELETE FROM group_role_assignments").update();
        jdbc.sql("DELETE FROM roles").update();
        dsl.apply(TestDsl.sample());
        admin = loginNew("transfer", true);
    }

    @AfterEach
    void tearDown() {
        dsl.clear();
    }

    private HttpResponse<String> yaml(String path, String body, String fingerprint) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + admin);
        headers.put("Content-Type", "application/yaml");
        if (fingerprint != null) {
            headers.put("X-Role-Transfer-Fingerprint", fingerprint);
        }
        return http.send("POST", path, body, headers);
    }

    @Test
    void exportCheckAndApply() {
        long r1 = json(call("POST", "/api/admin/roles", admin, Map.of("name", "営業")))
                .get("roleId")
                .asLong();
        call("POST", "/api/admin/roles", admin, Map.of("name", "true"));
        Map<String, Object> scope = new HashMap<>();
        scope.put("schemaName", "sales");
        scope.put("tableName", null);
        Map<String, Object> e = new HashMap<>();
        e.put("schemaName", "sales");
        e.put("tableName", null);
        e.put("columnName", null);
        e.put("main", "READ");
        e.put("create", false);
        call("PUT", "/api/admin/roles/" + r1 + "/permissions", admin, Map.of("scope", scope, "entries", List.of(e)));

        HttpResponse<String> exported = call("GET", "/api/admin/role-transfer/export", admin, null);
        assertThat(exported.headers().firstValue("Content-Disposition"))
                .hasValue("attachment; filename=\"role-permissions.yaml\"");
        assertThat(exported.body())
                .isEqualTo("version: 1\nroles:\n  営業:\n    schemas:\n      sales:\n"
                        + "        main: READ\n        create: false\n  \"true\": {}\n");

        JsonNode same = json(yaml("/api/admin/role-transfer/check", exported.body(), null));
        assertThat(same.get("roles").get(0).get("action").asString()).isEqualTo("REPLACE");
        assertThat(same.get("untouchedRoles").size()).isZero();
        HttpResponse<String> noChange = yaml(
                "/api/admin/role-transfer/apply",
                exported.body(),
                same.get("fingerprint").asString());
        assertThat(json(noChange).get("code").asString()).isEqualTo("ROLE_NO_CHANGE");

        String file = "version: 1\nroles:\n  営業:\n    schemas:\n      sales:\n        main: FULL\n        tables:\n"
                + "          dept_mst: {main: READ}\n  \" 新規 \":\n    schemas:\n      OLD: {main: READ}\n";
        JsonNode check = json(yaml("/api/admin/role-transfer/check", file, null));
        JsonNode created = check.get("roles").get(1);
        assertThat(created.get("name").asString()).isEqualTo("新規");
        assertThat(created.get("action").asString()).isEqualTo("CREATE");
        assertThat(created.get("notInDsl").asInt()).isEqualTo(1);
        JsonNode replaced = check.get("roles").get(0);
        assertThat(replaced.get("roleId").asLong()).isEqualTo(r1);
        assertThat(replaced.get("added").asInt()).isEqualTo(1);
        assertThat(replaced.get("changed").asInt()).isEqualTo(1);
        assertThat(check.get("untouchedRoles").toString()).isEqualTo("[\"true\"]");

        HttpResponse<String> applied = yaml(
                "/api/admin/role-transfer/apply", file, check.get("fingerprint").asString());
        assertThat(applied.statusCode()).isEqualTo(200);
        assertThat(applied.body()).isEqualTo("{\"created\":1,\"replaced\":1}");
        HttpResponse<String> stale = yaml(
                "/api/admin/role-transfer/apply", file, check.get("fingerprint").asString());
        assertThat(json(stale).get("code").asString()).isEqualTo("ROLE_TRANSFER_STALE");
        Map<String, Object> audit = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'ROLE_TRANSFER_APPLIED'"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .query()
                .singleRow();
        assertThat(audit.get("FAILURE_REASON")).isEqualTo("ROLE_TRANSFER_STALE");
        assertThat((String) audit.get("DETAIL")).contains("fileSha256");
    }

    /** 確かめの後に DSL を適用し直すと、中身が同じでも指紋が変わる（ROLE-095 AC3）。 */
    @Test
    void reapplyingSameDslMakesFingerprintStale() {
        String file = "version: 1\nroles:\n  新しい:\n    schemas:\n      sales: {main: READ}\n";
        JsonNode check = json(yaml("/api/admin/role-transfer/check", file, null));
        dsl.apply(TestDsl.sample());
        HttpResponse<String> stale = yaml(
                "/api/admin/role-transfer/apply", file, check.get("fingerprint").asString());
        assertThat(stale.statusCode()).isEqualTo(409);
        assertThat(json(stale).get("code").asString()).isEqualTo("ROLE_TRANSFER_STALE");
    }

    @Test
    void rejectsBadRequests() {
        assertThat(fieldErrors(yaml("/api/admin/role-transfer/apply", "version: 1\nroles: {}\n", null)))
                .isEqualTo("[{\"field\":\"X-Role-Transfer-Fingerprint\",\"reason\":\"REQUIRED\"}]");
        assertThat(fieldErrors(yaml("/api/admin/role-transfer/apply", "version: 1\nroles: {}\n", "A".repeat(64))))
                .isEqualTo("[{\"field\":\"X-Role-Transfer-Fingerprint\",\"reason\":\"INVALID_VALUE\"}]");
        HttpResponse<String> invalid = yaml("/api/admin/role-transfer/check", "version: 2\nroles: {}\n", null);
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(json(invalid).get("code").asString()).isEqualTo("ROLE_TRANSFER_INVALID");
        assertThat(json(invalid).get("errors").get(0).get("reason").asString()).isEqualTo("UNSUPPORTED_VERSION");
        assertThat(http.send(
                                "POST",
                                "/api/admin/role-transfer/check",
                                "{}",
                                Map.of("Authorization", "Bearer " + admin, "Content-Type", "application/json"))
                        .statusCode())
                .isEqualTo(415);
        assertThat(yaml("/api/admin/role-transfer/check", "x".repeat(5_242_881), null)
                        .statusCode())
                .isEqualTo(413);
        dsl.clear();
        assertThat(json(yaml("/api/admin/role-transfer/check", "version: 1\nroles: {}\n", null))
                        .get("code")
                        .asString())
                .isEqualTo("DSL_NOT_APPLIED");
    }
}
