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

package cherry.mastersmith.common.error;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * アプリの処理の外で起きて {@code /error} に回ったエラーも、同じ形のエラー応答にする（ERR-014）。どのメソッドでも同じ応答を返す。
 */
@Controller
public class ProblemErrorController implements ErrorController {

    private static final Logger log = LoggerFactory.getLogger(ProblemErrorController.class);

    private static final Map<Integer, String> CODES = Map.of(
            400, ProblemCodes.MALFORMED_REQUEST,
            404, ProblemCodes.NOT_FOUND,
            405, ProblemCodes.METHOD_NOT_ALLOWED,
            406, ProblemCodes.NOT_ACCEPTABLE,
            413, ProblemCodes.PAYLOAD_TOO_LARGE,
            415, ProblemCodes.UNSUPPORTED_MEDIA_TYPE);

    private final ProblemResponder responder;

    public ProblemErrorController(ProblemResponder responder) {
        this.responder = responder;
    }

    @RequestMapping("/error")
    public void error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Object statusAttribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int forwarded = statusAttribute instanceof Integer i ? i : -1;
        String code = CODES.getOrDefault(forwarded, ProblemCodes.INTERNAL_ERROR);
        int status = responder.catalog().get(code).status();
        Object exception = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        Throwable cause = exception instanceof Throwable t ? t : null;
        if (status >= 500) {
            log.atError()
                    .setMessage(ErrorLogging.MESSAGE)
                    .addKeyValue("code", code)
                    .addKeyValue("status", status)
                    .setCause(cause)
                    .log();
        } else {
            log.atWarn()
                    .setMessage(ErrorLogging.MESSAGE)
                    .addKeyValue("code", code)
                    .addKeyValue("status", status)
                    .log();
        }
        responder.write(request, response, code, null, Map.of());
    }
}
