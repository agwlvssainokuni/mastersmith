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
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.common.web.PageParam;
import cherry.mastersmith.invitation.InvitationRepository.ListedInvitation;
import cherry.mastersmith.mail.MailResult;
import cherry.mastersmith.mail.MailService;
import cherry.mastersmith.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 招待の操作（USR-012〜015・USR-019）。 */
@Service
public class InvitationService {

    private static final Logger log = LoggerFactory.getLogger(InvitationService.class);
    static final String TEMPLATE_ID = "invitation";

    /** 一覧の応答。 */
    public record InvitationPage(
            List<InvitationView> items,
            int page,
            int size,
            long total,
            boolean invitationEnabled,
            List<String> unavailableReasons) {}

    /** 確定した招待と、送るトークン。 */
    private record Issued(long invitationId, String email, String language, String token, byte[] hash) {
        @Override
        public String toString() {
            return "Issued[invitationId=" + invitationId + "]";
        }
    }

    private final InvitationRepository invitations;
    private final UserRepository users;
    private final InvitationSettings settings;
    private final MailService mail;
    private final AuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;

    public InvitationService(
            InvitationRepository invitations,
            UserRepository users,
            InvitationSettings settings,
            MailService mail,
            AuditRecorder audit,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.invitations = invitations;
        this.users = users;
        this.settings = settings;
        this.mail = mail;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new ApiException(
                    ProblemCodes.INVITATION_NOT_CONFIGURED,
                    null,
                    Map.of("unavailableReasons", settings.unavailableReasons()));
        }
    }

    /** 招待する（入力は検証済み・正規化済み）。 */
    public InvitationView invite(long actorId, String email, String language) {
        requireEnabled();
        if (users.findByEmail(email).isPresent()) {
            throw new ApiException(ProblemCodes.INVITATION_EMAIL_REGISTERED);
        }
        Instant now = clock.instant();
        String token = InvitationTokens.newValue();
        byte[] hash = InvitationTokens.hash(token);
        Issued issued;
        try {
            issued = tx.execute(status -> {
                Optional<InvitationRecord> pending = invitations.lockPendingByEmail(email);
                if (pending.isPresent()) {
                    if (pending.get().validAt(now)) {
                        throw alreadyPending(pending.get());
                    }
                    invitations.end(pending.get().invitationId(), InvitationRecord.REPLACED, now, null);
                }
                long id = invitations.insert(email, language, hash, actorId, now, now.plus(settings.validity()));
                audit.record(AuditEvent.builder(AuditEventType.INVITATION_ISSUED, AuditResult.SUCCESS)
                        .actorUserId(actorId)
                        .targetInvitationId(id));
                return new Issued(id, email, language, token, hash);
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "uk_invitations_pending_email")) {
                InvitationRecord winner = invitations.findPendingByEmail(email).orElseThrow(() -> e);
                throw alreadyPending(winner);
            }
            throw e;
        }
        send(issued, "INVITE");
        return view(issued.invitationId());
    }

    private ApiException alreadyPending(InvitationRecord invitation) {
        long position = invitations.positionOf(invitation);
        return new ApiException(
                ProblemCodes.INVITATION_ALREADY_PENDING,
                null,
                Map.of("invitationId", invitation.invitationId(), "page", PageParam.pageOf(position)));
    }

    /** 送り直す。 */
    public InvitationView resend(long actorId, long invitationId) {
        requireEnabled();
        Instant now = clock.instant();
        String token = InvitationTokens.newValue();
        byte[] hash = InvitationTokens.hash(token);
        Issued issued = tx.execute(status -> {
            InvitationRecord invitation = invitations
                    .lockById(invitationId)
                    .filter(i -> InvitationRecord.PENDING.equals(i.state()))
                    .orElseThrow(() -> new ApiException(ProblemCodes.INVITATION_NOT_FOUND));
            invitations.replaceToken(invitationId, hash, now.plus(settings.validity()));
            audit.record(AuditEvent.builder(AuditEventType.INVITATION_RESENT, AuditResult.SUCCESS)
                    .actorUserId(actorId)
                    .targetInvitationId(invitationId));
            return new Issued(invitationId, invitation.email(), invitation.language(), token, hash);
        });
        send(issued, "RESEND");
        return view(invitationId);
    }

    /** 取り消す（設定によらない）。 */
    public void cancel(long actorId, long invitationId) {
        Instant now = clock.instant();
        tx.executeWithoutResult(status -> {
            invitations
                    .lockById(invitationId)
                    .filter(i -> InvitationRecord.PENDING.equals(i.state()))
                    .orElseThrow(() -> new ApiException(ProblemCodes.INVITATION_NOT_FOUND));
            invitations.end(invitationId, InvitationRecord.CANCELLED, now, null);
            audit.record(AuditEvent.builder(AuditEventType.INVITATION_CANCELLED, AuditResult.SUCCESS)
                    .actorUserId(actorId)
                    .targetInvitationId(invitationId));
        });
    }

    /** 一覧（招待中だけ）。 */
    public InvitationPage list(int page) {
        Instant now = clock.instant();
        return readTx.execute(status -> {
            long total = invitations.countPending();
            List<InvitationView> items = invitations.listPending(page).stream()
                    .map(l -> InvitationView.of(l, now))
                    .toList();
            return new InvitationPage(
                    items, page, PageParam.SIZE, total, settings.enabled(), settings.unavailableReasons());
        });
    }

    /** トランザクションの外でメールを1回送り、結果を別の短いトランザクションで書く。 */
    private void send(Issued issued, String operation) {
        MailResult result = mail.send(
                TEMPLATE_ID,
                issued.language(),
                issued.email(),
                Map.of(
                        "registrationUrl", settings.registrationUrl(issued.token()),
                        "validityHours", Long.toString(settings.validity().toHours())));
        if (!result.sent()) {
            log.atInfo()
                    .setMessage("招待メールを送れませんでした")
                    .addKeyValue("invitationId", issued.invitationId())
                    .addKeyValue("operation", operation)
                    .addKeyValue("failureKind", result.failureKind().name())
                    .log();
        }
        tx.executeWithoutResult(status -> invitations.recordSendResult(
                issued.invitationId(),
                issued.hash(),
                result.sent() ? InvitationRecord.SENT : InvitationRecord.FAILED));
    }

    private InvitationView view(long invitationId) {
        ListedInvitation listed = invitations.findListed(invitationId).orElseThrow();
        return InvitationView.of(listed, clock.instant());
    }
}
