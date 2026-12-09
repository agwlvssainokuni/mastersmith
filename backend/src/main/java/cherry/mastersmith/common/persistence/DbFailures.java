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

package cherry.mastersmith.common.persistence;

import java.sql.SQLException;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 内部DB の失敗の見分け（IDB-035）。例外の原因の連なりを最後までたどる。
 */
public final class DbFailures {

    private static final Set<String> LOCK_SQL_STATES = Set.of("HYT00", "40001", "55P03", "40P01");
    private static final Set<Integer> LOCK_ERROR_CODES = Set.of(50200, 40001);
    private static final Set<String> LOCK_EXCEPTION_NAMES = Set.of(
            "LockTimeoutException",
            "PessimisticLockException",
            "PessimisticLockingFailureException",
            "CannotAcquireLockException",
            "PessimisticLockException",
            "QueryTimeoutException",
            "LockAcquisitionException",
            "DeadlockLoserDataAccessException",
            "SQLTimeoutException");

    private DbFailures() {}

    /** 行の排他の失敗（待ちの上限切れ・行き詰まり）か。 */
    public static boolean isLockFailure(Throwable failure) {
        for (Throwable t : chain(failure)) {
            for (Class<?> c = t.getClass(); c != null; c = c.getSuperclass()) {
                if (LOCK_EXCEPTION_NAMES.contains(c.getSimpleName())) {
                    return true;
                }
            }
            if (t instanceof SQLException sql) {
                if (sql.getSQLState() != null && LOCK_SQL_STATES.contains(sql.getSQLState())) {
                    return true;
                }
                if (LOCK_ERROR_CODES.contains(sql.getErrorCode())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 一意の違反か（SQLState {@code 23505}）。 */
    public static boolean isUniqueViolation(Throwable failure) {
        return findSqlState(failure, "23505") != null;
    }

    /** 外部キーの違反か（SQLState {@code 23503}）。 */
    public static boolean isForeignKeyViolation(Throwable failure) {
        return findSqlState(failure, "23503") != null;
    }

    /** 一意の違反で、違反の文を大文字にして制約の名前（大文字）を含むか（IDB-004）。 */
    public static boolean isUniqueViolationOf(Throwable failure, String constraintName) {
        return violationOf(failure, "23505", constraintName);
    }

    /** 外部キーの違反で、違反の文に制約の名前を含むか。 */
    public static boolean isForeignKeyViolationOf(Throwable failure, String constraintName) {
        return violationOf(failure, "23503", constraintName);
    }

    /** データの整合の違反（一意の違反を含む）か。 */
    public static boolean isIntegrityViolation(Throwable failure) {
        for (Throwable t : chain(failure)) {
            for (Class<?> c = t.getClass(); c != null; c = c.getSuperclass()) {
                String name = c.getSimpleName();
                if (name.equals("DataIntegrityViolationException")
                        || name.equals("ConstraintViolationException") && c.getName().startsWith("org.hibernate")) {
                    return true;
                }
            }
        }
        return isUniqueViolation(failure);
    }

    private static boolean violationOf(Throwable failure, String sqlState, String constraintName) {
        String upper = constraintName.toUpperCase(Locale.ROOT);
        for (Throwable t : chain(failure)) {
            if (t instanceof SQLException sql && sqlState.equals(sql.getSQLState())) {
                String message = sql.getMessage();
                if (message != null && message.toUpperCase(Locale.ROOT).contains(upper)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static SQLException findSqlState(Throwable failure, String sqlState) {
        for (Throwable t : chain(failure)) {
            if (t instanceof SQLException sql && sqlState.equals(sql.getSQLState())) {
                return sql;
            }
        }
        return null;
    }

    private static Iterable<Throwable> chain(Throwable failure) {
        java.util.List<Throwable> list = new java.util.ArrayList<>();
        Map<Throwable, Boolean> seen = new IdentityHashMap<>();
        for (Throwable t = failure; t != null && seen.put(t, Boolean.TRUE) == null; t = t.getCause()) {
            list.add(t);
            if (t instanceof SQLException sql) {
                for (SQLException next = sql.getNextException();
                        next != null && seen.put(next, Boolean.TRUE) == null;
                        next = next.getNextException()) {
                    list.add(next);
                }
            }
        }
        return list;
    }
}
