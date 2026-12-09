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

/** アクセストークンで認証できなかった理由（SEC-007・SEC-025）。応答では区別しない。 */
public enum TokenFailure {
    TOKEN_MISSING(AuditFailureReason.TOKEN_MISSING),
    TOKEN_MALFORMED(AuditFailureReason.TOKEN_MALFORMED),
    TOKEN_INVALID(AuditFailureReason.TOKEN_INVALID),
    TOKEN_EXPIRED(null),
    USER_NOT_FOUND(AuditFailureReason.USER_NOT_FOUND),
    USER_SUSPENDED(null);

    /** 要求の属性の名前（認証の段階で決めた理由を、401 の応答の所へ渡す）。 */
    public static final String REQUEST_ATTRIBUTE = TokenFailure.class.getName();

    private final AuditFailureReason auditReason;

    TokenFailure(AuditFailureReason auditReason) {
        this.auditReason = auditReason;
    }

    /** 管理者の領域の拒否で監査に残す理由（残さないものは null）。 */
    public AuditFailureReason auditReason() {
        return auditReason;
    }
}
