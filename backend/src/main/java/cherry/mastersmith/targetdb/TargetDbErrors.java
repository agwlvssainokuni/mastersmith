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
package cherry.mastersmith.targetdb;

import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import java.util.Set;

/** 対象DB の失敗の見分け（BIZ-017・BIZ-051）。例外の文言は読まない。 */
public final class TargetDbErrors {

    private TargetDbErrors() {}

    /** 見分けた区分。 */
    public enum Kind {
        BORROW,
        TIMEOUT,
        DISCONNECTED,
        MISSING_OBJECT,
        VALUE_TYPE,
        UNIQUE,
        FOREIGN_KEY,
        NOT_NULL,
        REJECTED,
        CONFLICT,
        OTHER
    }

    private static final Set<String> MISSING = Set.of("42P01", "42703", "42S02", "42S22");
    private static final Set<Integer> MISSING_CODES = Set.of(1146, 1054);
    private static final Set<String> VALUE_TYPE = Set.of("22P02", "22003", "22007", "22008", "42883", "22001", "22018");
    private static final Set<String> REJECTED =
            Set.of("22001", "22003", "23514", "22008", "22021", "55000", "22P02", "22007", "22018");
    private static final Set<Integer> REJECTED_CODES = Set.of(1406, 1264, 3819, 4025, 1292, 1366, 1471);
    private static final Set<String> CONFLICT = Set.of("40001", "40P01", "55P03");
    private static final Set<Integer> CONFLICT_CODES = Set.of(1213, 1205);

    /** 最初に見つかった SQLException。 */
    public static SQLException sqlException(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException s) {
                return s;
            }
        }
        return null;
    }

    public static boolean isTimeout(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLTimeoutException || c instanceof SocketTimeoutException) {
                return true;
            }
            if (c instanceof SQLException s && ("57014".equals(s.getSQLState()) || "70100".equals(s.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isDisconnect(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException s
                    && s.getSQLState() != null
                    && s.getSQLState().startsWith("08")) {
                return true;
            }
            if (c instanceof java.io.IOException) {
                return true;
            }
        }
        return false;
    }

    /** 読み取りの文の失敗の区分。 */
    public static Kind classifyRead(Throwable t) {
        if (t instanceof SQLTransientConnectionException) {
            return Kind.BORROW;
        }
        if (isTimeout(t)) {
            return Kind.TIMEOUT;
        }
        if (isDisconnect(t)) {
            return Kind.DISCONNECTED;
        }
        SQLException s = sqlException(t);
        if (s == null) {
            return Kind.OTHER;
        }
        String state = s.getSQLState();
        if ((state != null && MISSING.contains(state)) || MISSING_CODES.contains(s.getErrorCode())) {
            return Kind.MISSING_OBJECT;
        }
        if ((state != null && VALUE_TYPE.contains(state))
                || ("HY000".equals(state) && (s.getErrorCode() == 1366 || s.getErrorCode() == 1525))) {
            return Kind.VALUE_TYPE;
        }
        return Kind.OTHER;
    }

    /** 書き込みの文の失敗の区分。 */
    public static Kind classifyWrite(Throwable t) {
        if (isTimeout(t)) {
            return Kind.TIMEOUT;
        }
        if (isDisconnect(t)) {
            return Kind.DISCONNECTED;
        }
        SQLException s = sqlException(t);
        if (s == null) {
            return Kind.OTHER;
        }
        String state = s.getSQLState() == null ? "" : s.getSQLState();
        int code = s.getErrorCode();
        if (state.equals("23505") || code == 1062) {
            return Kind.UNIQUE;
        }
        if (state.equals("23503") || code == 1452 || code == 1451) {
            return Kind.FOREIGN_KEY;
        }
        if (state.equals("23502") || code == 1048 || code == 1364) {
            return Kind.NOT_NULL;
        }
        if (MISSING.contains(state) || MISSING_CODES.contains(code)) {
            return Kind.MISSING_OBJECT;
        }
        if (CONFLICT.contains(state) || CONFLICT_CODES.contains(code)) {
            return Kind.CONFLICT;
        }
        if (REJECTED.contains(state) || REJECTED_CODES.contains(code)) {
            return Kind.REJECTED;
        }
        return Kind.OTHER;
    }
}
