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
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.JsonBody;
import cherry.mastersmith.common.web.JsonBody.Field;
import cherry.mastersmith.common.web.JsonBody.Kind;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 自分の設定とパスワード（USR-043〜048）。対象はアクセストークンの本人だけ。 */
@RestController
public class MeController {

    /** 自分の設定の応答。 */
    public record PreferencesView(
            String displayName, String language, String theme, String fontSize, String displayTimeZone) {

        static PreferencesView of(UserRecord u) {
            return new PreferencesView(u.displayName(), u.language(), u.theme(), u.fontSize(), u.displayTimeZone());
        }

        @Override
        public String toString() {
            return "PreferencesView[***]";
        }
    }

    private final MeService service;

    public MeController(MeService service) {
        this.service = service;
    }

    @GetMapping("/api/me/preferences")
    public PreferencesView preferences(@AuthenticationPrincipal AuthenticatedUser me) {
        return PreferencesView.of(service.load(me.userId()));
    }

    @PutMapping(path = "/api/me/preferences", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PreferencesView savePreferences(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        JsonBody body = JsonBody.of(request);
        Field displayName = body.field("displayName");
        Field language = body.field("language");
        Field theme = body.field("theme");
        Field fontSize = body.field("fontSize");
        Field timeZone = body.field("displayTimeZone");
        List<FieldViolation> violations = new ArrayList<>();
        add(violations, "displayName", UserInputRules.displayNameViolation(displayName));
        add(violations, "language", UserInputRules.enumViolation(language, UserInputRules.LANGUAGES));
        add(violations, "theme", UserInputRules.enumViolation(theme, UserInputRules.THEMES));
        add(violations, "fontSize", UserInputRules.enumViolation(fontSize, UserInputRules.FONT_SIZES));
        add(violations, "displayTimeZone", UserInputRules.timeZoneViolation(timeZone));
        if (!violations.isEmpty()) {
            throw ApiException.validation(violations);
        }
        UserRecord saved = service.savePreferences(
                me.userId(),
                UserInputRules.stripWhiteSpace(displayName.value()),
                language.value(),
                theme.value(),
                fontSize.value(),
                timeZone.kind() != Kind.MISSING,
                timeZone.stringOrNull());
        return PreferencesView.of(saved);
    }

    @PostMapping(path = "/api/me/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        JsonBody body = JsonBody.of(request);
        Field current = body.field("currentPassword");
        Field next = body.field("newPassword");
        Field confirmation = body.field("newPasswordConfirmation");
        List<FieldViolation> violations = new ArrayList<>();
        add(
                violations,
                "currentPassword",
                current.isAbsentOrEmpty()
                        ? FieldViolation.REQUIRED
                        : current.kind() != Kind.STRING ? FieldViolation.INVALID_VALUE : null);
        add(
                violations,
                "newPassword",
                next.kind() == Kind.OTHER ? FieldViolation.INVALID_VALUE : Passwords.violation(next.stringOrNull()));
        add(
                violations,
                "newPasswordConfirmation",
                confirmation.kind() == Kind.OTHER
                        ? FieldViolation.INVALID_VALUE
                        : Passwords.confirmationViolation(next.stringOrNull(), confirmation.stringOrNull()));
        if (!violations.isEmpty()) {
            throw ApiException.validation(violations);
        }
        service.changePassword(me.userId(), current.value(), next.value());
        return ResponseEntity.noContent().build();
    }

    private static void add(List<FieldViolation> violations, String field, String reason) {
        if (reason != null) {
            violations.add(FieldViolation.of(field, reason));
        }
    }

    static ApiException authenticationRequired() {
        return new ApiException(ProblemCodes.AUTHENTICATION_REQUIRED);
    }
}
