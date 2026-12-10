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
package cherry.mastersmith.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.WebIntegrationTest;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 本文の上限（長さの無い本文）と、共通の誤りの応答（PLT-005・SEC-014・ERR）。 */
@WebIntegrationTest
class RequestEdgesIT extends ApiTestBase {

    private HttpResponse<String> chunked(String path, String token, byte[] body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(http.baseUrl() + path))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body)))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** 誤りの応答の状態コードと code の両方を確かめる。 */
    private void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(json(response).get("code").asString()).isEqualTo(code);
    }

    @Test
    void chunkedBodiesAreCountedAgainstTheLimit() throws Exception {
        String token = loginNew("chunk", false);
        String big = "{\"currentPassword\":\"" + "x".repeat(1_100_000) + "\"}";
        HttpResponse<String> tooLarge = chunked("/api/me/password", token, big.getBytes(StandardCharsets.UTF_8));
        assertProblem(tooLarge, 413, "PAYLOAD_TOO_LARGE");
        // 上限の内なら本文が読まれ、入力の検証（必須の欠け）で 400 になる
        HttpResponse<String> small = chunked("/api/me/password", token, "{}".getBytes(StandardCharsets.UTF_8));
        assertProblem(small, 400, "VALIDATION_FAILED");
    }

    @Test
    void commonErrorResponses() {
        String token = loginNew("edges", true);
        assertProblem(call("DELETE", "/api/me/preferences", token, null), 405, "METHOD_NOT_ALLOWED");
        assertProblem(
                http.send(
                        "PUT",
                        "/api/me/preferences",
                        "x",
                        Map.of("Authorization", "Bearer " + token, "Content-Type", "text/plain")),
                415,
                "UNSUPPORTED_MEDIA_TYPE");
        assertProblem(call("PUT", "/api/me/preferences", token, "{\"x\":"), 400, "MALFORMED_REQUEST");
        assertProblem(call("GET", "/api/admin/users?page=x", token, null), 400, "VALIDATION_FAILED");
        assertProblem(call("GET", "/api/admin/users/abc/roles", token, null), 400, "VALIDATION_FAILED");
        assertProblem(call("GET", "/api/no-such", token, null), 404, "NOT_FOUND");
        assertProblem(http.get("/api/problems/no-such"), 404, "NOT_FOUND");
        HttpResponse<String> described = http.get("/api/problems/validation-failed?lang=en");
        assertThat(described.statusCode()).isEqualTo(200);
        assertThat(json(described).get("code").asString()).isEqualTo("VALIDATION_FAILED");
    }
}
