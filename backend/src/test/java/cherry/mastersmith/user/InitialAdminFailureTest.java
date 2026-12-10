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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.auth.AuthProperties;
import cherry.mastersmith.auth.LoginAttemptRepository;
import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.auth.RefreshTokenRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 初期管理者の作成の失敗と、作成のログ（AUTH-082・AUTH-084・AUTH-087・USR-003）。
 *
 * <p>ログは logback の {@code ListAppender} で拾う（起動の時の出力の取り込みに頼らない）。
 */
class InitialAdminFailureTest {

    static final String EMAIL = "admin@example.com";
    static final String PASSWORD = "initial-password-123";

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordHasher hasher = mock(PasswordHasher.class);

    private final ch.qos.logback.classic.Logger logger =
            (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(InitialAdminInitializer.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseLogs() {
        logger.detachAppender(appender);
    }

    private InitialAdminInitializer initializer() {
        AuthProperties props = new AuthProperties(null, null, null, null, null, null, EMAIL, PASSWORD, null, null);
        return new InitialAdminInitializer(
                props,
                users,
                mock(LoginAttemptRepository.class),
                mock(RefreshTokenRepository.class),
                hasher,
                mock(AuditRecorder.class),
                mock(JdbcClient.class),
                Clock.systemUTC(),
                mock(PlatformTransactionManager.class));
    }

    /** 1件だけ出たログの、水準・文・キーと値。 */
    private ILoggingEvent onlyLog() {
        assertThat(appender.list).hasSize(1);
        return appender.list.getFirst();
    }

    private static Map<String, Object> keyValues(ILoggingEvent e) {
        return e.getKeyValuePairs().stream().collect(Collectors.toMap(p -> p.key, p -> p.value));
    }

    /** ログには伏せ字のメールアドレスだけを出し、メールアドレスそのもの・パスワード・例外のメッセージを出さない（AUTH-086・AUTH-087）。 */
    private void assertNoSecrets(ILoggingEvent e) {
        String all = e.getFormattedMessage() + " " + keyValues(e);
        assertThat(all).doesNotContain(EMAIL).doesNotContain(PASSWORD).doesNotContain("down");
        assertThat(keyValues(e)).containsEntry("maskedEmail", "a***@example.com");
    }

    @Test
    void lookupFailureDoesNotStopStartup() {
        when(users.findByEmail(anyString())).thenThrow(new DataAccessResourceFailureException("down"));
        assertThatCode(() -> initializer().run()).doesNotThrowAnyException();
        ILoggingEvent e = onlyLog();
        assertThat(e.getLevel()).isEqualTo(Level.ERROR);
        assertThat(keyValues(e)).containsEntry("exceptionType", DataAccessResourceFailureException.class.getName());
        assertNoSecrets(e);
    }

    @Test
    void createFailureDoesNotStopStartup() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        when(hasher.hash(anyString())).thenReturn("hash");
        when(users.insert(anyString(), anyString(), anyBoolean(), any(), any(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("down"));
        assertThatCode(() -> initializer().run()).doesNotThrowAnyException();
        ILoggingEvent e = onlyLog();
        assertThat(e.getLevel()).isEqualTo(Level.ERROR);
        assertThat(keyValues(e)).containsEntry("exceptionType", DataAccessResourceFailureException.class.getName());
        assertNoSecrets(e);
    }

    @Test
    void createdLogsOnlyMaskedEmail() {
        // 起動の時の作成のログ（AUTH-084 の INFO）。伏せ字のメールアドレスだけを出す。
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        when(hasher.hash(anyString())).thenReturn("hash");
        when(users.insert(anyString(), anyString(), anyBoolean(), any(), any(), any(), any(), any()))
                .thenReturn(1L);
        assertThatCode(() -> initializer().run()).doesNotThrowAnyException();
        ILoggingEvent e = onlyLog();
        assertThat(e.getLevel()).isEqualTo(Level.INFO);
        assertThat(e.getFormattedMessage()).isEqualTo("初期管理者を作りました");
        assertNoSecrets(e);
    }

    @Test
    void createdByAnotherStartupEndsWithInfo() {
        // 作成の直前にほかの起動が作っていた（メールアドレスの一意の違反）ときは、作らずに INFO で終える（AUTH-084）。
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        when(hasher.hash(anyString())).thenReturn("hash");
        when(users.insert(anyString(), anyString(), anyBoolean(), any(), any(), any(), any(), any()))
                .thenThrow(new DuplicateKeyException(
                        "duplicate", new SQLException("Unique index violation: UK_USERS_EMAIL", "23505")));
        assertThatCode(() -> initializer().run()).doesNotThrowAnyException();
        ILoggingEvent e = onlyLog();
        assertThat(e.getLevel()).isEqualTo(Level.INFO);
        assertThat(e.getFormattedMessage()).isEqualTo("初期管理者はほかの起動で作られていたため、作りませんでした");
        assertNoSecrets(e);
    }
}
