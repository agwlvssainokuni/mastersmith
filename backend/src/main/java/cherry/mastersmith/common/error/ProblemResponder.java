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

import cherry.mastersmith.common.i18n.AcceptLanguageResolver;
import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.common.web.TraceIds;
import cherry.mastersmith.config.WebProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * エラー応答（RFC 9457 Problem Details に {@code code} を足した形。ERR-001〜007）を組み立てて書く。
 */
@Component
public class ProblemResponder {

    public static final String PROBLEM_JSON = "application/problem+json";
    private static final Set<String> RESERVED =
            Set.of("type", "title", "status", "detail", "instance", "code", "traceId");

    private final ProblemCatalog catalog;
    private final WebProperties webProperties;
    private final TraceIds traceIds;
    private final JsonMapper jsonMapper;

    public ProblemResponder(
            ProblemCatalog catalog, WebProperties webProperties, TraceIds traceIds, JsonMapper jsonMapper) {
        this.catalog = catalog;
        this.webProperties = webProperties;
        this.traceIds = traceIds;
        this.jsonMapper = jsonMapper;
    }

    public ProblemCatalog catalog() {
        return catalog;
    }

    /** エラー応答の本文を組み立てる。 */
    public Map<String, Object> body(
            HttpServletRequest request, String code, LocalizedText detail, Map<String, Object> extensions) {
        ProblemType type = catalog.get(code);
        DisplayLanguage language = AcceptLanguageResolver.resolve(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", baseUrl(request) + "/api/problems/" + type.slug());
        body.put("title", type.title().get(language));
        body.put("status", type.status());
        body.put("detail", (detail != null ? detail : type.description()).get(language));
        String instance = instance(request);
        if (instance != null) {
            body.put("instance", instance);
        }
        body.put("code", type.code());
        String traceId = traceIds.current();
        if (traceId != null) {
            body.put("traceId", traceId);
        }
        if (extensions != null) {
            extensions.forEach((key, value) -> {
                if (!RESERVED.contains(key)) {
                    body.put(key, value);
                }
            });
        }
        return body;
    }

    /** エラー応答を書く（応答が確定していれば何もしない）。 */
    public void write(
            HttpServletRequest request,
            HttpServletResponse response,
            String code,
            LocalizedText detail,
            Map<String, Object> extensions)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        Map<String, Object> body = body(request, code, detail, extensions);
        byte[] bytes = jsonMapper.writeValueAsBytes(body);
        response.resetBuffer();
        response.setStatus(catalog.get(code).status());
        response.setContentType(PROBLEM_JSON);
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, null);
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
        response.flushBuffer();
    }

    public void write(HttpServletRequest request, HttpServletResponse response, String code) throws IOException {
        write(request, response, code, null, Map.of());
    }

    /** ベースURL（ERR-002）。 */
    public String baseUrl(HttpServletRequest request) {
        String configured = webProperties.baseUrl();
        if (configured != null && !configured.isBlank()) {
            String trimmed = configured.strip();
            int end = trimmed.length();
            while (end > 0 && trimmed.charAt(end - 1) == '/') {
                end--;
            }
            return trimmed.substring(0, end);
        }
        String scheme =
                request.getScheme() == null ? "http" : request.getScheme().toLowerCase(Locale.ROOT);
        String host = request.getServerName();
        if (host != null && host.contains(":") && !host.startsWith("[")) {
            host = "[" + host + "]";
        }
        int port = request.getServerPort();
        boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        return scheme + "://" + host + (defaultPort || port <= 0 ? "" : ":" + port);
    }

    private static String instance(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null || path.isEmpty()) {
            return null;
        }
        try {
            URI uri = new URI(path);
            return uri.getRawQuery() == null && uri.getRawFragment() == null ? path : null;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
