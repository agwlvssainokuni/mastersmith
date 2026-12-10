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
package cherry.mastersmith.platform;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.HttpTestClient;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

@WebIntegrationTest
class PlatformRoutingIT {

    @LocalServerPort
    int port;

    HttpTestClient http;

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
    }

    @Test
    void healthReturnsStatusOnly() {
        HttpResponse<String> response = http.get("/actuator/health");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
        assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-store");
    }

    @Test
    void actuatorEndpointsOtherThanHealthAreNotPublished() {
        // ヘルスチェックの部品ごとの道（/actuator/health/<部品>）も、ほかの道と同じ 404 NOT_FOUND（PLT-051・ERR-001）
        for (String path : new String[] {
            "/actuator", "/actuator/info", "/actuator/env", "/actuator/health/db", "/actuator/health/diskSpace"
        }) {
            HttpResponse<String> response = http.get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(404);
            assertThat(response.body()).as(path).contains("\"code\":\"NOT_FOUND\"");
            assertThat(response.headers().allValues("Cache-Control")).as(path).containsExactly("no-store");
        }
    }

    @Test
    void screenUrlsReturnIndexHtml() {
        HttpResponse<String> root = http.get("/");
        assertThat(root.statusCode()).isEqualTo(200);
        assertThat(root.body()).contains("test index");
        assertThat(root.headers().allValues("Cache-Control")).containsExactly("no-cache");

        for (String path : new String[] {"/admin/users", "/login", "/apix", "/apis", "/no-such-screen"}) {
            HttpResponse<String> response = http.get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(response.body()).as(path).isEqualTo(root.body());
            assertThat(response.headers().allValues("Cache-Control")).as(path).containsExactly("no-cache");
        }
    }

    @Test
    void assetsAreServedWithImmutableCache() {
        HttpResponse<String> response = http.get("/assets/app-test1234.js");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("test asset");
        assertThat(response.headers().allValues("Cache-Control"))
                .containsExactly("public, max-age=31536000, immutable");
    }

    @Test
    void securityHeadersAreOnEveryResponse() {
        for (String path : new String[] {"/", "/actuator/health", "/assets/app-test1234.js"}) {
            HttpResponse<String> response = http.get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Security-Policy"))
                    .as(path)
                    .hasValueSatisfying(v -> assertThat(v).contains("frame-ancestors 'none'"));
            assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
            assertThat(response.headers().firstValue("X-Frame-Options")).hasValue("DENY");
            assertThat(response.headers().firstValue("Referrer-Policy")).hasValue("same-origin");
            assertThat(response.headers().firstValue("Strict-Transport-Security"))
                    .isEmpty();
            assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        }
    }

    @Test
    void noCorsHeadersForOtherOrigins() {
        HttpResponse<String> response = http.send(
                "OPTIONS",
                "/api/me/preferences",
                null,
                java.util.Map.of("Origin", "https://other.example.com", "Access-Control-Request-Method", "GET"));
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }
}
