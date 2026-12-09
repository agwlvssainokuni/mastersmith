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

package cherry.mastersmith.common.security;

import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.error.ProblemResponder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/** ログインが要る口への、有効なアクセストークンの無い要求を 401 にする（SEC-007・SEC-025）。 */
@Component
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(ProblemAuthenticationEntryPoint.class);

    private final ProblemResponder responder;
    private final AdminAreaAudit adminAreaAudit;

    public ProblemAuthenticationEntryPoint(ProblemResponder responder, AdminAreaAudit adminAreaAudit) {
        this.responder = responder;
        this.adminAreaAudit = adminAreaAudit;
    }

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        TokenFailure failure = request.getAttribute(TokenFailure.REQUEST_ATTRIBUTE) instanceof TokenFailure f
                ? f
                : TokenFailure.TOKEN_MISSING;
        log.atDebug()
                .setMessage("Authentication required")
                .addKeyValue("reason", failure.name())
                .log();
        adminAreaAudit.recordIfAdminArea(request, failure.auditReason(), null);
        responder.write(request, response, ProblemCodes.AUTHENTICATION_REQUIRED);
    }
}
