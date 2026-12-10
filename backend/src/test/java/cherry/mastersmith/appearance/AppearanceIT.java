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
package cherry.mastersmith.appearance;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.WebIntegrationTest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

class AppearanceIT {

    @Nested
    @WebIntegrationTest
    class Defaults extends ApiTestBase {
        @Test
        void returnsDefaultsWithoutAuthentication() {
            HttpResponse<String> r = http.get("/api/appearance");
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.body()).isEqualTo("{\"brandColor\":\"blue\",\"fontFamily\":\"sans\"}");
            assertThat(r.headers().firstValue("Cache-Control")).hasValue("no-store");
            HttpResponse<String> put = call("PUT", "/api/appearance", null, Map.of());
            assertThat(put.statusCode()).isEqualTo(401);
            assertThat(json(put).get("code").asString()).isEqualTo("AUTHENTICATION_REQUIRED");
            HttpResponse<String> badToken = http.get("/api/appearance", Map.of("Authorization", "Bearer abc"));
            assertThat(badToken.statusCode()).isEqualTo(401);
            assertThat(json(badToken).get("code").asString()).isEqualTo("AUTHENTICATION_REQUIRED");
        }
    }

    @Nested
    @WebIntegrationTest
    @TestPropertySource(
            properties = {"mastersmith.appearance.brand-color=green", "mastersmith.appearance.font-family=serif"})
    class Configured extends ApiTestBase {
        @Test
        void returnsConfigured() {
            HttpResponse<String> r = http.get("/api/appearance");
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.body()).isEqualTo("{\"brandColor\":\"green\",\"fontFamily\":\"serif\"}");
        }
    }

    @Test
    void invalidFallsBack() {
        assertThat(AppearanceConfig.pick("x", "pink", AppearanceConfig.BRAND_COLORS, "blue"))
                .isEqualTo("blue");
        assertThat(AppearanceConfig.pick("x", "Green", AppearanceConfig.BRAND_COLORS, "blue"))
                .isEqualTo("blue");
    }
}
