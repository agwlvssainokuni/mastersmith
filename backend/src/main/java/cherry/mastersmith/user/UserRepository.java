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

import cherry.mastersmith.common.persistence.JdbcTimes;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/** 利用者の表（{@code users}）の読み書き。 */
@Repository
public class UserRepository {

    static final String COLUMNS = "user_id, email, password_hash, admin_flag, created_at, language, theme,"
            + " font_size, display_name, suspended, display_time_zone";

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    static UserRecord map(ResultSet rs, int rowNum) throws SQLException {
        return new UserRecord(
                rs.getLong("user_id"),
                rs.getString("email"),
                rs.getString("password_hash"),
                rs.getBoolean("admin_flag"),
                JdbcTimes.fromDb(rs, "created_at"),
                rs.getString("language"),
                rs.getString("theme"),
                rs.getString("font_size"),
                rs.getString("display_name"),
                rs.getBoolean("suspended"),
                rs.getString("display_time_zone"));
    }

    public Optional<UserRecord> findById(long userId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE user_id = ?")
                .param(userId)
                .query(UserRepository::map)
                .optional();
    }

    public Optional<UserRecord> findByEmail(String normalizedEmail) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE email = ?")
                .param(normalizedEmail)
                .query(UserRepository::map)
                .optional();
    }

    /** 利用者を作り、採番した ID を返す。 */
    public long insert(
            String email,
            String passwordHash,
            boolean admin,
            Instant createdAt,
            String language,
            String theme,
            String fontSize,
            String displayName) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO users (email, password_hash, admin_flag, created_at, language, theme, font_size,"
                        + " display_name, suspended) VALUES (?, ?, ?, ?, ?, ?, ?, ?, FALSE)")
                .params(
                        email,
                        passwordHash,
                        admin,
                        JdbcTimes.toDb(createdAt),
                        language,
                        theme,
                        fontSize,
                        displayName)
                .update(keys, "user_id");
        return keys.getKeyAs(Number.class).longValue();
    }
}
