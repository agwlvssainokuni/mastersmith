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
package cherry.mastersmith.audit;

import cherry.mastersmith.common.text.CodePoints;
import cherry.mastersmith.common.web.TraceIds;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 監査の行を内部DB に追記する（SEC-019）。
 *
 * <ul>
 *   <li>トランザクションの中で呼ばれたら、確定の後に記録する（巻き戻ったら記録しない）。外ならその場で記録する。
 *   <li>記録は別の新しいトランザクションで行う。失敗は元の操作の結果を変えず、ERROR を1件出す。再試行しない。
 *   <li>200 ミリ秒を超えたら WARN を1件出す。
 * </ul>
 */
@Component
public class AuditRecorder {

    private static final Logger log = LoggerFactory.getLogger(AuditRecorder.class);

    static final String FAILURE_MESSAGE = "監査イベントの記録に失敗しました";
    static final String SLOW_MESSAGE = "監査イベントの記録に時間がかかりました";
    static final String SYSTEM_SOURCE_IP = "system";
    static final int EMAIL_MAX = 254;
    static final int USER_AGENT_MAX = 512;
    static final int REQUEST_PATH_MAX = 512;
    static final long SLOW_MILLIS = 200;

    private static final String INSERT = "INSERT INTO audit_events (occurred_at, event_type, result, entered_email,"
            + " failure_reason, source_ip, user_agent, request_path, trace_id, actor_user_id, dsl_hash, dsl_source,"
            + " rejection_kind, target_user_id, target_invitation_id, target_role_id, target_group_id, detail,"
            + " target_schema, target_table, work_role_id)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final TraceIds traceIds;

    public AuditRecorder(
            JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager, Clock clock, TraceIds traceIds) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.traceIds = traceIds;
    }

    /** 監査の行を記録する（トランザクションの中なら確定の後）。 */
    public void record(AuditEvent.Builder builder) {
        AuditEvent event = complete(builder);
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    write(event);
                }
            });
        } else {
            write(event);
        }
    }

    /** 監査の行をその場で記録する（トランザクションの状態によらない）。 */
    public void recordNow(AuditEvent.Builder builder) {
        write(complete(builder));
    }

    AuditEvent complete(AuditEvent.Builder b) {
        try {
            if (b.system) {
                b.sourceIp = SYSTEM_SOURCE_IP;
            } else {
                HttpServletRequest request = currentRequest();
                if (request != null) {
                    b.sourceIp = request.getRemoteAddr();
                    b.userAgent = request.getHeader(HttpHeaders.USER_AGENT);
                    b.traceId = traceIds.current();
                }
                if (b.sourceIp == null) {
                    b.sourceIp = SYSTEM_SOURCE_IP;
                }
            }
            b.enteredEmail = CodePoints.truncate(b.enteredEmail, EMAIL_MAX);
            b.userAgent = CodePoints.truncate(b.userAgent, USER_AGENT_MAX);
            b.requestPath = CodePoints.truncate(b.requestPath, REQUEST_PATH_MAX);
        } catch (RuntimeException e) {
            // 行の組み立ての失敗も元の操作を変えない（書き込みの段で ERROR を出す）
        }
        return b.build(Instant.now(clock));
    }

    private static HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
    }

    void write(AuditEvent e) {
        long start = System.nanoTime();
        try {
            transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update(INSERT, ps -> {
                ps.setTimestamp(1, Timestamp.from(e.occurredAt()));
                ps.setString(2, e.eventType().name());
                ps.setString(3, e.result().name());
                ps.setString(4, e.enteredEmail());
                ps.setString(5, e.failureReason());
                ps.setString(6, e.sourceIp());
                ps.setString(7, e.userAgent());
                ps.setString(8, e.requestPath());
                ps.setString(9, e.traceId());
                setLong(ps, 10, e.actorUserId());
                ps.setString(11, e.dslHash());
                ps.setString(12, e.dslSource());
                ps.setString(13, e.rejectionKind());
                setLong(ps, 14, e.targetUserId());
                setLong(ps, 15, e.targetInvitationId());
                setLong(ps, 16, e.targetRoleId());
                setLong(ps, 17, e.targetGroupId());
                ps.setString(18, e.detail());
                ps.setString(19, e.targetSchema());
                ps.setString(20, e.targetTable());
                setLong(ps, 21, e.workRoleId());
            }));
        } catch (RuntimeException | Error failure) {
            logFailure(e, failure);
            return;
        }
        long elapsed = (System.nanoTime() - start) / 1_000_000L;
        if (elapsed > SLOW_MILLIS) {
            log.atWarn()
                    .setMessage(SLOW_MESSAGE)
                    .addKeyValue("auditEventType", e.eventType().name())
                    .addKeyValue("elapsedMs", elapsed)
                    .log();
        }
    }

    private static void setLong(java.sql.PreparedStatement ps, int index, Long value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIGINT);
        } else {
            ps.setLong(index, value);
        }
    }

    private static void logFailure(AuditEvent e, Throwable failure) {
        LoggingEventBuilder event = log.atError().setMessage(FAILURE_MESSAGE);
        event.addKeyValue(
                "auditEventType", e.eventType() == null ? null : e.eventType().name());
        event.addKeyValue("result", e.result() == null ? null : e.result().name());
        addIfPresent(event, "failureReason", e.failureReason());
        addIfPresent(event, "enteredEmail", e.enteredEmail());
        addIfPresent(event, "sourceIp", e.sourceIp());
        addIfPresent(event, "userAgent", e.userAgent());
        addIfPresent(event, "requestPath", e.requestPath());
        addIfPresent(event, "traceId", e.traceId());
        addIfPresent(event, "actorUserId", e.actorUserId());
        addIfPresent(event, "dslHash", e.dslHash());
        addIfPresent(event, "dslSource", e.dslSource());
        addIfPresent(event, "rejectionKind", e.rejectionKind());
        addIfPresent(event, "targetUserId", e.targetUserId());
        addIfPresent(event, "targetInvitationId", e.targetInvitationId());
        addIfPresent(event, "targetRoleId", e.targetRoleId());
        addIfPresent(event, "targetGroupId", e.targetGroupId());
        boolean business = e.eventType() != null && e.eventType().name().startsWith("BUSINESS_ROW_");
        if (!business) {
            addIfPresent(event, "detail", e.detail());
        }
        addIfPresent(event, "targetSchema", e.targetSchema());
        addIfPresent(event, "targetTable", e.targetTable());
        addIfPresent(event, "workRoleId", e.workRoleId());
        if (business) {
            // 主キーの値の代わりに、主キーのカラムの数と切り詰めの有無だけを載せる（SEC-019・BIZ-054）
            addIfPresent(event, "primaryKeyColumnCount", e.primaryKeyColumnCount());
            addIfPresent(event, "keyTruncated", e.keyTruncated());
        }
        event.addKeyValue("exceptionType", failure.getClass().getName());
        if (!business) {
            event.setCause(failure);
        }
        event.log();
    }

    private static void addIfPresent(LoggingEventBuilder event, String key, Object value) {
        if (value != null) {
            event.addKeyValue(key, value);
        }
    }
}
