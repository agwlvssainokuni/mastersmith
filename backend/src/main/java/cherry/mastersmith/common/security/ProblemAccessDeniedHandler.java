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

import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.error.ProblemResponder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** 権限の足りない要求を 403 にする（SEC-008・SEC-025）。 */
@Component
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemAccessDeniedHandler.class);

    private final ProblemResponder responder;
    private final AdminAreaAudit adminAreaAudit;

    public ProblemAccessDeniedHandler(ProblemResponder responder, AdminAreaAudit adminAreaAudit) {
        this.responder = responder;
        this.adminAreaAudit = adminAreaAudit;
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException)
            throws IOException {
        log.atWarn()
                .setMessage("Access denied")
                .addKeyValue("code", ProblemCodes.ACCESS_DENIED)
                .log();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user
                ? user.email()
                : null;
        adminAreaAudit.recordIfAdminArea(request, AuditFailureReason.NOT_ADMIN, email);
        responder.write(request, response, ProblemCodes.ACCESS_DENIED);
    }
}
