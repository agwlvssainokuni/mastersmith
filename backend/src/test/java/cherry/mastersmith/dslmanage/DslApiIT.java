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
package cherry.mastersmith.dslmanage;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.WebIntegrationTest;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

@WebIntegrationTest
class DslApiIT extends ApiTestBase {

    @Autowired
    DslStartupLoader startupLoader;

    String admin;

    static String sample() {
        try (InputStream in = DslApiIT.class.getResourceAsStream("/cherry/mastersmith/dsl/valid-sample.yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM dsl_previews").update();
        jdbc.sql("DELETE FROM dsl_applied_revisions").update();
        startupLoader.reload();
        admin = loginNew("dsladmin", true);
    }

    private HttpResponse<String> submit(String yaml, String source, Map<String, String> extra) {
        Map<String, String> headers = new HashMap<>(extra);
        headers.put("Authorization", "Bearer " + admin);
        headers.put("Content-Type", "application/yaml");
        return http.send("POST", "/api/admin/dsl/preview?source=" + source, yaml, headers);
    }

    private long audits(String type) {
        return jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE event_type = ?")
                .param(type)
                .query(Long.class)
                .single();
    }

    @Test
    void submitPreviewApplyAndHistory() {
        assertThat(json(call("GET", "/api/admin/dsl/status", admin, null)).toString())
                .isEqualTo("{\"applied\":null,\"preview\":null,\"appliedUnreadable\":false,\"prunedMenuItems\":0}");
        long submitted = audits("DSL_SUBMITTED");
        HttpResponse<String> r = submit(sample(), "PASTE", Map.of());
        assertThat(r.statusCode()).isEqualTo(201);
        JsonNode preview = json(r);
        String previewId = preview.get("previewId").asString();
        assertThat(preview.get("source").asString()).isEqualTo("PASTE");
        assertThat(preview.get("summary").get("tableCount").asInt()).isEqualTo(2);
        assertThat(preview.get("summary").get("viewCount").asInt()).isEqualTo(1);
        assertThat(preview.get("summary").get("missingDisplayNames").toString())
                .contains("schemas.sales.tables.emp_mst.columns.joined_on.label");
        assertThat(preview.get("diff").get("appliedExists").asBoolean()).isFalse();
        assertThat(preview.get("warnings").toString()).contains("TARGET_UNCONFIGURED");
        assertThat(audits("DSL_SUBMITTED")).isEqualTo(submitted + 1);
        JsonNode status = json(call("GET", "/api/admin/dsl/status", admin, null));
        assertThat(status.get("preview").get("previewId").asString()).isEqualTo(previewId);
        assertThat(status.get("preview").get("by").get("email").asString()).endsWith("@example.com");

        assertThat(call("GET", "/api/admin/dsl/preview", admin, null).statusCode())
                .isEqualTo(200);
        HttpResponse<String> download = call("GET", "/api/admin/dsl/preview/download", admin, null);
        assertThat(download.body()).isEqualTo(sample());
        assertThat(download.headers().firstValue("Content-Disposition"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("attachment; filename=\"dsl-preview-"));

        HttpResponse<String> applied = call("POST", "/api/admin/dsl/apply", admin, Map.of("previewId", previewId));
        assertThat(applied.statusCode()).isEqualTo(200);
        assertThat(json(applied).get("preview").isNull()).isTrue();
        assertThat(json(applied).get("applied").get("dslHash").asString())
                .isEqualTo(preview.get("dslHash").asString());
        assertThat(audits("DSL_APPLIED")).isGreaterThanOrEqualTo(1);
        HttpResponse<String> again = call("POST", "/api/admin/dsl/apply", admin, Map.of("previewId", previewId));
        assertThat(json(again).get("code").asString()).isEqualTo("DSL_PREVIEW_CHANGED");
        JsonNode history = json(call("GET", "/api/admin/dsl/history", admin, null));
        assertThat(history.size()).isEqualTo(1);
        assertThat(history.get(0).get("current").asBoolean()).isTrue();
        String revisionId = history.get(0).get("revisionId").asString();
        assertThat(call("GET", "/api/admin/dsl/applied/download", admin, null).body())
                .isEqualTo(sample());

        HttpResponse<String> restored = call("POST", "/api/admin/dsl/history/" + revisionId + "/restore", admin, null);
        assertThat(restored.statusCode()).isEqualTo(201);
        assertThat(json(restored).get("source").asString()).isEqualTo("RESTORE");
        assertThat(json(restored)
                        .get("diff")
                        .get("schemas")
                        .get(0)
                        .get("change")
                        .asString())
                .isEqualTo("UNCHANGED");
        assertThat(call("POST", "/api/admin/dsl/history/" + java.util.UUID.randomUUID() + "/restore", admin, null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("POST", "/api/admin/dsl/history/abc/restore", admin, null)
                        .statusCode())
                .isEqualTo(400);

        assertThat(call("DELETE", "/api/admin/dsl/preview", admin, null).statusCode())
                .isEqualTo(204);
        assertThat(call("DELETE", "/api/admin/dsl/preview", admin, null).statusCode())
                .isEqualTo(404);
        assertThat(call("GET", "/api/admin/dsl/preview", admin, null).statusCode())
                .isEqualTo(404);
    }

    @Test
    void invalidSubmissionIsRejectedWithErrors() {
        long rejected = audits("DSL_SUBMISSION_REJECTED");
        String bad = sample().replace("primaryKey: [dept_code]", "primaryKey: [no_such]")
                .replace("table: { schema: sales, name: emp_view }", "table: { schema: sales, name: nothing }");
        HttpResponse<String> r = submit(bad, "UPLOAD", Map.of("Accept-Language", "en"));
        assertThat(r.statusCode()).isEqualTo(422);
        JsonNode body = json(r);
        assertThat(body.get("code").asString()).isEqualTo("DSL_INVALID");
        assertThat(body.get("total").asInt()).isEqualTo(2);
        assertThat(body.get("errors").get(0).get("kind").asString()).isEqualTo("SEMANTIC");
        assertThat(body.get("errors").get(0).get("message").asString()).startsWith("The menu refers");
        assertThat(audits("DSL_SUBMISSION_REJECTED")).isEqualTo(rejected + 1);
        String kind = jdbc.sql("SELECT rejection_kind FROM audit_events WHERE event_type = 'DSL_SUBMISSION_REJECTED'"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .query(String.class)
                .single();
        assertThat(kind).isEqualTo("SEMANTIC");
        assertThat(json(call("GET", "/api/admin/dsl/status", admin, null))
                        .get("preview")
                        .isNull())
                .isTrue();
        HttpResponse<String> text = http.send(
                "POST",
                "/api/admin/dsl/preview?source=PASTE",
                "x",
                Map.of("Authorization", "Bearer " + admin, "Content-Type", "text/plain"));
        assertThat(text.statusCode()).isEqualTo(415);
        assertThat(submit(sample(), "RESTORE", Map.of()).statusCode()).isEqualTo(400);
        assertThat(json(submit("", "PASTE", Map.of()))
                        .get("errors")
                        .get(0)
                        .get("message")
                        .asString())
                .startsWith("書式の版（version）がありません");
    }

    @Test
    void sizeLimitAndApplyValidation() {
        long rejected = audits("DSL_SUBMISSION_REJECTED");
        HttpResponse<String> big = submit("#".repeat(10_485_761), "UPLOAD", Map.of());
        assertThat(big.statusCode()).isEqualTo(413);
        assertThat(json(big).get("code").asString()).isEqualTo("DSL_TOO_LARGE");
        assertThat(audits("DSL_SUBMISSION_REJECTED")).isEqualTo(rejected + 1);
        Map<String, Object> row = jdbc.sql("SELECT * FROM audit_events WHERE event_type = 'DSL_SUBMISSION_REJECTED'"
                        + " ORDER BY audit_event_id DESC FETCH FIRST 1 ROWS ONLY")
                .query()
                .singleRow();
        assertThat(row.get("REJECTION_KIND")).isEqualTo("SIZE_LIMIT");
        assertThat(row.get("DSL_SOURCE")).isEqualTo("UPLOAD");
        assertThat(row.get("DSL_HASH")).isNull();
        assertThat(call("POST", "/api/admin/dsl/apply", admin, Map.of("previewId", "abc"))
                        .statusCode())
                .isEqualTo(400);
        assertThat(call("POST", "/api/admin/dsl/apply", admin, "{\"previewId\":")
                        .statusCode())
                .isEqualTo(400);
        assertThat(call("POST", "/api/admin/dsl/preview/generate", admin, null).statusCode())
                .isEqualTo(503);
        assertThat(json(call("POST", "/api/admin/dsl/preview/generate", admin, null))
                        .get("code")
                        .asString())
                .isEqualTo("TARGET_DB_UNCONFIGURED");
    }

    @Test
    void historyIsLimitedAndUnreadableAppliedIsReported() {
        jdbc.sql("INSERT INTO dsl_applied_revisions (revision_id, yaml_bytes, dsl_hash, source, applied_by_user_id,"
                        + " applied_at) VALUES (CAST(? AS UUID), ?, ?, 'UPLOAD', 1, CURRENT_TIMESTAMP)")
                .params(
                        java.util.UUID.randomUUID().toString(),
                        "version: 1\n".getBytes(StandardCharsets.UTF_8),
                        "a".repeat(64))
                .update();
        startupLoader.reload();
        JsonNode status = json(call("GET", "/api/admin/dsl/status", admin, null));
        assertThat(status.get("appliedUnreadable").asBoolean()).isTrue();
        assertThat(status.get("applied").isNull()).isFalse();
        assertThat(call("GET", "/api/admin/dsl/applied/download", admin, null).statusCode())
                .isEqualTo(200);
    }

    @Test
    void schemaIsPublishedAsStaticFile() {
        HttpResponse<String> r = http.get("/dsl/dsl-schema-v2.json");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/json"));
        assertThat(r.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(json(r).get("$schema").asString()).isEqualTo("https://json-schema.org/draft/2020-12/schema");
    }
}
