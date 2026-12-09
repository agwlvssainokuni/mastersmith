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

import cherry.mastersmith.common.web.TraceIds;
import cherry.mastersmith.config.WebProperties;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class ProblemResponderTest {

    static ProblemResponder responder(String baseUrl) {
        return new ProblemResponder(
                new ProblemCatalog(ProblemCodes.all()),
                new WebProperties(baseUrl, false, null),
                new TraceIds(new StaticListableBeanFactory().getBeanProvider(io.micrometer.tracing.Tracer.class)),
                JsonMapper.builder().build());
    }

    static MockHttpServletRequest request(String scheme, String host, int port) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/api/x");
        r.setScheme(scheme);
        r.setServerName(host);
        r.setServerPort(port);
        return r;
    }

    @Test
    void baseUrls() {
        assertThat(responder(" https://example.com/app// ").baseUrl(request("http", "h", 8080)))
                .isEqualTo("https://example.com/app");
        assertThat(responder(null).baseUrl(request("http", "h", 80))).isEqualTo("http://h");
        assertThat(responder("").baseUrl(request("HTTPS", "h", 443))).isEqualTo("https://h");
        assertThat(responder(" ").baseUrl(request("https", "::1", 8443))).isEqualTo("https://[::1]:8443");
        assertThat(responder(null).baseUrl(request("http", "[::1]", -1))).isEqualTo("http://[::1]");
    }

    @Test
    void bodyKeepsReservedKeysAndLanguage() {
        MockHttpServletRequest r = request("http", "h", 8080);
        r.addHeader("Accept-Language", "en");
        Map<String, Object> body = responder(null)
                .body(
                        r,
                        ProblemCodes.VALIDATION_FAILED,
                        null,
                        Map.of("code", "OTHER", "fieldErrors", java.util.List.of()));
        assertThat(body.get("code")).isEqualTo("VALIDATION_FAILED");
        assertThat(body).containsKey("fieldErrors");
        assertThat(body.get("title")).isEqualTo("Validation failed");
        Map<String, Object> withDetail =
                responder(null).body(r, ProblemCodes.VALIDATION_FAILED, LocalizedText.of("詳しく", "In detail"), null);
        assertThat(withDetail.get("detail")).isEqualTo("In detail");
    }

    @Test
    void doesNothingOnCommittedResponse() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setCommitted(true);
        responder(null).write(request("http", "h", 8080), response, ProblemCodes.INTERNAL_ERROR);
        assertThat(response.getContentAsString()).isEmpty();
        MockHttpServletResponse fresh = new MockHttpServletResponse();
        responder(null).write(request("http", "h", 8080), fresh, ProblemCodes.INTERNAL_ERROR);
        assertThat(fresh.getStatus()).isEqualTo(500);
        assertThat(fresh.getContentType()).startsWith("application/problem+json");
    }
}
