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
package cherry.mastersmith.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.HttpTestClient;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebIntegrationTest
class ProblemsApiIT {

    @LocalServerPort
    int port;

    HttpTestClient http;
    final JsonMapper mapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
    }

    @Test
    void allSixtyThreeProblemTypesAreDescribed() {
        assertThat(ProblemCodes.all()).hasSize(63);
        for (ProblemType type : ProblemCodes.all()) {
            HttpResponse<String> response = http.get("/api/problems/" + type.slug());
            assertThat(response.statusCode()).as(type.code()).isEqualTo(200);
            JsonNode body = mapper.readTree(response.body());
            assertThat(body.get("code").asString()).isEqualTo(type.code());
            assertThat(body.get("status").asInt()).isEqualTo(type.status());
        }
    }

    @Test
    void returnsJsonByDefault() {
        HttpResponse<String> response = http.get("/api/problems/validation-failed");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/json"));
        assertThat(response.headers().firstValue("Content-Language")).hasValue("ja");
        JsonNode body = mapper.readTree(response.body());
        assertThat(body.propertyNames())
                .containsExactly("code", "status", "title", "description", "resolution", "language");
        assertThat(body.get("status").asInt()).isEqualTo(400);
        assertThat(body.get("language").asString()).isEqualTo("ja");
        assertThat(body.get("title").asString()).isEqualTo("入力の検証に失敗しました");
    }

    @Test
    void returnsHtmlWhenRequested() {
        HttpResponse<String> response = http.get("/api/problems/validation-failed", Map.of("Accept", "text/html"));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.body()).contains("<html lang=\"ja\">").contains("<dt>コード</dt><dd>VALIDATION_FAILED</dd>");
        assertThat(response.body()).doesNotContain("<script").doesNotContain("<style");
    }

    @Test
    void negotiatesByQuality() {
        assertThat(http.get("/api/problems/validation-failed", Map.of("Accept", "text/html;q=0.5, application/json"))
                        .headers()
                        .firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/json"));
        assertThat(http.get("/api/problems/validation-failed", Map.of("Accept", "*/*"))
                        .headers()
                        .firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/json"));
        assertThat(http.get("/api/problems/validation-failed", Map.of("Accept", "image/png, text/*;q=0.2"))
                        .headers()
                        .firstValue("Content-Type"))
                .hasValue("text/html;charset=UTF-8");
    }

    @Test
    void usesEnglishWhenRequested() {
        HttpResponse<String> response = http.get("/api/problems/validation-failed", Map.of("Accept-Language", "en"));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(response.body()).get("title").asString()).isEqualTo("Validation failed");
        assertThat(response.headers().firstValue("Content-Language")).hasValue("en");
    }

    @Test
    void unknownSlugIsNotFound() {
        HttpResponse<String> response = http.get("/api/problems/no-such-problem");
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(mapper.readTree(response.body()).get("code").asString()).isEqualTo("NOT_FOUND");
    }
}
