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
class ErrorResponsesIT {

    @LocalServerPort
    int port;

    HttpTestClient http;
    final JsonMapper mapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
    }

    private JsonNode json(HttpResponse<String> response) {
        return mapper.readTree(response.body());
    }

    /** 誤りの応答の状態コードと code の両方を確かめる。 */
    private void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(json(response).get("code").asString()).isEqualTo(code);
    }

    @Test
    void unauthenticatedApiIsProblem401() {
        HttpResponse<String> response = http.get("/api/me/preferences?x=1");
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-store");
        assertThat(response.headers().firstValue("Content-Language")).isEmpty();
        JsonNode body = json(response);
        assertThat(body.propertyNames())
                .containsExactly("type", "title", "status", "detail", "instance", "code", "traceId");
        assertThat(body.get("type").asString())
                .isEqualTo("http://localhost:" + port + "/api/problems/authentication-required");
        assertThat(body.get("status").asInt()).isEqualTo(401);
        assertThat(body.get("code").asString()).isEqualTo("AUTHENTICATION_REQUIRED");
        assertThat(body.get("instance").asString()).isEqualTo("/api/me/preferences");
        assertThat(body.get("traceId").asString()).matches("[0-9a-f]{32}");
        assertThat(body.get("title").asString()).isEqualTo("ログインが必要です");
    }

    @Test
    void titleFollowsAcceptLanguage() {
        HttpResponse<String> response = http.get("/api/me/preferences", Map.of("Accept-Language", "en"));
        assertProblem(response, 401, "AUTHENTICATION_REQUIRED");
        assertThat(json(response).get("title").asString()).isEqualTo("Authentication required");
    }

    @Test
    void accessLevelsForAnonymousRequests() {
        assertProblem(http.get("/api/me/navigation"), 401, "AUTHENTICATION_REQUIRED");
        assertProblem(http.get("/api/admin/users"), 401, "AUTHENTICATION_REQUIRED");
        assertProblem(http.get("/api/registration/verify"), 401, "AUTHENTICATION_REQUIRED");
        assertProblem(
                http.send("PUT", "/api/appearance", "{}", Map.of("Content-Type", "application/json")),
                401,
                "AUTHENTICATION_REQUIRED");
        assertProblem(http.get("/api/no-such-api"), 401, "AUTHENTICATION_REQUIRED");
        assertProblem(http.get("/api/Admin/check"), 401, "AUTHENTICATION_REQUIRED");
        assertThat(http.get("/actuator/health").statusCode()).isEqualTo(200);
        assertThat(http.get("/").statusCode()).isEqualTo(200);
    }

    @Test
    void unauthenticatedLargeBodyIs401NotPayloadTooLarge() {
        HttpResponse<String> response = http.send(
                "PUT", "/api/me/preferences", "x".repeat(2_000_000), Map.of("Content-Type", "application/json"));
        assertProblem(response, 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void actuatorUnknownIs404Problem() {
        HttpResponse<String> response = http.get("/actuator/env");
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(json(response).get("code").asString()).isEqualTo("NOT_FOUND");
    }

    @Test
    void nonNormalizedPathsAreRejectedFirst() {
        for (String path :
                new String[] {"/api/admin/..;/secret", "/api/admin/./check", "/api//admin/check", "/api/admin;x/check"
                }) {
            HttpResponse<String> response = http.get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(400);
            JsonNode body = json(response);
            assertThat(body.get("code").asString()).as(path).isEqualTo("REQUEST_REJECTED");
            assertThat(body.get("type").asString()).endsWith("/api/problems/request-rejected");
            assertThat(body.has("traceId")).as(path).isTrue();
            assertThat(response.headers().firstValue("Content-Security-Policy"))
                    .hasValueSatisfying(v -> assertThat(v).contains("frame-ancestors 'none'"));
            assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
            assertThat(response.headers().firstValue("X-Frame-Options")).hasValue("DENY");
            assertThat(response.headers().firstValue("Referrer-Policy")).hasValue("same-origin");
            assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-store");
        }
    }

    @Test
    void errorPathDirectlyIs500Problem() {
        for (String method : new String[] {"GET", "POST", "PUT", "PATCH", "DELETE"}) {
            HttpResponse<String> response = http.send(method, "/error", null, Map.of());
            assertThat(response.statusCode()).as(method).isEqualTo(500);
            assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
            assertThat(json(response).get("code").asString()).isEqualTo("INTERNAL_ERROR");
        }
    }

    @Test
    void sessionCookieIsNeverCreated() {
        assertThat(http.get("/api/me/preferences").headers().firstValue("Set-Cookie"))
                .isEmpty();
        assertThat(http.get("/login").headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(http.get("/login").body()).contains("test index");
    }
}
