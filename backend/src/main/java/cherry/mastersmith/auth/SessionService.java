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
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.auth.RefreshTokenRepository.RefreshTokenRow;
import cherry.mastersmith.user.UserRecord;
import cherry.mastersmith.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** トークンの更新（回転）とログアウト（AUTH-026〜036）。 */
@Service
public class SessionService {

    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final SessionIssuer issuer;
    private final AuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate tx;

    public SessionService(
            RefreshTokenRepository refreshTokens,
            UserRepository users,
            SessionIssuer issuer,
            AuditRecorder audit,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.issuer = issuer;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** 更新する。失敗なら空（停止中の利用者の失敗は無効化も巻き戻す）。 */
    public Optional<SessionTokens> refresh(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        byte[] hash = RefreshTokens.hash(token);
        Instant now = clock.instant();
        return tx.execute(status -> {
            Optional<RefreshTokenRow> row = refreshTokens.findByHash(hash);
            if (row.isEmpty() || !usable(row.get(), now)) {
                return Optional.<SessionTokens>empty();
            }
            if (!refreshTokens.revokeIfActive(row.get().tokenId(), now)) {
                return Optional.<SessionTokens>empty();
            }
            Optional<UserRecord> user = users.findById(row.get().userId());
            if (user.isEmpty() || user.get().suspended()) {
                status.setRollbackOnly();
                return Optional.<SessionTokens>empty();
            }
            return Optional.of(issuer.issue(user.get(), now));
        });
    }

    /** ログアウトする。有効なトークンを無効にできたときだけ監査に残す。 */
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        byte[] hash = RefreshTokens.hash(token);
        Instant now = clock.instant();
        tx.executeWithoutResult(status -> {
            Optional<RefreshTokenRow> row = refreshTokens.findByHash(hash);
            if (row.isEmpty() || !usable(row.get(), now)) {
                return;
            }
            if (!refreshTokens.revokeIfActive(row.get().tokenId(), now)) {
                return;
            }
            String email =
                    users.findById(row.get().userId()).map(UserRecord::email).orElse(null);
            audit.record(AuditEvent.builder(AuditEventType.LOGGED_OUT, AuditResult.SUCCESS)
                    .enteredEmail(email));
        });
    }

    private static boolean usable(RefreshTokenRow row, Instant now) {
        return row.revokedAt() == null && now.isBefore(row.expiresAt());
    }
}
