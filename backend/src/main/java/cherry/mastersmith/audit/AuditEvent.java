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

import java.time.Instant;

/**
 * 監査の行（SEC-020）。列の名前は {@code audit_events}（IDB-012）に合わせる。
 *
 * <p>{@code primaryKeyColumnCount}・{@code keyTruncated} は列に書かない。業務データの操作の行の記録に失敗したときの ERROR に、
 * {@code detail}（主キーの値）の代わりに載せる（SEC-019）。
 */
public record AuditEvent(
        Instant occurredAt,
        AuditEventType eventType,
        AuditResult result,
        String enteredEmail,
        String failureReason,
        String sourceIp,
        String userAgent,
        String requestPath,
        String traceId,
        Long actorUserId,
        String dslHash,
        String dslSource,
        String rejectionKind,
        Long targetUserId,
        Long targetInvitationId,
        Long targetRoleId,
        Long targetGroupId,
        String detail,
        String targetSchema,
        String targetTable,
        Long workRoleId,
        Integer primaryKeyColumnCount,
        Boolean keyTruncated) {

    /** 種類と結果から作り始める。 */
    public static Builder builder(AuditEventType eventType, AuditResult result) {
        return new Builder(eventType, result);
    }

    /** 監査の行の組み立て。要求から取れる項目（接続元 IP・User-Agent・トレースID）は記録の時に埋める。 */
    public static final class Builder {
        final AuditEventType eventType;
        final AuditResult result;
        String enteredEmail;
        String failureReason;
        String sourceIp;
        String userAgent;
        String requestPath;
        String traceId;
        Long actorUserId;
        String dslHash;
        String dslSource;
        String rejectionKind;
        Long targetUserId;
        Long targetInvitationId;
        Long targetRoleId;
        Long targetGroupId;
        String detail;
        String targetSchema;
        String targetTable;
        Long workRoleId;
        Integer primaryKeyColumnCount;
        Boolean keyTruncated;
        boolean system;

        Builder(AuditEventType eventType, AuditResult result) {
            this.eventType = eventType;
            this.result = result;
        }

        public Builder enteredEmail(String value) {
            this.enteredEmail = value;
            return this;
        }

        public Builder failureReason(AuditFailureReason value) {
            this.failureReason = value == null ? null : value.name();
            return this;
        }

        public Builder requestPath(String value) {
            this.requestPath = value;
            return this;
        }

        public Builder actorUserId(Long value) {
            this.actorUserId = value;
            return this;
        }

        public Builder dsl(String hash, String source) {
            this.dslHash = hash;
            this.dslSource = source;
            return this;
        }

        public Builder rejectionKind(String value) {
            this.rejectionKind = value;
            return this;
        }

        public Builder targetUserId(Long value) {
            this.targetUserId = value;
            return this;
        }

        public Builder targetInvitationId(Long value) {
            this.targetInvitationId = value;
            return this;
        }

        public Builder targetRoleId(Long value) {
            this.targetRoleId = value;
            return this;
        }

        public Builder targetGroupId(Long value) {
            this.targetGroupId = value;
            return this;
        }

        public Builder detail(String value) {
            this.detail = value;
            return this;
        }

        public Builder businessTarget(String schema, String table, Long workRole) {
            this.targetSchema = schema;
            this.targetTable = table;
            this.workRoleId = workRole;
            return this;
        }

        /** 業務データの主キーの要約（カラムの数・切り詰めの有無）。列には書かず、記録の失敗の ERROR だけに載せる（SEC-019）。 */
        public Builder businessKeySummary(int columnCount, boolean truncated) {
            this.primaryKeyColumnCount = columnCount;
            this.keyTruncated = truncated;
            return this;
        }

        /** 要求の無い出来事（起動時など）。接続元 IP は {@code system}。 */
        public Builder system() {
            this.system = true;
            return this;
        }

        AuditEvent build(Instant occurredAt) {
            return new AuditEvent(
                    occurredAt,
                    eventType,
                    result,
                    enteredEmail,
                    failureReason,
                    sourceIp,
                    userAgent,
                    requestPath,
                    traceId,
                    actorUserId,
                    dslHash,
                    dslSource,
                    rejectionKind,
                    targetUserId,
                    targetInvitationId,
                    targetRoleId,
                    targetGroupId,
                    detail,
                    targetSchema,
                    targetTable,
                    workRoleId,
                    primaryKeyColumnCount,
                    keyTruncated);
        }
    }
}
