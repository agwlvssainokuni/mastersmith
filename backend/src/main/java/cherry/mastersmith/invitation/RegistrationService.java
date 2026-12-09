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

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.auth.LoginAttemptRepository;
import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.user.UserRepository;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 招待のリンクの確かめと登録の完了（USR-021〜024）。 */
@Service
public class RegistrationService {

    /** リンクの確かめの結果。 */
    public record Verified(String email, String language) {
        @Override
        public String toString() {
            return "Verified[***]";
        }
    }

    /** 登録する利用者の値（検証済み）。 */
    public record Registration(String displayName, String password, String language, String theme, String fontSize) {
        @Override
        public String toString() {
            return "Registration[***]";
        }
    }

    private final InvitationRepository invitations;
    private final UserRepository users;
    private final LoginAttemptRepository attempts;
    private final PasswordHasher hasher;
    private final AuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate tx;

    public RegistrationService(
            InvitationRepository invitations,
            UserRepository users,
            LoginAttemptRepository attempts,
            PasswordHasher hasher,
            AuditRecorder audit,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.invitations = invitations;
        this.users = users;
        this.attempts = attempts;
        this.hasher = hasher;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    private static ApiException linkInvalid() {
        return new ApiException(ProblemCodes.REGISTRATION_LINK_INVALID);
    }

    /** リンクを確かめる（内部DB を変えない。監査に残さない）。 */
    public Verified verify(String token) {
        if (!InvitationTokens.hasValidShape(token)) {
            throw linkInvalid();
        }
        byte[] hash = InvitationTokens.hash(token);
        InvitationRecord invitation = invitations
                .findByTokenHash(hash)
                .filter(i -> MessageDigest.isEqual(i.tokenHash(), hash))
                .orElseThrow(RegistrationService::linkInvalid);
        if (!invitation.validAt(clock.instant()) || users.findByEmail(invitation.email()).isPresent()) {
            throw linkInvalid();
        }
        return new Verified(invitation.email(), invitation.language());
    }

    /** 登録を完了する。 */
    public void complete(String token, Registration registration) {
        if (!InvitationTokens.hasValidShape(token)) {
            failed(null, AuditFailureReason.INVITATION_NOT_FOUND);
            throw linkInvalid();
        }
        byte[] hash = InvitationTokens.hash(token);
        String passwordHash = hasher.hash(registration.password());
        Instant now = clock.instant();
        AuditFailureReason rejection = tx.execute(status -> {
            Optional<InvitationRecord> found = invitations.findByTokenHash(hash);
            if (found.isEmpty()) {
                failed(null, AuditFailureReason.INVITATION_NOT_FOUND);
                return AuditFailureReason.INVITATION_NOT_FOUND;
            }
            long id = found.get().invitationId();
            Optional<InvitationRecord> locked = invitations
                    .lockById(id)
                    .filter(i -> MessageDigest.isEqual(i.tokenHash(), hash));
            if (locked.isEmpty()) {
                failed(null, AuditFailureReason.INVITATION_NOT_FOUND);
                return AuditFailureReason.INVITATION_NOT_FOUND;
            }
            InvitationRecord invitation = locked.get();
            AuditFailureReason reason = switch (invitation.state()) {
                case InvitationRecord.COMPLETED -> AuditFailureReason.INVITATION_ALREADY_USED;
                case InvitationRecord.CANCELLED -> AuditFailureReason.INVITATION_CANCELLED;
                case InvitationRecord.REPLACED -> AuditFailureReason.INVITATION_EXPIRED;
                default -> invitation.validAt(now) ? null : AuditFailureReason.INVITATION_EXPIRED;
            };
            if (reason == null && users.findByEmail(invitation.email()).isPresent()) {
                reason = AuditFailureReason.EMAIL_ALREADY_REGISTERED;
            }
            if (reason != null) {
                failed(id, reason);
                return reason;
            }
            long userId = users.insert(
                    invitation.email(),
                    passwordHash,
                    false,
                    now,
                    registration.language(),
                    registration.theme(),
                    registration.fontSize(),
                    registration.displayName());
            attempts.ensure(userId);
            invitations.end(id, InvitationRecord.COMPLETED, now, userId);
            audit.record(AuditEvent.builder(AuditEventType.REGISTRATION_COMPLETED, AuditResult.SUCCESS)
                    .targetUserId(userId)
                    .targetInvitationId(id));
            return null;
        });
        if (rejection != null) {
            throw linkInvalid();
        }
    }

    private void failed(Long invitationId, AuditFailureReason reason) {
        audit.record(AuditEvent.builder(AuditEventType.REGISTRATION_FAILED, AuditResult.FAILURE)
                .targetInvitationId(invitationId)
                .failureReason(reason));
    }
}
