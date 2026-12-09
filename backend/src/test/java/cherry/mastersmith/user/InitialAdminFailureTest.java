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

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.auth.AuthProperties;
import cherry.mastersmith.auth.LoginAttemptRepository;
import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.auth.RefreshTokenRepository;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** 内部DB の失敗でも起動を続ける（AUTH-082）。 */
class InitialAdminFailureTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordHasher hasher = mock(PasswordHasher.class);

    private InitialAdminInitializer initializer() {
        AuthProperties props = new AuthProperties(
                null, null, null, null, null, null, "admin@example.com", "initial-password-123", null, null);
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

    @Test
    void lookupFailureDoesNotStopStartup() {
        when(users.findByEmail(anyString())).thenThrow(new DataAccessResourceFailureException("down"));
        assertThatCode(() -> initializer().run()).doesNotThrowAnyException();
    }

    @Test
    void createFailureDoesNotStopStartup() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        when(hasher.hash(anyString())).thenReturn("hash");
        when(users.insert(anyString(), anyString(), anyBoolean(), any(), any(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("down"));
        assertThatCode(() -> initializer().run()).doesNotThrowAnyException();
    }
}
