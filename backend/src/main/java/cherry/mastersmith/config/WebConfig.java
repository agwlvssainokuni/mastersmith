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

import cherry.mastersmith.common.web.ActuatorHealthComponentFilter;
import cherry.mastersmith.common.web.CacheControlFilter;
import cherry.mastersmith.common.web.TrustedForwardedHeaderFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Web の共通の部品（PLT-004・PLT-025）。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WebProperties.class)
public class WebConfig {

    /** 転送元のヘッダーは、信頼する設定のときだけ、ほかのどのフィルターよりも先に反映する（PLT-025・SEC-015）。 */
    @Bean
    public FilterRegistrationBean<TrustedForwardedHeaderFilter> forwardedHeaderFilter(WebProperties properties) {
        FilterRegistrationBean<TrustedForwardedHeaderFilter> registration =
                new FilterRegistrationBean<>(new TrustedForwardedHeaderFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        // エラーの転送（/error）の type の URL にも反映する（ERR-002）
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ASYNC, DispatcherType.ERROR);
        registration.setEnabled(properties.trustForwardedHeaders());
        return registration;
    }

    @Bean
    public FilterRegistrationBean<CacheControlFilter> cacheControlFilter() {
        FilterRegistrationBean<CacheControlFilter> registration =
                new FilterRegistrationBean<>(new CacheControlFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        return registration;
    }

    /** ヘルスチェックの部品ごとの道は、ほかの見つからない道と同じ 404 にする（PLT-051・ERR-001）。 */
    @Bean
    public FilterRegistrationBean<ActuatorHealthComponentFilter> actuatorHealthComponentFilter() {
        FilterRegistrationBean<ActuatorHealthComponentFilter> registration =
                new FilterRegistrationBean<>(new ActuatorHealthComponentFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        return registration;
    }
}
