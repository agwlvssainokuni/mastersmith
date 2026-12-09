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

/** 監査の種類（SEC-022 の 38 件）。値の名前と意味は変えない。 */
public enum AuditEventType {
    LOGIN_SUCCEEDED,
    LOGIN_FAILED,
    LOGGED_OUT,
    ACCESS_DENIED,
    DSL_GENERATED,
    DSL_SUBMITTED,
    DSL_SUBMISSION_REJECTED,
    DSL_APPLIED,
    DSL_PREVIEW_DISCARDED,
    PASSWORD_CHANGED,
    INVITATION_ISSUED,
    INVITATION_RESENT,
    INVITATION_CANCELLED,
    REGISTRATION_COMPLETED,
    REGISTRATION_FAILED,
    USER_ADMIN_GRANTED,
    USER_ADMIN_REVOKED,
    USER_SUSPENDED,
    USER_RESUMED,
    LOGIN_FAILURES_RESET,
    INITIAL_ADMIN_CREATED,
    INITIAL_ADMIN_RESCUED,
    GROUP_CREATED,
    GROUP_RENAMED,
    GROUP_DELETED,
    GROUP_MEMBER_ADDED,
    GROUP_MEMBER_REMOVED,
    ROLE_CREATED,
    ROLE_RENAMED,
    ROLE_DELETED,
    ROLE_PERMISSION_CHANGED,
    ROLE_ASSIGNED,
    ROLE_UNASSIGNED,
    WORK_ROLE_SWITCHED,
    ROLE_TRANSFER_APPLIED,
    BUSINESS_ROW_CREATED,
    BUSINESS_ROW_UPDATED,
    BUSINESS_ROW_DELETED
}
