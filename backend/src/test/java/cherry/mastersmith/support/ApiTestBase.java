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
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** API の結合テストの共通の土台（ログインして JSON を送る）。 */
public abstract class ApiTestBase {

    @LocalServerPort
    protected int port;

    @Autowired
    protected TestUsers users;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected JdbcClient jdbc;

    protected HttpTestClient http;
    protected final JsonMapper mapper = JsonMapper.builder().build();

    @BeforeEach
    void setUpBase() {
        http = new HttpTestClient(port);
        clock.reset();
    }

    @AfterEach
    void tearDownBase() {
        clock.reset();
    }

    protected JsonNode json(HttpResponse<String> response) {
        return mapper.readTree(response.body());
    }

    /** 利用者を作ってログインし、アクセストークンを返す。 */
    protected String loginNew(String prefix, boolean admin) {
        String email = TestUsers.uniqueEmail(prefix);
        users.create(email, admin);
        return AuthHttp.loginOk(http, email, TestUsers.PASSWORD).accessToken();
    }

    protected HttpResponse<String> call(String method, String path, String token, Object body) {
        Map<String, String> headers = new HashMap<>();
        if (token != null) {
            headers.put("Authorization", "Bearer " + token);
        }
        String text = null;
        if (body != null) {
            headers.put("Content-Type", "application/json");
            text = body instanceof String s ? s : mapper.writeValueAsString(body);
        }
        return http.send(method, path, text, headers);
    }

    protected String fieldErrors(HttpResponse<String> response) {
        JsonNode errors = json(response).get("fieldErrors");
        return errors == null ? null : errors.toString();
    }
}
