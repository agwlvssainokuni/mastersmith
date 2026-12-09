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

/** 招待の応答（USR-012 の応答・一覧の1行）。 */
public record InvitationView(
        long invitationId,
        String email,
        String language,
        String invitedBy,
        String invitedAt,
        String expiresAt,
        String sendResult,
        boolean expired) {

    static InvitationView of(InvitationRepository.ListedInvitation listed, Instant now) {
        InvitationRecord i = listed.invitation();
        return new InvitationView(
                i.invitationId(),
                i.email(),
                i.language(),
                listed.invitedByName() == null ? "" : listed.invitedByName(),
                i.invitedAt().toString(),
                i.expiresAt().toString(),
                InvitationRecord.SENT.equals(i.sendResult()) ? InvitationRecord.SENT : InvitationRecord.FAILED,
                InvitationRecord.PENDING.equals(i.state()) && !now.isBefore(i.expiresAt()));
    }

    @Override
    public String toString() {
        return "InvitationView[invitationId=" + invitationId + "]";
    }
}
