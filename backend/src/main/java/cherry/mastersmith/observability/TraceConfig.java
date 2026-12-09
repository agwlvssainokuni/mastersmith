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
package cherry.mastersmith.observability;

import org.springframework.aop.Advisor;
import org.springframework.aop.ClassFilter;
import org.springframework.aop.support.ComposablePointcut;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

/** web（コントローラー）・service・repository の層の部品のメソッドの追跡（PLT-064）。 */
@Configuration(proxyBeanMethods = false)
public class TraceConfig {

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    public static Advisor traceAdvisor(
            @Value("${mastersmith.trace.use-dynamic-logger:true}") boolean useDynamicLogger,
            @Value("${mastersmith.trace.hide-proxy-class-names:true}") boolean hideProxyClassNames,
            @Value("${mastersmith.trace.log-exception-stack-trace:true}") boolean logExceptionStackTrace,
            @Value("${mastersmith.trace.enter-message}") String enterMessage,
            @Value("${mastersmith.trace.exit-message}") String exitMessage,
            @Value("${mastersmith.trace.exception-message}") String exceptionMessage) {
        MaskingTraceInterceptor interceptor = new MaskingTraceInterceptor();
        interceptor.setUseDynamicLogger(useDynamicLogger);
        interceptor.setHideProxyClassNames(hideProxyClassNames);
        interceptor.setLogExceptionStackTrace(logExceptionStackTrace);
        interceptor.setEnterMessage(enterMessage);
        interceptor.setExitMessage(exitMessage);
        interceptor.setExceptionMessage(exceptionMessage);
        ClassFilter ours = type -> type.getName().startsWith("cherry.mastersmith.");
        ComposablePointcut pointcut = new ComposablePointcut(new AnnotationMatchingPointcut(RestController.class, true))
                .union(new AnnotationMatchingPointcut(Service.class, true))
                .union(new AnnotationMatchingPointcut(Repository.class, true))
                .intersection(ours);
        DefaultPointcutAdvisor advisor = new DefaultPointcutAdvisor(pointcut, interceptor);
        advisor.setOrder(Integer.MAX_VALUE);
        return advisor;
    }
}
