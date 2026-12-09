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
package cherry.mastersmith.user;

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.auth.AuthProperties;
import cherry.mastersmith.auth.LoginAttemptRepository;
import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.auth.RefreshTokenRepository;
import cherry.mastersmith.common.persistence.DbFailures;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 起動時の初期管理者の作成と救済（AUTH-082〜087・USR-003）。
 *
 * <p>移行の後、HTTP の受け付けを始める前に動く。どの場合も起動は続ける。ログのメールアドレスは伏せ字だけ。
 */
@Component
public class InitialAdminInitializer implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminInitializer.class);

    private final AuthProperties properties;
    private final UserRepository users;
    private final LoginAttemptRepository attempts;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordHasher hasher;
    private final AuditRecorder audit;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final TransactionTemplate tx;

    public InitialAdminInitializer(
            AuthProperties properties,
            UserRepository users,
            LoginAttemptRepository attempts,
            RefreshTokenRepository refreshTokens,
            PasswordHasher hasher,
            AuditRecorder audit,
            JdbcClient jdbc,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.properties = properties;
        this.users = users;
        this.attempts = attempts;
        this.refreshTokens = refreshTokens;
        this.hasher = hasher;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public void afterSingletonsInstantiated() {
        run();
    }

    /** 設定を確かめ、作るか救う。 */
    public void run() {
        String email = EmailAddresses.normalize(properties.initialAdminEmail());
        String password = properties.initialAdminPassword();
        List<String> problems = new ArrayList<>();
        if (email == null || email.isEmpty()) {
            problems.add("MASTERSMITH_AUTH_INITIAL_ADMIN_EMAIL が設定されていません");
        } else if (!EmailAddresses.isValidNormalized(email)) {
            problems.add("MASTERSMITH_AUTH_INITIAL_ADMIN_EMAIL がメールアドレスの形ではありません");
        }
        String passwordViolation = Passwords.violation(password);
        if (passwordViolation != null) {
            problems.add(
                    switch (passwordViolation) {
                        case "TOO_SHORT" -> "MASTERSMITH_AUTH_INITIAL_ADMIN_PASSWORD は 12 文字以上にしてください";
                        case "TOO_LONG" -> "MASTERSMITH_AUTH_INITIAL_ADMIN_PASSWORD は UTF-8 で 72 バイト以内にしてください";
                        default -> "MASTERSMITH_AUTH_INITIAL_ADMIN_PASSWORD が設定されていません";
                    });
        }
        if (!problems.isEmpty()) {
            log.atWarn()
                    .setMessage("初期管理者を作りませんでした。設定を直してください")
                    .addKeyValue("problems", String.join(" / ", problems))
                    .log();
            return;
        }
        Optional<UserRecord> existing;
        try {
            existing = users.findByEmail(email);
        } catch (RuntimeException e) {
            failed("初期管理者を確かめられませんでした", email, e);
            return;
        }
        if (existing.isEmpty()) {
            create(email, password);
        } else {
            rescue(existing.get(), password);
        }
    }

    /** どの場合も起動は続ける（AUTH-082）。伏せ字のメールアドレスと例外のクラスの名前だけを出す。 */
    private static void failed(String message, String email, RuntimeException e) {
        log.atError()
                .setMessage(message)
                .addKeyValue("maskedEmail", EmailAddresses.mask(email))
                .addKeyValue("exceptionType", e.getClass().getName())
                .log();
    }

    private void create(String email, String password) {
        Instant now = clock.instant();
        String hash = hasher.hash(password);
        try {
            tx.execute(status -> {
                long id = users.insert(email, hash, true, now, "ja", "system", "md", email);
                attempts.ensure(id);
                audit.record(AuditEvent.builder(AuditEventType.INITIAL_ADMIN_CREATED, AuditResult.SUCCESS)
                        .targetUserId(id)
                        .system());
                return id;
            });
        } catch (RuntimeException e) {
            if (DbFailures.isUniqueViolationOf(e, "uk_users_email")) {
                log.atInfo()
                        .setMessage("初期管理者はほかの起動で作られていたため、作りませんでした")
                        .addKeyValue("maskedEmail", EmailAddresses.mask(email))
                        .log();
                return;
            }
            failed("初期管理者を作れませんでした", email, e);
            return;
        }
        // 出すのは伏せ字のメールアドレスだけ（AUTH-084）
        log.atInfo()
                .setMessage("初期管理者を作りました")
                .addKeyValue("maskedEmail", EmailAddresses.mask(email))
                .log();
    }

    private void rescue(UserRecord user, String password) {
        List<String> conditions = new ArrayList<>();
        if (user.suspended()) {
            conditions.add("SUSPENDED");
        }
        if (!user.admin()) {
            conditions.add("NO_ADMIN");
        }
        if (!hasher.matches(password, user.passwordHash())) {
            conditions.add("PASSWORD");
        }
        String masked = EmailAddresses.mask(user.email());
        if (conditions.isEmpty()) {
            log.atInfo()
                    .setMessage("初期管理者は既にいるため、作りませんでした")
                    .addKeyValue("maskedEmail", masked)
                    .log();
            return;
        }
        String matched = String.join("+", conditions);
        Instant now = clock.instant();
        try {
            String hash = hasher.hash(password);
            tx.executeWithoutResult(status -> {
                jdbc.sql("UPDATE users SET suspended = FALSE, admin_flag = TRUE, password_hash = ? WHERE user_id = ?")
                        .params(hash, user.userId())
                        .update();
                attempts.reset(user.userId());
                refreshTokens.revokeAllForUser(user.userId(), now);
                audit.record(AuditEvent.builder(AuditEventType.INITIAL_ADMIN_RESCUED, AuditResult.SUCCESS)
                        .targetUserId(user.userId())
                        .rejectionKind(matched)
                        .system());
            });
        } catch (RuntimeException e) {
            log.atError()
                    .setMessage("初期管理者の救済に失敗しました")
                    .addKeyValue("maskedEmail", masked)
                    .addKeyValue("exceptionType", e.getClass().getName())
                    .log();
            return;
        }
        log.atWarn()
                .setMessage("初期管理者を救済しました")
                .addKeyValue("maskedEmail", masked)
                .addKeyValue("conditions", matched)
                .log();
    }
}
