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

import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * すべての応答に、パスに応じた {@code Cache-Control} を1つだけ付ける（PLT-004・SEC-013）。
 *
 * <p>フィルターの段階で断った応答（401・403・413 など）にも付くよう、いちばん前で付ける。
 */
public class CacheControlFilter extends OncePerRequestFilter {

    static final String NO_STORE = "no-store";
    static final String IMMUTABLE = "public, max-age=31536000, immutable";
    static final String NO_CACHE = "no-cache";

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", cacheControlFor(originalPath(request)));
        chain.doFilter(request, response);
    }

    private static String originalPath(HttpServletRequest request) {
        Object errorUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        if (errorUri instanceof String uri) {
            String context = request.getContextPath();
            return context != null && !context.isEmpty() && uri.startsWith(context)
                    ? uri.substring(context.length())
                    : uri;
        }
        return AppPaths.pathWithinApplication(request);
    }

    /** パスから {@code Cache-Control} の値を決める。 */
    public static String cacheControlFor(String path) {
        if (AppPaths.isApi(path) || AppPaths.isActuator(path)) {
            return NO_STORE;
        }
        if (AppPaths.isAssets(path)) {
            return IMMUTABLE;
        }
        return NO_CACHE;
    }
}
