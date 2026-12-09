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

package cherry.mastersmith.common.web;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.handler.AbstractHandlerMapping;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

/**
 * 画面の配信と道の振り分け（PLT-003・ERR-016）。
 *
 * <p>{@code /api}・{@code /actuator} の下は扱わない（API の口が無ければ 404）。それ以外は静的なファイルがあればそれを、無ければ
 * {@code index.html} を返す。
 */
@Configuration(proxyBeanMethods = false)
public class SpaRoutingConfig {

    static final String STATIC_LOCATION = "static/";

    @Bean
    public HandlerMapping spaHandlerMapping(ApplicationContext context, ServletContext servletContext)
            throws Exception {
        ResourceHttpRequestHandler handler = new ResourceHttpRequestHandler();
        handler.setLocations(List.of(new ClassPathResource(STATIC_LOCATION)));
        handler.setResourceResolvers(List.of(new SpaFallbackResourceResolver()));
        handler.setApplicationContext(context);
        handler.setServletContext(servletContext);
        handler.afterPropertiesSet();
        return new SpaHandlerMapping(handler);
    }

    /** API と Actuator の外の道を、画面の配信に当てる。 */
    static class SpaHandlerMapping extends AbstractHandlerMapping {

        private final ResourceHttpRequestHandler handler;

        SpaHandlerMapping(ResourceHttpRequestHandler handler) {
            this.handler = handler;
            setOrder(Ordered.LOWEST_PRECEDENCE - 10);
        }

        @Override
        protected @Nullable Object getHandlerInternal(HttpServletRequest request) {
            String path = AppPaths.pathWithinApplication(request);
            if (AppPaths.isApi(path) || AppPaths.isActuator(path)) {
                return null;
            }
            String relative = path.startsWith("/") ? path.substring(1) : path;
            request.setAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE, relative);
            return handler;
        }
    }

    /** ファイルが無ければ {@code index.html} に読み替える。 */
    static class SpaFallbackResourceResolver extends PathResourceResolver {

        @Override
        protected @Nullable Resource getResource(String resourcePath, Resource location) throws IOException {
            Resource resource = super.getResource(resourcePath, location);
            if (resource != null) {
                return resource;
            }
            Resource index = location.createRelative("index.html");
            return index.isReadable() ? index : null;
        }
    }
}
