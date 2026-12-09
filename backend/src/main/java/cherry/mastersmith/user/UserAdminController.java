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

package cherry.mastersmith.user;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.JsonBody;
import cherry.mastersmith.common.web.JsonBody.Field;
import cherry.mastersmith.common.web.PageParam;
import cherry.mastersmith.user.UserAdminService.Operation;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 利用者の管理の API（USR-032〜042）。管理者だけ。 */
@RestController
public class UserAdminController {

    static final int QUERY_MAX = 254;

    private final UserAdminService service;

    public UserAdminController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/users")
    public UserAdminService.UserPage list(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "q", required = false) String q) {
        int pageNumber = PageParam.parse(page);
        String query = q == null ? "" : UserInputRules.stripWhiteSpace(q);
        if (query.codePointCount(0, query.length()) > QUERY_MAX) {
            throw ApiException.validation("q", FieldViolation.TOO_LONG);
        }
        return service.list(me.userId(), pageNumber, query);
    }

    @PutMapping(path = "/api/admin/users/{userId}/profile", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> updateProfile(@PathVariable long userId, @RequestBody JsonNode request) {
        JsonBody body = JsonBody.of(request);
        Field displayName = body.field("displayName");
        Field language = body.field("language");
        List<FieldViolation> violations = new ArrayList<>();
        String nameViolation = UserInputRules.displayNameViolation(displayName);
        if (nameViolation != null) {
            violations.add(FieldViolation.of("displayName", nameViolation));
        }
        String languageViolation = UserInputRules.enumViolation(language, UserInputRules.LANGUAGES);
        if (languageViolation != null) {
            violations.add(FieldViolation.of("language", languageViolation));
        }
        if (!violations.isEmpty()) {
            throw ApiException.validation(violations);
        }
        service.updateProfile(userId, UserInputRules.stripWhiteSpace(displayName.value()), language.value());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/users/{userId}/grant-admin")
    public ResponseEntity<Void> grantAdmin(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long userId) {
        service.operate(Operation.GRANT_ADMIN, me.userId(), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/users/{userId}/revoke-admin")
    public ResponseEntity<Void> revokeAdmin(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long userId) {
        service.operate(Operation.REVOKE_ADMIN, me.userId(), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/users/{userId}/suspend")
    public ResponseEntity<Void> suspend(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long userId) {
        service.operate(Operation.SUSPEND, me.userId(), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/users/{userId}/resume")
    public ResponseEntity<Void> resume(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long userId) {
        service.operate(Operation.RESUME, me.userId(), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/users/{userId}/reset-login-failures")
    public ResponseEntity<Void> resetLoginFailures(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable long userId) {
        service.operate(Operation.RESET_LOGIN_FAILURES, me.userId(), userId);
        return ResponseEntity.noContent().build();
    }
}
