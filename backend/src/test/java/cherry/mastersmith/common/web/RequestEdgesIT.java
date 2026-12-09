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

    @Test
    void chunkedBodiesAreCountedAgainstTheLimit() throws Exception {
        String token = loginNew("chunk", false);
        String big = "{\"currentPassword\":\"" + "x".repeat(1_100_000) + "\"}";
        HttpResponse<String> tooLarge = chunked("/api/me/password", token, big.getBytes(StandardCharsets.UTF_8));
        assertThat(tooLarge.statusCode()).isEqualTo(413);
        HttpResponse<String> small = chunked("/api/me/password", token, "{}".getBytes(StandardCharsets.UTF_8));
        assertThat(small.statusCode()).isEqualTo(400);
    }

    @Test
    void commonErrorResponses() {
        String token = loginNew("edges", true);
        assertThat(json(call("DELETE", "/api/me/preferences", token, null))
                        .get("code")
                        .asString())
                .isEqualTo("METHOD_NOT_ALLOWED");
        assertThat(json(http.send(
                                "PUT",
                                "/api/me/preferences",
                                "x",
                                Map.of("Authorization", "Bearer " + token, "Content-Type", "text/plain")))
                        .get("code")
                        .asString())
                .isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        assertThat(json(call("PUT", "/api/me/preferences", token, "{\"x\":"))
                        .get("code")
                        .asString())
                .isEqualTo("MALFORMED_REQUEST");
        assertThat(call("GET", "/api/admin/users?page=x", token, null).statusCode())
                .isEqualTo(400);
        assertThat(call("GET", "/api/admin/users/abc/roles", token, null).statusCode())
                .isEqualTo(400);
        assertThat(call("GET", "/api/no-such", token, null).statusCode()).isEqualTo(404);
        assertThat(http.get("/api/problems/no-such").statusCode()).isEqualTo(404);
        assertThat(http.get("/api/problems/validation-failed?lang=en").statusCode())
                .isEqualTo(200);
    }
}
