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
package cherry.mastersmith.dslmanage;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ErrorLogging;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.error.ProblemResponder;
import cherry.mastersmith.common.i18n.AcceptLanguageResolver;
import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.JsonBody;
import cherry.mastersmith.dsl.DslError;
import cherry.mastersmith.dsl.DslMessages;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** DSL の管理の API（DSL-070〜084）。管理者だけ。 */
@RestController
public class DslController {

    static final MediaType YAML = MediaType.parseMediaType("application/yaml");
    private static final Pattern UUID_FORM =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    static final int ERRORS_LIMIT = 100;

    private final DslManageService service;
    private final ProblemResponder responder;

    public DslController(DslManageService service, ProblemResponder responder) {
        this.service = service;
        this.responder = responder;
    }

    private static DisplayLanguage language(String acceptLanguage) {
        return AcceptLanguageResolver.resolve(acceptLanguage);
    }

    @GetMapping("/api/admin/dsl/status")
    public DslViews.DslStatus status() {
        return service.status();
    }

    @GetMapping("/api/admin/dsl/preview")
    public DslViews.Preview preview(@RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        return service.preview(language(lang));
    }

    @PostMapping(path = "/api/admin/dsl/preview", consumes = "application/yaml")
    public ResponseEntity<DslViews.Preview> submit(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestParam(name = "source", required = false) String source,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang,
            HttpServletRequest request)
            throws IOException {
        DslSource dslSource;
        if ("UPLOAD".equals(source)) {
            dslSource = DslSource.UPLOAD;
        } else if ("PASTE".equals(source)) {
            dslSource = DslSource.PASTE;
        } else {
            throw new ApiException(ProblemCodes.VALIDATION_FAILED, null, Map.of());
        }
        DslManageService.BodyReader reader = () -> {
            try {
                return request.getInputStream().readAllBytes();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.submit(me.userId(), dslSource, reader, language(lang)));
    }

    @DeleteMapping("/api/admin/dsl/preview")
    public ResponseEntity<Void> discard(@AuthenticationPrincipal AuthenticatedUser me) {
        service.discard(me.userId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/dsl/preview/generate")
    public ResponseEntity<DslViews.Preview> generate(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.generate(me.userId(), language(lang)));
    }

    @GetMapping("/api/admin/dsl/preview/download")
    public ResponseEntity<byte[]> downloadPreview() {
        var row = service.previewBody();
        return download(row.yaml(), "dsl-preview-" + row.dslHash().substring(0, 12) + ".yaml");
    }

    @GetMapping("/api/admin/dsl/applied/download")
    public ResponseEntity<byte[]> downloadApplied() {
        var row = service.appliedBody();
        return download(row.yaml(), "dsl-applied-" + row.dslHash().substring(0, 12) + ".yaml");
    }

    private static ResponseEntity<byte[]> download(byte[] body, String filename) {
        return ResponseEntity.ok()
                .contentType(YAML)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(body);
    }

    @PostMapping(path = "/api/admin/dsl/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public DslViews.DslStatus apply(@AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        String previewId = JsonBody.of(request).field("previewId").stringOrNull();
        return service.apply(me.userId(), parseUuid(previewId));
    }

    @GetMapping("/api/admin/dsl/history")
    public List<DslViews.HistoryEntry> history() {
        return service.history();
    }

    @PostMapping("/api/admin/dsl/history/{revisionId}/restore")
    public ResponseEntity<DslViews.Preview> restore(
            @AuthenticationPrincipal AuthenticatedUser me,
            @PathVariable String revisionId,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.restore(me.userId(), parseUuid(revisionId), language(lang)));
    }

    private static UUID parseUuid(String value) {
        if (value == null || !UUID_FORM.matcher(value).matches()) {
            throw new ApiException(ProblemCodes.VALIDATION_FAILED, null, Map.of());
        }
        return UUID.fromString(value);
    }

    /** 422 DSL_INVALID（DSL-077）。 */
    @ExceptionHandler(DslInvalidException.class)
    public void invalid(DslInvalidException e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        DisplayLanguage lang = language(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        List<Map<String, Object>> errors = new ArrayList<>();
        for (DslError error :
                e.errors().subList(0, Math.min(ERRORS_LIMIT, e.errors().size()))) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", error.kind().name());
            item.put("line", error.line());
            item.put("column", error.column());
            item.put("path", error.path());
            item.put("message", DslMessages.message(error, lang));
            errors.add(item);
        }
        Map<String, Object> extensions = new LinkedHashMap<>();
        extensions.put("total", e.errors().size());
        extensions.put("errors", errors);
        ErrorLogging.expected(ProblemCodes.DSL_INVALID, 422, e);
        responder.write(request, response, ProblemCodes.DSL_INVALID, null, extensions);
    }
}
