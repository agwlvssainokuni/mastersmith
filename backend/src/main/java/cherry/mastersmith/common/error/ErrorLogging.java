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

import cherry.mastersmith.common.persistence.DbFailures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** エラー応答に変えたときのログ（ERR-015）。変えた1か所で1件だけ出す。 */
public final class ErrorLogging {

    private static final Logger log = LoggerFactory.getLogger(ErrorLogging.class);
    static final String MESSAGE = "Request failed";

    private ErrorLogging() {}

    /** 想定内の失敗（4xx・業務エラー）: WARN、スタックトレースなし。 */
    public static void expected(String code, int status, Throwable failure) {
        var event = log.atWarn().setMessage(MESSAGE).addKeyValue("code", code).addKeyValue("status", status);
        if (failure != null) {
            event.addKeyValue("exceptionType", failure.getClass().getName());
        }
        event.log();
    }

    /** 想定外の失敗（5xx）: ERROR。排他の失敗・一意の違反は例外の文とスタックトレースを出さない。 */
    public static void unexpected(String code, int status, Throwable failure) {
        if (failure != null && (DbFailures.isLockFailure(failure) || DbFailures.isIntegrityViolation(failure))) {
            log.atError()
                    .setMessage(MESSAGE)
                    .addKeyValue("code", code)
                    .addKeyValue("status", status)
                    .addKeyValue("exceptionClass", failure.getClass().getName())
                    .log();
            return;
        }
        log.atError()
                .setMessage(MESSAGE)
                .addKeyValue("code", code)
                .addKeyValue("status", status)
                .setCause(failure)
                .log();
    }
}
