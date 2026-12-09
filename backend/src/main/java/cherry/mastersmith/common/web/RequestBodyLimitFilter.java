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

import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.error.ProblemResponder;
import cherry.mastersmith.common.error.RequestBodyTooLargeException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 要求の本文の大きさの上限（SEC-014）。認証と認可の後に置く。
 *
 * <ul>
 *   <li>{@code Content-Length} が上限を超えていれば本文を読まずに 413。上限ちょうどは受け付ける。
 *   <li>{@code Content-Length} が無いときは読んだ量を数え、超えた時点で読むのをやめて 413。
 * </ul>
 */
public class RequestBodyLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestBodyLimitFilter.class);

    static final long TABLE_READ_LIMIT = 65_536L;
    static final long TABLE_WRITE_LIMIT = 4_194_304L;

    private static final Set<String> TABLE_READ_PATHS = Set.of(
            "/api/tables/definition",
            "/api/tables/rows/search",
            "/api/tables/rows/get",
            "/api/tables/rows/delete",
            "/api/tables/reference/rows");

    /** 道ごとの上限。 */
    public record Limit(long maxBytes, String code) {}

    private final long defaultLimit;
    private final long dslLimit;
    private final long roleTransferLimit;
    private final ProblemResponder responder;
    private final List<RequestBodyRejectionListener> listeners;

    public RequestBodyLimitFilter(
            long defaultLimit,
            long dslLimit,
            long roleTransferLimit,
            ProblemResponder responder,
            List<RequestBodyRejectionListener> listeners) {
        if (roleTransferLimit < 1) {
            throw new IllegalArgumentException("mastersmith.role-transfer.max-bytes must be at least 1");
        }
        this.defaultLimit = defaultLimit;
        this.dslLimit = dslLimit;
        this.roleTransferLimit = roleTransferLimit;
        this.responder = responder;
        this.listeners = List.copyOf(listeners);
    }

    /** メソッドとパスの完全一致で上限を決める。 */
    public Limit limitFor(String method, String path) {
        if ("POST".equals(method)) {
            if ("/api/admin/dsl/preview".equals(path)) {
                return new Limit(dslLimit, ProblemCodes.DSL_TOO_LARGE);
            }
            if ("/api/admin/role-transfer/check".equals(path) || "/api/admin/role-transfer/apply".equals(path)) {
                return new Limit(roleTransferLimit, ProblemCodes.PAYLOAD_TOO_LARGE);
            }
            if (TABLE_READ_PATHS.contains(path)) {
                return new Limit(TABLE_READ_LIMIT, ProblemCodes.PAYLOAD_TOO_LARGE);
            }
        }
        if (("POST".equals(method) || "PATCH".equals(method)) && "/api/tables/rows".equals(path)) {
            return new Limit(TABLE_WRITE_LIMIT, ProblemCodes.PAYLOAD_TOO_LARGE);
        }
        return new Limit(defaultLimit, ProblemCodes.PAYLOAD_TOO_LARGE);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Limit limit = limitFor(request.getMethod(), AppPaths.pathWithinApplication(request));
        long contentLength = request.getContentLengthLong();
        if (contentLength > limit.maxBytes()) {
            reject(request, contentLength, limit);
            responder.write(request, response, limit.code(), null, Map.of());
            return;
        }
        if (contentLength < 0) {
            chain.doFilter(new LimitedRequest(request, limit), response);
            return;
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletRequest request, long contentLength, Limit limit) {
        int status = responder.catalog().get(limit.code()).status();
        log.atWarn()
                .setMessage("Request body too large")
                .addKeyValue("code", limit.code())
                .addKeyValue("status", status)
                .addKeyValue("contentLength", contentLength)
                .addKeyValue("maxBytes", limit.maxBytes())
                .log();
        for (RequestBodyRejectionListener listener : listeners) {
            try {
                listener.onRejected(request, limit.code());
            } catch (RuntimeException e) {
                // 知らせの受け取りが失敗しても応答は変えない
            }
        }
    }

    /** 読んだ量を数え、上限を超えたら読むのをやめる要求。 */
    private final class LimitedRequest extends HttpServletRequestWrapper {

        private final Limit limit;
        private ServletInputStream stream;
        private boolean rejected;

        LimitedRequest(HttpServletRequest request, Limit limit) {
            super(request);
            this.limit = limit;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                ServletInputStream delegate = super.getInputStream();
                stream = new ServletInputStream() {
                    private long count;

                    private void add(long n) throws RequestBodyTooLargeException {
                        if (n > 0) {
                            count += n;
                            if (count > limit.maxBytes()) {
                                if (!rejected) {
                                    rejected = true;
                                    reject((HttpServletRequest) getRequest(), -1, limit);
                                }
                                throw new RequestBodyTooLargeException(limit.code());
                            }
                        }
                    }

                    @Override
                    public int read() throws IOException {
                        int b = delegate.read();
                        if (b >= 0) {
                            add(1);
                        }
                        return b;
                    }

                    @Override
                    public int read(byte[] buffer, int offset, int length) throws IOException {
                        int n = delegate.read(buffer, offset, length);
                        add(n);
                        return n;
                    }

                    @Override
                    public boolean isFinished() {
                        return delegate.isFinished();
                    }

                    @Override
                    public boolean isReady() {
                        return delegate.isReady();
                    }

                    @Override
                    public void setReadListener(ReadListener readListener) {
                        delegate.setReadListener(readListener);
                    }
                };
            }
            return stream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String encoding = getCharacterEncoding();
            Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }
}
