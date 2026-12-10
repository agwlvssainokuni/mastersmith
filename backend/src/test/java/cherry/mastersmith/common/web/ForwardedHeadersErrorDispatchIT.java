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

import cherry.mastersmith.support.HttpTestClient;
import cherry.mastersmith.support.WebIntegrationTest;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** 転送元のヘッダーを信頼する設定では、{@code /error} に回ったエラー応答の {@code type} にも反映する（ERR-002・ERR-014・PLT-025）。 */
@WebIntegrationTest
@TestPropertySource(properties = "mastersmith.web.trust-forwarded-headers=true")
@Import(ForwardedHeadersErrorDispatchIT.SendErrorFilterConfig.class)
class ForwardedHeadersErrorDispatchIT {

    static final String SEND_ERROR_PATH = "/test-only/send-error";

    /** フィルターの段で 404 のエラーの転送（/error）を起こす、テストだけのフィルター。 */
    @TestConfiguration(proxyBeanMethods = false)
    static class SendErrorFilterConfig {

        @Bean
        FilterRegistrationBean<Filter> sendErrorFilter() {
            Filter filter = (request, response, chain) -> {
                if (request instanceof HttpServletRequest http
                        && SEND_ERROR_PATH.equals(http.getRequestURI())
                        && response instanceof HttpServletResponse res) {
                    res.sendError(404);
                    return;
                }
                chain.doFilter(request, response);
            };
            FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
            // 転送元のヘッダーの反映の後、認証の前に置く
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
            return registration;
        }
    }

    @LocalServerPort
    int port;

    HttpTestClient http;
    final JsonMapper mapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        http = new HttpTestClient(port);
    }

    private String type(HttpResponse<String> response) {
        return mapper.readTree(response.body()).get("type").asString();
    }

    @Test
    void errorDispatchUsesXForwardedHeaders() {
        HttpResponse<String> response = http.send(
                "GET",
                SEND_ERROR_PATH,
                null,
                Map.of("X-Forwarded-Proto", "https", "X-Forwarded-Host", "app.example.com"));
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(mapper.readTree(response.body()).get("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(type(response)).isEqualTo("https://app.example.com/api/problems/not-found");
    }

    @Test
    void errorDispatchUsesStandardForwardedHeader() {
        HttpResponse<String> response =
                http.send("GET", SEND_ERROR_PATH, null, Map.of("Forwarded", "proto=https;host=std.example.com"));
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(mapper.readTree(response.body()).get("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(type(response)).isEqualTo("https://std.example.com/api/problems/not-found");
    }

    @Test
    void requestDispatchUsesForwardedHeaders() {
        HttpResponse<String> response = http.send(
                "GET",
                "/api/me/preferences",
                null,
                Map.of("X-Forwarded-Proto", "https", "X-Forwarded-Host", "app.example.com"));
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(mapper.readTree(response.body()).get("code").asString()).isEqualTo("AUTHENTICATION_REQUIRED");
        assertThat(type(response)).isEqualTo("https://app.example.com/api/problems/authentication-required");
    }
}
