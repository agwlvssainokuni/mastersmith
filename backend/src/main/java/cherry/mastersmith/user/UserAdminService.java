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
package cherry.mastersmith.user;

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.auth.RefreshTokenRepository;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.common.persistence.JdbcTimes;
import cherry.mastersmith.common.persistence.RowLocks;
import cherry.mastersmith.common.web.PageParam;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 利用者の管理（USR-033〜042）。 */
@Service
public class UserAdminService {

    private static final Logger log = LoggerFactory.getLogger(UserAdminService.class);

    /** 5つの操作。 */
    public enum Operation {
        GRANT_ADMIN(AuditEventType.USER_ADMIN_GRANTED),
        REVOKE_ADMIN(AuditEventType.USER_ADMIN_REVOKED),
        SUSPEND(AuditEventType.USER_SUSPENDED),
        RESUME(AuditEventType.USER_RESUMED),
        RESET_LOGIN_FAILURES(AuditEventType.LOGIN_FAILURES_RESET);

        final AuditEventType auditType;

        Operation(AuditEventType auditType) {
            this.auditType = auditType;
        }
    }

    /** 一覧の1行（USR-034 の 11 項目）。 */
    public record UserRow(
            long userId,
            String email,
            String displayName,
            String language,
            boolean admin,
            boolean suspended,
            boolean locked,
            String lockedUntil,
            boolean resettable,
            String registeredAt,
            boolean self) {
        @Override
        public String toString() {
            return "UserRow[userId=" + userId + "]";
        }
    }

    /** 一覧の1ページ。 */
    public record UserPage(List<UserRow> items, int page, int size, long total) {}

    /** 排他つきで読んだ利用者の状態。 */
    record LockedUser(long userId, boolean admin, boolean suspended) {
        boolean activeAdmin() {
            return admin && !suspended;
        }
    }

    /** 拒否（監査の理由と応答の code）。 */
    record Rejection(AuditFailureReason reason, String code) {}

