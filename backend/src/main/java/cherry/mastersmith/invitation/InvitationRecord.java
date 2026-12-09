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

package cherry.mastersmith.invitation;

import java.time.Instant;

/** 招待の表の1行（IDB-015）。 */
public record InvitationRecord(
        long invitationId,
        String email,
        String language,
        byte[] tokenHash,
        long invitedByUserId,
        Instant invitedAt,
        Instant expiresAt,
        String sendResult,
        String state,
        Instant endedAt,
        Long completedUserId) {

    public static final String PENDING = "PENDING";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String REPLACED = "REPLACED";
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";

    /** 有効（状態が PENDING かつ 今 < 有効期限）。 */
    public boolean validAt(Instant now) {
        return PENDING.equals(state) && now.isBefore(expiresAt);
    }

    @Override
    public String toString() {
        return "InvitationRecord[invitationId=" + invitationId + ", state=" + state + "]";
    }
}
