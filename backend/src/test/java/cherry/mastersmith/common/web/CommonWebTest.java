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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.text.CodePoints;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class CommonWebTest {

    @Test
    void paths() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/ctx/api/x");
        request.setContextPath("/ctx");
        assertThat(AppPaths.pathWithinApplication(request)).isEqualTo("/api/x");
        assertThat(AppPaths.isApi("/api")).isTrue();
        assertThat(AppPaths.isApi("/apix")).isFalse();
        assertThat(AppPaths.isActuator("/actuator/health")).isTrue();
        assertThat(AppPaths.isAdminArea("/api/Admin/x")).isFalse();
        assertThat(AppPaths.isAssets(null)).isFalse();
        assertThat(AppPaths.isApi(null)).isFalse();
    }

    @Test
    void cacheControlUsesOriginalPathOnErrors() throws Exception {
        CacheControlFilter filter = new CacheControlFilter();
        MockHttpServletRequest error = new MockHttpServletRequest("GET", "/error");
        error.setContextPath("/ctx");
        error.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/ctx/api/x");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(error, response, new MockFilterChain());
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        MockHttpServletRequest asset = new MockHttpServletRequest("GET", "/assets/a.js");
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        filter.doFilter(asset, r2, new MockFilterChain());
        assertThat(r2.getHeader("Cache-Control")).contains("immutable");
        assertThat(CacheControlFilter.cacheControlFor("/")).isEqualTo("no-cache");
    }

    @Test
    void jsonBody() {
        JsonMapper mapper = JsonMapper.builder().build();
        JsonBody body = JsonBody.of(
                mapper.readTree("{\"s\":\"x\",\"n\":1,\"e\":\"\",\"z\":null,\"a\":[1],\"l\":\"12\",\"b\":true}"));
        assertThat(body.field("s").stringOrNull()).isEqualTo("x");
        assertThat(body.field("n").kind()).isEqualTo(JsonBody.Kind.OTHER);
        assertThat(body.field("n").stringOrNull()).isNull();
        assertThat(body.field("e").isAbsentOrEmpty()).isTrue();
        assertThat(body.field("z").isAbsentOrEmpty()).isTrue();
        assertThat(body.field("missing").kind()).isEqualTo(JsonBody.Kind.MISSING);
        assertThat(body.field("s").toString()).doesNotContain("x\"");
        assertThat(body.longField("n")).isEqualTo(1L);
        // 数字の文字列も整数でない値として扱う（ROLE-003）
        assertThatThrownBy(() -> body.longField("l")).isInstanceOf(ApiException.class);
        assertThat(body.longField("z")).isNull();
        assertThat(body.textField("b")).isEqualTo("true");
        assertThat(body.textField("z")).isNull();
        assertThatThrownBy(() -> body.longField("s")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> body.textField("a")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> JsonBody.of(mapper.readTree("[1]"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> JsonBody.of(null)).isInstanceOf(ApiException.class);
        assertThat(body.toString()).isEqualTo("JsonBody[***]");
        assertThat(body.node().isObject()).isTrue();
    }

    @Test
    void codePoints() {
        assertThat(CodePoints.count(null)).isZero();
        assertThat(CodePoints.count("😀a")).isEqualTo(2);
        assertThat(CodePoints.truncate(null, 3)).isNull();
        assertThat(CodePoints.truncate("abc", 5)).isEqualTo("abc");
        assertThat(CodePoints.truncate("😀😀", 3)).isEqualTo("😀😀");
        assertThat(CodePoints.truncate("😀😀😀", 2)).isEqualTo("😀😀");
    }
}
