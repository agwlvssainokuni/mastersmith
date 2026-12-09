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

package cherry.mastersmith.auth;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.error.ProblemResponder;
import cherry.mastersmith.user.UserRecord;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 認証の3つの API（AUTH-010〜036）。アクセスの水準は PUBLIC。 */
@RestController
public class AuthController {

    /** ログインの要求。 */
    public record LoginRequest(String email, String password) {
        @Override
        public String toString() {
            return "LoginRequest[***]";
        }
    }

    /** 応答の利用者。 */
    public record UserView(
            String email, boolean admin, String displayName, String language, String theme, String fontSize) {

        static UserView of(UserRecord u) {
            return new UserView(u.email(), u.admin(), u.displayName(), u.language(), u.theme(), u.fontSize());
        }

        @Override
        public String toString() {
            return "UserView[***]";
        }
    }

    /** ログイン・更新の成功の応答。 */
    public record SessionResponse(String accessToken, String expiresAt, UserView user) {
        @Override
        public String toString() {
            return "SessionResponse[***]";
        }
    }

    private final LoginService loginService;
    private final SessionService sessionService;
    private final RefreshTokenCookies cookies;
    private final ProblemResponder problemResponder;

    public AuthController(
            LoginService loginService,
            SessionService sessionService,
            RefreshTokenCookies cookies,
            ProblemResponder problemResponder) {
        this.loginService = loginService;
        this.sessionService = sessionService;
        this.cookies = cookies;
        this.problemResponder = problemResponder;
    }

    @PostMapping(path = "/api/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SessionResponse> login(@RequestBody LoginRequest request) {
        List<FieldViolation> violations = new ArrayList<>();
        if (request.email() == null || request.email().isBlank()) {
            violations.add(FieldViolation.of("email", FieldViolation.REQUIRED));
        }
        if (request.password() == null || request.password().isBlank()) {
            violations.add(FieldViolation.of("password", FieldViolation.REQUIRED));
        }
        if (!violations.isEmpty()) {
            throw ApiException.validation(violations);
        }
        SessionTokens tokens = loginService
                .login(request.email(), request.password())
                .orElseThrow(() -> new ApiException(ProblemCodes.AUTHENTICATION_FAILED));
        return success(tokens);
    }

    @PostMapping("/api/auth/session/refresh")
    public ResponseEntity<SessionResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        requireSameOrigin(request);
        Optional<SessionTokens> tokens = sessionService.refresh(RefreshTokenCookies.read(request));
        if (tokens.isEmpty()) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear());
            throw new ApiException(ProblemCodes.REFRESH_FAILED);
        }
        return success(tokens.get());
    }

    @PostMapping("/api/auth/session/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        requireSameOrigin(request);
        sessionService.logout(RefreshTokenCookies.read(request));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear())
                .build();
    }

    private ResponseEntity<SessionResponse> success(SessionTokens tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.issue(tokens.refreshToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SessionResponse(
                        tokens.accessToken().value(),
                        tokens.accessToken().expiresAt().toString(),
                        UserView.of(tokens.user())));
    }

    /** {@code Origin} が自分の配信元と一致することを確かめる（AUTH-013）。 */
    private void requireSameOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        String expected = problemResponder.baseUrl(request);
        if (origin == null || !origin.toLowerCase(Locale.ROOT).equals(expected.toLowerCase(Locale.ROOT))) {
            throw new ApiException(ProblemCodes.ORIGIN_NOT_ALLOWED);
        }
    }
}
