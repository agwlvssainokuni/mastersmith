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

package cherry.mastersmith.roletransfer;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** 権限の受け渡しの API（ROLE-090）。管理者だけ。 */
@RestController
public class RoleTransferController {

    static final String FINGERPRINT_HEADER = "X-Role-Transfer-Fingerprint";
    private static final Pattern FINGERPRINT = Pattern.compile("[0-9a-f]{64}");

    private final RoleTransferService service;
    private final int maxBytes;

    public RoleTransferController(
            RoleTransferService service, @Value("${mastersmith.role-transfer.max-bytes:5242880}") int maxBytes) {
        this.service = service;
        this.maxBytes = maxBytes;
    }

    private static byte[] body(HttpServletRequest request) {
        try {
            return request.getInputStream().readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GetMapping("/api/admin/role-transfer/export")
    public ResponseEntity<byte[]> export() {
        byte[] bytes = service.export().getBytes(StandardCharsets.UTF_8);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/yaml"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"role-permissions.yaml\"");
        if (bytes.length > maxBytes) {
            builder.header("X-Role-Transfer-Exceeds-Import-Limit", "true");
        }
        return builder.body(bytes);
    }

    @PostMapping(path = "/api/admin/role-transfer/check", consumes = "application/yaml")
    public RoleTransferService.TransferCheck check(HttpServletRequest request) {
        return service.check(body(request), maxBytes);
    }

    @PostMapping(path = "/api/admin/role-transfer/apply", consumes = "application/yaml")
    public RoleTransferService.Applied apply(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestHeader(name = FINGERPRINT_HEADER, required = false) String fingerprint,
            HttpServletRequest request) {
        if (fingerprint == null || fingerprint.isEmpty()) {
            throw ApiException.validation(FINGERPRINT_HEADER, FieldViolation.REQUIRED);
        }
        if (!FINGERPRINT.matcher(fingerprint).matches()) {
            throw ApiException.validation(FINGERPRINT_HEADER, FieldViolation.INVALID_VALUE);
        }
        return service.apply(me.userId(), body(request), fingerprint, maxBytes);
    }
}
