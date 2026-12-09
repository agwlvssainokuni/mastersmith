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
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 転送元のヘッダー（標準の {@code Forwarded}、または {@code X-Forwarded-*}）を要求に反映する（PLT-025・SEC-015）。
 *
 * <p>{@code Forwarded} があればそれを、無ければ {@code X-Forwarded-*} を使う。{@code X-Forwarded-Prefix} は使わない。
 */
public class TrustedForwardedHeaderFilter extends OncePerRequestFilter {

    private final ForwardedHeaderFilter standard = create(true);
    private final ForwardedHeaderFilter alternative = create(false);

    private static ForwardedHeaderFilter create(boolean useStandardHeader) {
        ForwardedHeaderFilter filter = new ForwardedHeaderFilter(useStandardHeader);
        filter.setUseForwardedPrefix(false);
        return filter;
    }

    /** エラーの転送（{@code /error}）でも反映する。コンテナは元の（包む前の）要求で転送するため（ERR-002・ERR-014）。 */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /** 非同期の処理の続き（ASYNC の転送）でも反映する。 */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    /** 要求の処理の中で起きたエラーの転送（入れ子）でも反映する。 */
    @Override
    protected void doFilterNestedErrorDispatch(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        doFilterInternal(request, response, chain);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ForwardedHeaderFilter delegate = request.getHeader("Forwarded") != null ? standard : alternative;
        delegate.doFilter(request, response, chain);
    }
}
