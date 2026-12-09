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

import cherry.mastersmith.common.security.ProblemAuthenticationEntryPoint;
import cherry.mastersmith.config.SecurityConfig.SecurityFilterChainCustomizer;
import cherry.mastersmith.user.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

/**
 * アクセストークンの認証をセキュリティの設定に差し込む。
 *
 * <p>フィルターは Bean にしない（Filter 型の Bean はサーブレットの入れ物の初期化の中で作られ、内部DB の失敗が別の ERROR になるため）。
 */
@Configuration(proxyBeanMethods = false)
public class AuthSecurityConfig {

    @Bean
    public SecurityFilterChainCustomizer bearerTokenAuthentication(
            AccessTokenService tokens, UserRepository users, ProblemAuthenticationEntryPoint entryPoint) {
        return http -> http.addFilterBefore(
                new BearerTokenAuthenticationFilter(tokens, users, entryPoint), AnonymousAuthenticationFilter.class);
    }
}