    /** 排他を待てなかった。 */
    static final class BusyException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        BusyException() {
            super(null, null, false, false);
        }
    }

    private final JdbcClient jdbc;
    private final RowLocks rowLocks;
    private final RefreshTokenRepository refreshTokens;
    private final AuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;

    public UserAdminService(
            JdbcClient jdbc,
            RowLocks rowLocks,
            RefreshTokenRepository refreshTokens,
            AuditRecorder audit,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.rowLocks = rowLocks;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    /** 利用者の一覧（USR-033）。件数・行・ロックの判定を1つの読み取りのトランザクションで読む。 */
    public UserPage list(long actorId, int page, String query) {
        Instant now = clock.instant();
        String where;
        Object[] params;
        if (query.isEmpty()) {
            where = "";
            params = new Object[0];
        } else {
            String pattern = "%" + escapeLike(query.toLowerCase(Locale.ROOT)) + "%";
            where = " WHERE LOWER(u.email) LIKE ? ESCAPE '\\' OR LOWER(u.display_name) LIKE ? ESCAPE '\\'";
            params = new Object[] {pattern, pattern};
        }
        return readTx.execute(status -> {
            long total = jdbc.sql("SELECT COUNT(*) FROM users u" + where)
                    .params(params)
                    .query(Long.class)
                    .single();
            Object[] pageParams = new Object[params.length + 1];
            System.arraycopy(params, 0, pageParams, 0, params.length);
            pageParams[params.length] = PageParam.offset(page);
            List<UserRow> items = jdbc.sql("SELECT u.user_id, u.email, u.display_name, u.language, u.admin_flag,"
                            + " u.suspended, u.created_at, s.consecutive_failures, s.locked_until"
                            + " FROM users u LEFT JOIN login_attempt_states s ON s.subject_id = u.user_id"
                            + where
                            + " ORDER BY u.created_at, u.user_id OFFSET ? ROWS FETCH NEXT " + PageParam.SIZE
                            + " ROWS ONLY")
                    .params(pageParams)
                    .query((rs, n) -> {
                        Instant lockedUntil = JdbcTimes.fromDb(rs, "locked_until");
                        int failures = rs.getInt("consecutive_failures");
                        boolean locked = lockedUntil != null && now.isBefore(lockedUntil);
                        long userId = rs.getLong("user_id");
                        return new UserRow(
                                userId,
                                rs.getString("email"),
                                rs.getString("display_name"),
                                rs.getString("language"),
                                rs.getBoolean("admin_flag"),
                                rs.getBoolean("suspended"),
                                locked,
                                locked ? lockedUntil.toString() : null,
                                failures >= 1 || lockedUntil != null,
                                JdbcTimes.fromDb(rs, "created_at").toString(),
                                userId == actorId);
                    })
                    .list();
            return new UserPage(items, page, PageParam.SIZE, total);
        });
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** 氏名と言語を変える（USR-035）。 */
    public void updateProfile(long userId, String displayName, String language) {
        Integer updated =
                tx.execute(status -> jdbc.sql("UPDATE users SET display_name = ?, language = ? WHERE user_id = ?")
                        .params(displayName, language, userId)
                        .update());
        if (updated == null || updated == 0) {
            throw new ApiException(ProblemCodes.USER_NOT_FOUND);
        }
    }

    /** 5つの操作（USR-036〜042）。 */
    public void operate(Operation operation, long actorId, long targetId) {
        Rejection rejection;
        try {
            rejection = tx.execute(status -> switch (operation) {
                case GRANT_ADMIN, REVOKE_ADMIN, SUSPEND -> adminFlagOrSuspend(operation, actorId, targetId);
                case RESUME -> resume(actorId, targetId);
                case RESET_LOGIN_FAILURES -> resetLoginFailures(actorId, targetId);
            });
        } catch (BusyException e) {
            throw new ApiException(ProblemCodes.USER_ADMIN_BUSY);
        } catch (RuntimeException e) {
            if (DbFailures.isLockFailure(e)) {
                throw new ApiException(ProblemCodes.USER_ADMIN_BUSY);
            }
            throw e;
        }
        if (rejection != null) {
            throw new ApiException(rejection.code());
        }
    }

    private Rejection adminFlagOrSuspend(Operation operation, long actorId, long targetId) {
        Map<Long, LockedUser> rows = lock(() -> {
            Map<Long, LockedUser> map = new LinkedHashMap<>();
            jdbc.sql("SELECT user_id, admin_flag, suspended FROM users WHERE admin_flag = TRUE OR user_id = ?"
                            + " ORDER BY user_id FOR UPDATE")
                    .param(targetId)
                    .query((rs, n) -> new LockedUser(
                            rs.getLong("user_id"), rs.getBoolean("admin_flag"), rs.getBoolean("suspended")))
                    .list()
                    .forEach(u -> map.put(u.userId(), u));
            return map;
        });
        LockedUser target = rows.get(targetId);
        if (target == null) {
            return reject(operation, actorId, targetId, AuditFailureReason.USER_NOT_FOUND, ProblemCodes.USER_NOT_FOUND);
        }
        if (targetId == actorId) {
            return reject(
                    operation,
                    actorId,
                    targetId,
                    AuditFailureReason.SELF_OPERATION,
                    ProblemCodes.USER_ADMIN_SELF_OPERATION);
        }
        if (operation != Operation.SUSPEND && target.suspended()) {
            return reject(
                    operation,
                    actorId,
                    targetId,
                    AuditFailureReason.TARGET_SUSPENDED,
                    ProblemCodes.USER_ADMIN_TARGET_SUSPENDED);
        }
        boolean noChange = switch (operation) {
            case GRANT_ADMIN -> target.admin();
            case REVOKE_ADMIN -> !target.admin();
            default -> target.suspended();
        };
        if (noChange) {
            return reject(
                    operation, actorId, targetId, AuditFailureReason.NO_CHANGE, ProblemCodes.USER_ADMIN_NO_CHANGE);
        }
        if (operation != Operation.GRANT_ADMIN && target.activeAdmin()) {
            long active = rows.values().stream().filter(LockedUser::activeAdmin).count();
            if (active <= 1) {
                return reject(
                        operation,
                        actorId,
                        targetId,
                        AuditFailureReason.LAST_ACTIVE_ADMIN,
                        ProblemCodes.USER_ADMIN_LAST_ADMIN);
            }
        }
        LockedUser actor = rows.get(actorId);
        if (actor == null || !actor.activeAdmin()) {
            return reject(operation, actorId, targetId, AuditFailureReason.NOT_ADMIN, ProblemCodes.ACCESS_DENIED);
        }
        switch (operation) {
            case GRANT_ADMIN ->
                jdbc.sql("UPDATE users SET admin_flag = TRUE WHERE user_id = ?")
                        .param(targetId)
                        .update();
            case REVOKE_ADMIN ->
                jdbc.sql("UPDATE users SET admin_flag = FALSE WHERE user_id = ?")
                        .param(targetId)
                        .update();
            default -> {
                jdbc.sql("UPDATE users SET suspended = TRUE WHERE user_id = ?")
                        .param(targetId)
                        .update();
                try {
                    refreshTokens.revokeAllForUser(targetId, clock.instant());
                } catch (RuntimeException e) {
                    if (DbFailures.isLockFailure(e)) {
                        log.atWarn()
                                .setMessage("行の排他を取れませんでした")
                                .addKeyValue("lockKind", "REFRESH_TOKEN_ROWS")
                                .addKeyValue("exceptionClass", e.getClass().getName())
                                .log();
                        throw new BusyException();
                    }
                    throw e;
                }
            }
        }
        succeed(operation, actorId, targetId);
        return null;
    }

    private Rejection resume(long actorId, long targetId) {
        Optional<LockedUser> target =
                lock(() -> jdbc.sql("SELECT user_id, admin_flag, suspended FROM users WHERE user_id = ? FOR UPDATE")
                        .param(targetId)
                        .query((rs, n) -> new LockedUser(
                                rs.getLong("user_id"), rs.getBoolean("admin_flag"), rs.getBoolean("suspended")))
                        .optional());
        if (target.isEmpty()) {
            return reject(
                    Operation.RESUME,
                    actorId,
                    targetId,
                    AuditFailureReason.USER_NOT_FOUND,
                    ProblemCodes.USER_NOT_FOUND);
        }
        if (targetId == actorId) {
            return reject(
                    Operation.RESUME,
                    actorId,
                    targetId,
                    AuditFailureReason.SELF_OPERATION,
                    ProblemCodes.USER_ADMIN_SELF_OPERATION);
        }
        if (!target.get().suspended()) {
            return reject(
                    Operation.RESUME,
                    actorId,
                    targetId,
                    AuditFailureReason.NO_CHANGE,
                    ProblemCodes.USER_ADMIN_NO_CHANGE);
        }
        if (!actorIsActiveAdmin(actorId)) {
            return reject(
                    Operation.RESUME, actorId, targetId, AuditFailureReason.NOT_ADMIN, ProblemCodes.ACCESS_DENIED);
        }
        jdbc.sql("UPDATE users SET suspended = FALSE WHERE user_id = ?")
                .param(targetId)
                .update();
        succeed(Operation.RESUME, actorId, targetId);
        return null;
    }

    private Rejection resetLoginFailures(long actorId, long targetId) {
        boolean exists = jdbc.sql("SELECT COUNT(*) FROM users WHERE user_id = ?")
                        .param(targetId)
                        .query(Long.class)
                        .single()
                > 0;
        if (!exists) {
            return reject(
                    Operation.RESET_LOGIN_FAILURES,
                    actorId,
                    targetId,
                    AuditFailureReason.USER_NOT_FOUND,
                    ProblemCodes.USER_NOT_FOUND);
        }
        Optional<Boolean> resettable = lock(() -> jdbc.sql("SELECT consecutive_failures, locked_until"
                        + " FROM login_attempt_states WHERE subject_id = ? FOR UPDATE")
                .param(targetId)
                .query((rs, n) -> rs.getInt("consecutive_failures") >= 1 || rs.getObject("locked_until") != null)
                .optional());
        if (resettable.isEmpty() || !resettable.get()) {
            return reject(
                    Operation.RESET_LOGIN_FAILURES,
                    actorId,
                    targetId,
                    AuditFailureReason.NO_CHANGE,
                    ProblemCodes.USER_ADMIN_NO_CHANGE);
        }
        if (!actorIsActiveAdmin(actorId)) {
            return reject(
                    Operation.RESET_LOGIN_FAILURES,
                    actorId,
                    targetId,
                    AuditFailureReason.NOT_ADMIN,
                    ProblemCodes.ACCESS_DENIED);
        }
        jdbc.sql("UPDATE login_attempt_states SET consecutive_failures = 0, locked_until = NULL WHERE subject_id = ?")
                .param(targetId)
                .update();
        succeed(Operation.RESET_LOGIN_FAILURES, actorId, targetId);
        return null;
    }

    private boolean actorIsActiveAdmin(long actorId) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE user_id = ? AND admin_flag = TRUE AND suspended = FALSE")
                        .param(actorId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    private <T> T lock(java.util.function.Supplier<T> action) {
        try {
            return rowLocks.withLockTimeout(action);
        } catch (RuntimeException e) {
            if (DbFailures.isLockFailure(e)) {
                log.atWarn()
                        .setMessage("行の排他を取れませんでした")
                        .addKeyValue("lockKind", "USER_ROWS")
                        .addKeyValue("exceptionClass", e.getClass().getName())
                        .log();
                throw new BusyException();
            }
            throw e;
        }
    }

    private Rejection reject(Operation operation, long actorId, long targetId, AuditFailureReason reason, String code) {
        audit.record(AuditEvent.builder(operation.auditType, AuditResult.FAILURE)
                .actorUserId(actorId)
                .targetUserId(targetId)
                .failureReason(reason));
        return new Rejection(reason, code);
    }

    private void succeed(Operation operation, long actorId, long targetId) {
        audit.record(AuditEvent.builder(operation.auditType, AuditResult.SUCCESS)
                .actorUserId(actorId)
                .targetUserId(targetId));
    }
}
