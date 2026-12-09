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
package cherry.mastersmith.business;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.targetdb.TargetConnections;
import cherry.mastersmith.targetdb.TargetDbErrors;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 対象DB の読み取りの失敗の写し（BIZ-017）。名前・値・例外の文言をログに出さない。 */
public final class TargetDbFailures {

    private static final Logger log = LoggerFactory.getLogger(TargetDbFailures.class);

    private TargetDbFailures() {}

    static void warn(String purpose, String reason, Throwable e) {
        SQLException s = e == null ? null : TargetDbErrors.sqlException(e);
        log.atWarn()
                .setMessage("対象DB の読み取りに失敗しました")
                .addKeyValue("purpose", purpose)
                .addKeyValue("reason", reason)
                .addKeyValue("sqlState", s == null ? null : s.getSQLState())
                .addKeyValue("vendorCode", s == null ? null : s.getErrorCode())
                .addKeyValue("exceptionClass", e == null ? null : e.getClass().getName())
                .log();
    }

    /** 読み取りの設定が無い・使えない。 */
    public static ApiException unconfigured(String purpose) {
        warn(purpose, "UNCONFIGURED", null);
        return BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE);
    }

    /** 読み取りの失敗を応答に写す。時間切れ・断絶の接続はプールへ戻さない。 */
    public static RuntimeException read(
            String purpose,
            Throwable e,
            Connection connection,
            TargetConnections connections,
            boolean definitionChanged) {
        if (e instanceof RowValues.UnreadableValueException) {
            warn(purpose, "UNREADABLE_VALUE", e);
            return BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_MISMATCH);
        }
        TargetDbErrors.Kind kind = TargetDbErrors.classifyRead(e);
        if ((kind == TargetDbErrors.Kind.TIMEOUT || kind == TargetDbErrors.Kind.DISCONNECTED) && connection != null) {
            connections.evict(connection);
        }
        warn(purpose, kind.name(), e);
        return switch (kind) {
            case BORROW, DISCONNECTED -> BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE);
            case TIMEOUT -> BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_TIMEOUT);
            case MISSING_OBJECT -> BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_MISMATCH);
            case VALUE_TYPE -> BusinessErrors.validation(List.of(), definitionChanged);
            default -> new TargetDbFailureException();
        };
    }
}
