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
package cherry.mastersmith.auth;

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.auth.LoginAttemptRepository.LoginAttemptState;
import cherry.mastersmith.user.EmailAddresses;
import cherry.mastersmith.user.UserRecord;
import cherry.mastersmith.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ログイン（AUTH-023・AUTH-070〜075・AUTH-111）。
 *
 * <p>利用者を1回探し、パスワードを1回照合し、1つの短いトランザクションでロックの状態を排他つきで読んで判定し、書く。利用者がいないときは
 * ダミーの行に同じ読み書きを行う。
 */
@Service
public class LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);

    private final UserRepository users;
    private final LoginAttemptRepository attempts;
    private final PasswordHasher hasher;
    private final SessionIssuer issuer;
    private final AuditRecorder audit;
    private final AuthSettings settings;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final TransactionTemplate newTx;

    public LoginService(
            UserRepository users,
            LoginAttemptRepository attempts,
            PasswordHasher hasher,
            SessionIssuer issuer,
            AuditRecorder audit,
            AuthSettings settings,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.users = users;
        this.attempts = attempts;
        this.hasher = hasher;
        this.issuer = issuer;
        this.audit = audit;
        this.settings = settings;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.newTx = new TransactionTemplate(transactionManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** ログインする。失敗なら空。 */
    public Optional<SessionTokens> login(String rawEmail, String password) {
        String email = EmailAddresses.normalize(rawEmail);
        Optional<UserRecord> user = users.findByEmail(email);
        boolean matched =
                hasher.matches(password, user.map(UserRecord::passwordHash).orElse(null));
        Instant now = clock.instant();
        return tx.execute(status -> {
            if (user.isEmpty()) {
                LoginAttemptState dummy = attempts.lockDummy();
                attempts.update(dummy.subjectId(), dummy.consecutiveFailures(), dummy.lockedUntil());
                failed(email, AuditFailureReason.USER_NOT_FOUND);
                return Optional.<SessionTokens>empty();
            }
            UserRecord u = user.get();
            LoginAttemptState state = attempts.lock(u.userId()).orElseGet(() -> {
                newTx.executeWithoutResult(s -> attempts.ensure(u.userId()));
                return attempts.lock(u.userId()).orElseThrow();
            });
            if (u.suspended()) {
                attempts.update(u.userId(), state.consecutiveFailures(), state.lockedUntil());
                failed(email, AuditFailureReason.ACCOUNT_SUSPENDED);
                return Optional.<SessionTokens>empty();
            }
            Instant lockedUntil = state.lockedUntil();
            if (lockedUntil != null && now.isBefore(lockedUntil)) {
                attempts.update(u.userId(), state.consecutiveFailures(), lockedUntil);
                failed(email, AuditFailureReason.ACCOUNT_LOCKED);
                return Optional.<SessionTokens>empty();
            }
            int failures = lockedUntil != null ? 0 : state.consecutiveFailures();
            if (matched) {
                attempts.update(u.userId(), 0, null);
                SessionTokens tokens = issuer.issue(u, now);
                audit.record(AuditEvent.builder(AuditEventType.LOGIN_SUCCEEDED, AuditResult.SUCCESS)
                        .enteredEmail(email));
                return Optional.of(tokens);
            }
            failures++;
            Instant newLockedUntil = null;
            if (failures >= settings.lockThreshold()) {
                newLockedUntil = now.plus(settings.lockDuration());
                log.atInfo()
                        .setMessage("ログインの連続失敗で利用者をロックしました")
                        .addKeyValue("userId", u.userId())
                        .log();
            }
            attempts.update(u.userId(), failures, newLockedUntil);
            failed(email, AuditFailureReason.PASSWORD_MISMATCH);
            return Optional.<SessionTokens>empty();
        });
    }

    private void failed(String email, AuditFailureReason reason) {
        audit.record(AuditEvent.builder(AuditEventType.LOGIN_FAILED, AuditResult.FAILURE)
                .enteredEmail(email)
                .failureReason(reason));
    }
}
