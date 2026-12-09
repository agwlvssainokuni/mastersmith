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

import cherry.mastersmith.common.security.AuthenticatedUser;
import cherry.mastersmith.common.security.TokenFailure;
import cherry.mastersmith.common.web.AppPaths;
import cherry.mastersmith.config.SecurityConfig;
import cherry.mastersmith.user.UserRecord;
import cherry.mastersmith.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * {@code Authorization: Bearer} のアクセストークンで認証する（AUTH-042〜045・SEC-002）。
 *
 * <ul>
 *   <li>{@code /api/auth/} の下では読まない。
 *   <li>ヘッダーが無ければ未ログインのまま進む（ログインが要る口は後で 401）。
 *   <li>トークンが付いていて検証に通らなければ、認証を求めない道でも 401。
 *   <li>利用者の行を要求ごとに1回読み、停止と管理者の印を判定する。
 * </ul>
 */
public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

    private static final Pattern BEARER =
            Pattern.compile("^Bearer (?<token>[A-Za-z0-9-._~+/]+=*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BEARER_PREFIX =
            Pattern.compile("^Bearer\\b.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final AccessTokenService tokens;
    private final UserRepository users;
    private final AuthenticationEntryPoint entryPoint;

    public BearerTokenAuthenticationFilter(
            AccessTokenService tokens, UserRepository users, AuthenticationEntryPoint entryPoint) {
        this.tokens = tokens;
        this.users = users;
        this.entryPoint = entryPoint;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return AppPaths.pathWithinApplication(request).startsWith("/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !BEARER_PREFIX.matcher(header).matches()) {
            chain.doFilter(request, response);
            return;
        }
        var m = BEARER.matcher(header);
        if (!m.matches()) {
            reject(request, response, TokenFailure.TOKEN_MISSING);
            return;
        }
        AccessTokenService.Verification verification = tokens.verify(m.group("token"));
        if (verification.failure() != null) {
            reject(request, response, verification.failure());
            return;
        }
        Optional<UserRecord> user = users.findById(verification.userId());
        if (user.isEmpty()) {
            reject(request, response, TokenFailure.USER_NOT_FOUND);
            return;
        }
        if (user.get().suspended()) {
            reject(request, response, TokenFailure.USER_SUSPENDED);
            return;
        }
        UserRecord u = user.get();
        AuthenticatedUser principal = new AuthenticatedUser(u.userId(), u.email(), u.admin());
        List<SimpleGrantedAuthority> authorities = u.admin()
                ? List.of(
                        new SimpleGrantedAuthority("ROLE_USER"),
                        new SimpleGrantedAuthority("ROLE_" + SecurityConfig.ADMIN_ROLE))
                : List.of(new SimpleGrantedAuthority("ROLE_USER"));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
        SecurityContextHolder.setContext(context);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, TokenFailure failure)
            throws IOException, ServletException {
        request.setAttribute(TokenFailure.REQUEST_ATTRIBUTE, failure);
        SecurityContextHolder.clearContext();
        entryPoint.commence(request, response, new InsufficientAuthenticationException(failure.name()));
    }
}
