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
package cherry.mastersmith.support;

import cherry.mastersmith.auth.LoginAttemptRepository;
import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.user.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** テストの利用者を内部DB に直接作る。 */
@Component
public class TestUsers {

    public static final String PASSWORD = "correct-horse-battery";

    private final UserRepository users;
    private final LoginAttemptRepository attempts;
    private final PasswordHasher hasher;
    private final JdbcClient jdbc;

    public TestUsers(UserRepository users, LoginAttemptRepository attempts, PasswordHasher hasher, JdbcClient jdbc) {
        this.users = users;
        this.attempts = attempts;
        this.hasher = hasher;
        this.jdbc = jdbc;
    }

    /** 重ならないメールアドレス。 */
    public static String uniqueEmail(String prefix) {
        return (prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com")
                .toLowerCase(java.util.Locale.ROOT);
    }

    @Transactional
    public long create(String email, boolean admin) {
        long id = users.insert(email, hasher.hash(PASSWORD), admin, Instant.now(), "ja", "system", "md", email);
        attempts.ensure(id);
        return id;
    }

    @Transactional
    public void setSuspended(long userId, boolean suspended) {
        jdbc.sql("UPDATE users SET suspended = ? WHERE user_id = ?")
                .params(suspended, userId)
                .update();
    }

    @Transactional
    public void setAdmin(long userId, boolean admin) {
        jdbc.sql("UPDATE users SET admin_flag = ? WHERE user_id = ?")
                .params(admin, userId)
                .update();
    }
}
