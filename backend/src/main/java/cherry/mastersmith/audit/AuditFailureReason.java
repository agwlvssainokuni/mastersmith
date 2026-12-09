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

/** 監査の失敗の理由（SEC-024 の 37 件）。 */
public enum AuditFailureReason {
    USER_NOT_FOUND,
    PASSWORD_MISMATCH,
    ACCOUNT_LOCKED,
    ACCOUNT_SUSPENDED,
    NOT_ADMIN,
    TOKEN_MISSING,
    TOKEN_MALFORMED,
    TOKEN_INVALID,
    CURRENT_PASSWORD_MISMATCH,
    INVITATION_EXPIRED,
    INVITATION_ALREADY_USED,
    INVITATION_CANCELLED,
    INVITATION_NOT_FOUND,
    EMAIL_ALREADY_REGISTERED,
    SELF_OPERATION,
    TARGET_SUSPENDED,
    NO_CHANGE,
    LAST_ACTIVE_ADMIN,
    GROUP_NOT_FOUND,
    GROUP_NAME_DUPLICATE,
    GROUP_IN_USE,
    ROLE_NOT_FOUND,
    ROLE_NAME_DUPLICATE,
    ROLE_IN_USE,
    PERMISSION_TARGET_NOT_IN_DSL,
    DSL_NOT_APPLIED,
    ROLE_NOT_ASSIGNED,
    ROLE_TRANSFER_STALE,
    BUSINESS_ROW_OP_NOT_ALLOWED,
    BUSINESS_ROW_NOT_FOUND,
    BUSINESS_ROW_NOT_UNIQUE,
    BUSINESS_DUPLICATE_VALUE,
    BUSINESS_REFERENCE_NOT_FOUND,
    BUSINESS_SAVE_REJECTED,
    BUSINESS_TARGET_DB_UNAVAILABLE,
    BUSINESS_TARGET_DB_TIMEOUT,
    BUSINESS_TARGET_DB_MISMATCH
}
