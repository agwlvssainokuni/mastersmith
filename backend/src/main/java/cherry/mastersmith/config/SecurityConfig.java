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

package cherry.mastersmith.config;

import cherry.mastersmith.common.error.ProblemResponder;
import cherry.mastersmith.common.security.ProblemAccessDeniedHandler;
import cherry.mastersmith.common.security.ProblemAuthenticationEntryPoint;
import cherry.mastersmith.common.security.ProblemRequestRejectedHandler;
import cherry.mastersmith.common.security.SecurityHeaders;
import cherry.mastersmith.common.web.AppPaths;
import cherry.mastersmith.common.web.RequestBodyLimitFilter;
import cherry.mastersmith.common.web.RequestBodyRejectionListener;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.unit.DataSize;

/**
 * セキュリティの共通の設定（SEC-001〜014）。
 *
 * <p>状態を持たない。フォームのログイン・Basic 認証・CSRF のトークン・要求のキャッシュを使わない。
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    /** 管理者の権限の名前。 */
    public static final String ADMIN_ROLE = "ADMIN";

    @Bean
    public SecurityHeaders securityHeaders(
            @Value("${mastersmith.security.content-security-policy}") String contentSecurityPolicy) {
        return new SecurityHeaders(contentSecurityPolicy);
    }

    @Bean
    public RequestRejectedHandler requestRejectedHandler(ProblemResponder responder, SecurityHeaders headers) {
        return new ProblemRequestRejectedHandler(responder, headers);
    }

    @Bean
    public RequestBodyLimitFilter requestBodyLimitFilter(
            WebProperties webProperties,
            @Value("${mastersmith.dsl.max-submit-size:10MB}") DataSize dslMaxSubmitSize,
            ProblemResponder responder,
            ObjectProvider<RequestBodyRejectionListener> listeners) {
        return new RequestBodyLimitFilter(
                webProperties.maxRequestBodySize().toBytes(),
                dslMaxSubmitSize.toBytes(),
                responder,
                listeners.orderedStream().toList());
    }

    /** 本文の上限のフィルターはセキュリティの中だけで動かす（サーブレットのフィルターとして重ねて登録しない）。 */
    @Bean
    public FilterRegistrationBean<RequestBodyLimitFilter> requestBodyLimitFilterRegistration(
            RequestBodyLimitFilter filter) {
        FilterRegistrationBean<RequestBodyLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityHeaders securityHeaders,
            ProblemAuthenticationEntryPoint entryPoint,
            ProblemAccessDeniedHandler accessDeniedHandler,
            RequestBodyLimitFilter requestBodyLimitFilter,
            List<SecurityFilterChainCustomizer> customizers)
            throws Exception {
        http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(c -> c.disable())
                .cors(c -> c.disable())
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .headers(h -> h.cacheControl(c -> c.disable())
                        .httpStrictTransportSecurity(hsts -> hsts.disable())
                        .contentSecurityPolicy(csp -> csp.policyDirectives(securityHeaders.contentSecurityPolicy()))
                        .frameOptions(f -> f.deny())
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.SAME_ORIGIN)))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint).accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(a -> a.requestMatchers(path(p -> p.equals("/actuator/health")
                                        || p.equals("/api/problems")
                                        || p.startsWith("/api/problems/")))
                        .permitAll()
                        .requestMatchers(path(p -> p.equals("/api/auth/login")
                                || p.equals("/api/auth/session")
                                || p.startsWith("/api/auth/session/")))
                        .permitAll()
                        .requestMatchers(path(AppPaths::isAdminArea))
                        .hasRole(ADMIN_ROLE)
                        .requestMatchers(method("POST", p -> p.equals("/api/registration/verify")
                                || p.equals("/api/registration/complete")))
                        .permitAll()
                        .requestMatchers(method("GET", p -> p.equals("/api/appearance")))
                        .permitAll()
                        .requestMatchers(path(AppPaths::isApi))
                        .authenticated()
                        .anyRequest()
                        .permitAll())
                .addFilterAfter(requestBodyLimitFilter, AuthorizationFilter.class);
        for (SecurityFilterChainCustomizer customizer : customizers) {
            customizer.customize(http);
        }
        return http.build();
    }

    private static RequestMatcher path(java.util.function.Predicate<String> predicate) {
        return (HttpServletRequest request) -> predicate.test(AppPaths.pathWithinApplication(request));
    }

    private static RequestMatcher method(String method, java.util.function.Predicate<String> predicate) {
        return (HttpServletRequest request) ->
                method.equals(request.getMethod()) && predicate.test(AppPaths.pathWithinApplication(request));
    }

    /** 機能（認証など）がセキュリティの設定に部品を足すための口。 */
    @FunctionalInterface
    public interface SecurityFilterChainCustomizer {
        void customize(HttpSecurity http) throws Exception;
    }
}
