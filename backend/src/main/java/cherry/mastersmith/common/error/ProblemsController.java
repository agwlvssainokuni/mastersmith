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
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.json.JsonMapper;

/** 問題の種類の説明の API（ERR-011）。水準は PUBLIC。 */
@RestController
public class ProblemsController {

    private static final Pattern MEDIA_RANGE = Pattern.compile("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+*-]+");
    private static final Pattern QVALUE = Pattern.compile("0(\\.[0-9]{0,3})?|1(\\.0{0,3})?");

    private final ProblemCatalog catalog;
    private final JsonMapper jsonMapper;

    public ProblemsController(ProblemCatalog catalog, JsonMapper jsonMapper) {
        this.catalog = catalog;
        this.jsonMapper = jsonMapper;
    }

    @GetMapping("/api/problems/{slug}")
    public void describe(
            @PathVariable String slug,
            @RequestHeader(name = HttpHeaders.ACCEPT, required = false) String accept,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage,
            HttpServletResponse response)
            throws IOException {
        ProblemType type = catalog.findBySlug(slug).orElseThrow(() -> new ApiException(ProblemCodes.NOT_FOUND));
        DisplayLanguage language = AcceptLanguageResolver.resolve(acceptLanguage);
        response.setStatus(200);
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, language.code());
        byte[] bytes;
        if (wantsHtml(accept)) {
            response.setContentType("text/html;charset=UTF-8");
            bytes = html(type, language).getBytes(StandardCharsets.UTF_8);
        } else {
            response.setContentType("application/json");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", type.code());
            body.put("status", type.status());
            body.put("title", type.title().get(language));
            body.put("description", type.description().get(language));
            body.put(
                    "resolution",
                    type.resolution() == null ? null : type.resolution().get(language));
            body.put("language", language.code());
            bytes = jsonMapper.writeValueAsBytes(body);
        }
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }

    /** {@code Accept} を q 値の大きい順に見て、最初に当たったものが HTML か。 */
    static boolean wantsHtml(String accept) {
        if (accept == null || accept.isBlank()) {
            return false;
        }
        record Entry(String type, double q, int order) {}
        List<Entry> entries = new ArrayList<>();
        String[] items = accept.split(",", -1);
        for (int i = 0; i < items.length; i++) {
            String[] parts = items[i].split(";", -1);
            String range = parts[0].trim().toLowerCase(Locale.ROOT);
            if (!MEDIA_RANGE.matcher(range).matches()) {
                continue;
            }
            double q = 1.0;
            boolean valid = true;
            for (int p = 1; p < parts.length; p++) {
                String param = parts[p].trim();
                int eq = param.indexOf('=');
                if (eq < 0) {
                    valid = false;
                    break;
                }
                String name = param.substring(0, eq).trim();
                if (name.equalsIgnoreCase("q")) {
                    String value = param.substring(eq + 1).trim();
                    if (!QVALUE.matcher(value).matches()) {
                        valid = false;
                        break;
                    }
                    q = Double.parseDouble(value);
                }
            }
            if (valid && q > 0) {
                entries.add(new Entry(range, q, i));
            }
        }
        entries.sort(Comparator.comparingDouble(Entry::q).reversed().thenComparingInt(Entry::order));
        for (Entry entry : entries) {
            switch (entry.type()) {
                case "*/*", "application/json", "application/*" -> {
                    return false;
                }
                case "text/html", "text/*" -> {
                    return true;
                }
                default -> {
                    // 当たらない型は飛ばす
                }
            }
        }
        return false;
    }

    private static String html(ProblemType type, DisplayLanguage language) {
        boolean en = language == DisplayLanguage.EN;
        String title = escape(type.title().get(language));
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html>\n<html lang=\"").append(language.code()).append("\">\n<head>\n");
        sb.append("<meta charset=\"UTF-8\">\n<title>").append(title).append("</title>\n</head>\n<body>\n");
        sb.append("<h1>").append(title).append("</h1>\n<dl>\n");
        row(sb, en ? "Code" : "コード", type.code());
        row(sb, en ? "HTTP status" : "状態コード", Integer.toString(type.status()));
        row(sb, en ? "When it occurs" : "起きるとき", type.description().get(language));
        if (type.resolution() != null) {
            row(sb, en ? "What to do" : "すべきこと", type.resolution().get(language));
        }
        sb.append("</dl>\n</body>\n</html>\n");
        return sb.toString();
    }

    private static void row(StringBuilder sb, String term, String value) {
        sb.append("<dt>")
                .append(escape(term))
                .append("</dt><dd>")
                .append(escape(value))
                .append("</dd>\n");
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }
}
