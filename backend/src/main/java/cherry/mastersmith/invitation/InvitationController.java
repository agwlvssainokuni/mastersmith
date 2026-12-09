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
package cherry.mastersmith.invitation;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.web.JsonBody;
import cherry.mastersmith.common.web.JsonBody.Field;
import cherry.mastersmith.common.web.JsonBody.Kind;
import cherry.mastersmith.common.web.PageParam;
import cherry.mastersmith.user.EmailAddresses;
import cherry.mastersmith.user.Passwords;
import cherry.mastersmith.user.UserInputRules;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 招待の管理（管理者）と、招待からの登録（公開）の API。 */
@RestController
public class InvitationController {

    private final InvitationService invitations;
    private final RegistrationService registrations;

    public InvitationController(InvitationService invitations, RegistrationService registrations) {
        this.invitations = invitations;
        this.registrations = registrations;
    }

    @PostMapping(path = "/api/admin/invitations", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<InvitationView> invite(
            @AuthenticationPrincipal AuthenticatedUser me, @RequestBody JsonNode request) {
        JsonBody body = JsonBody.of(request);
        Field email = body.field("email");
        Field language = body.field("language");
        List<FieldViolation> violations = new ArrayList<>();
        String emailViolation = email.kind() == Kind.OTHER
                ? FieldViolation.INVALID_VALUE
                : EmailAddresses.violation(email.stringOrNull());
        if (emailViolation != null) {
            violations.add(FieldViolation.of("email", emailViolation));
        }
        String languageViolation = UserInputRules.enumViolation(language, UserInputRules.LANGUAGES);
        if (languageViolation != null) {
            violations.add(FieldViolation.of("language", languageViolation));
        }
        if (!violations.isEmpty()) {
            throw ApiException.validation(violations);
        }
        InvitationView view =
                invitations.invite(me.userId(), EmailAddresses.normalize(email.value()), language.value());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping("/api/admin/invitations")
    public InvitationService.InvitationPage list(@RequestParam(name = "page", required = false) String page) {
        return invitations.list(PageParam.parse(page));
    }

    @PostMapping("/api/admin/invitations/{invitationId}/resend")
    public InvitationView resend(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long invitationId) {
        return invitations.resend(me.userId(), invitationId);
    }

    @PostMapping("/api/admin/invitations/{invitationId}/cancel")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable long invitationId) {
        invitations.cancel(me.userId(), invitationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/api/registration/verify", consumes = MediaType.APPLICATION_JSON_VALUE)
    public RegistrationService.Verified verify(@RequestBody JsonNode request) {
        return registrations.verify(JsonBody.of(request).field("token").stringOrNull());
    }

    @PostMapping(path = "/api/registration/complete", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> complete(@RequestBody JsonNode request) {
        JsonBody body = JsonBody.of(request);
        Field displayName = body.field("displayName");
        Field password = body.field("password");
        Field confirmation = body.field("passwordConfirmation");
        Field language = body.field("language");
        Field theme = body.field("theme");
        Field fontSize = body.field("fontSize");
        List<FieldViolation> violations = new ArrayList<>();
        add(violations, "displayName", UserInputRules.displayNameViolation(displayName));
        add(
                violations,
                "password",
                password.kind() == Kind.OTHER
                        ? FieldViolation.INVALID_VALUE
                        : Passwords.violation(password.stringOrNull()));
        add(
                violations,
                "passwordConfirmation",
                confirmation.kind() == Kind.OTHER
                        ? FieldViolation.INVALID_VALUE
                        : Passwords.confirmationViolation(password.stringOrNull(), confirmation.stringOrNull()));
        add(violations, "language", UserInputRules.enumViolation(language, UserInputRules.LANGUAGES));
        add(violations, "theme", UserInputRules.enumViolation(theme, UserInputRules.THEMES));
        add(violations, "fontSize", UserInputRules.enumViolation(fontSize, UserInputRules.FONT_SIZES));
        if (!violations.isEmpty()) {
            throw ApiException.validation(violations);
        }
        registrations.complete(
                body.field("token").stringOrNull(),
                new RegistrationService.Registration(
                        UserInputRules.stripWhiteSpace(displayName.value()),
                        password.value(),
                        language.value(),
                        theme.value(),
                        fontSize.value()));
        return ResponseEntity.noContent().build();
    }

    private static void add(List<FieldViolation> violations, String field, String reason) {
        if (reason != null) {
            violations.add(FieldViolation.of(field, reason));
        }
    }
}
