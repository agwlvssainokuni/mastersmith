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
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.RequestRejectedHandler;

/**
 * 正規化されていないパスなどを、どの道より先に 400 / REQUEST_REJECTED で断る（SEC-009）。断ったパスはログに出さず、監査にも残さない。
 */
public class ProblemRequestRejectedHandler implements RequestRejectedHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemRequestRejectedHandler.class);

    private final ProblemResponder responder;
    private final SecurityHeaders securityHeaders;

    public ProblemRequestRejectedHandler(ProblemResponder responder, SecurityHeaders securityHeaders) {
        this.responder = responder;
        this.securityHeaders = securityHeaders;
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, RequestRejectedException requestRejectedException)
            throws IOException {
        log.atWarn()
                .setMessage("Request rejected")
                .addKeyValue("code", ProblemCodes.REQUEST_REJECTED)
                .log();
        securityHeaders.apply(response);
        responder.write(request, response, ProblemCodes.REQUEST_REJECTED);
    }
}
