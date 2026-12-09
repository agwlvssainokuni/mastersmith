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

package cherry.mastersmith.support;

import java.net.http.HttpResponse;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HTTP でログインしてトークンと Cookie を得る。 */
public final class AuthHttp {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** ログインの結果。 */
    public record Session(String accessToken, String refreshCookie, JsonNode body) {}

    private AuthHttp() {}

    public static HttpResponse<String> login(HttpTestClient http, String email, String password) {
        String body = MAPPER.writeValueAsString(Map.of("email", email, "password", password));
        return http.send("POST", "/api/auth/login", body, Map.of("Content-Type", "application/json"));
    }

    public static Session session(HttpResponse<String> response) {
        if (response.statusCode() != 200) {
            throw new IllegalStateException("login failed: " + response.statusCode() + " " + response.body());
        }
        JsonNode body = MAPPER.readTree(response.body());
        return new Session(body.get("accessToken").asString(), refreshCookieValue(response), body);
    }

    public static Session loginOk(HttpTestClient http, String email, String password) {
        return session(login(http, email, password));
    }

    /** {@code Set-Cookie} の mastersmith_refresh の値（無ければ null）。 */
    public static String refreshCookieValue(HttpResponse<String> response) {
        for (String header : response.headers().allValues("Set-Cookie")) {
            if (header.startsWith("mastersmith_refresh=")) {
                String value = header.substring("mastersmith_refresh=".length(), header.indexOf(';'));
                return value;
            }
        }
        return null;
    }

    public static Map<String, String> bearer(String token) {
        return Map.of("Authorization", "Bearer " + token);
    }

    public static HttpResponse<String> refresh(HttpTestClient http, String cookie) {
        return http.send(
                "POST",
                "/api/auth/session/refresh",
                null,
                cookie == null
                        ? Map.of("Origin", http.baseUrl())
                        : Map.of("Origin", http.baseUrl(), "Cookie", "mastersmith_refresh=" + cookie));
    }

    public static HttpResponse<String> logout(HttpTestClient http, String cookie) {
        return http.send(
                "POST",
                "/api/auth/session/logout",
                null,
                cookie == null
                        ? Map.of("Origin", http.baseUrl())
                        : Map.of("Origin", http.baseUrl(), "Cookie", "mastersmith_refresh=" + cookie));
    }
}
