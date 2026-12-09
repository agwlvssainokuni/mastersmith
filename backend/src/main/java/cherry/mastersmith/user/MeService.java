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
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.auth.PasswordHasher;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 自分の設定とパスワードの変更（USR-044〜048）。 */
@Service
public class MeService {

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final AuditRecorder audit;
    private final JdbcClient jdbc;
    private final TransactionTemplate tx;

    public MeService(
            UserRepository users,
            PasswordHasher hasher,
            AuditRecorder audit,
            JdbcClient jdbc,
            PlatformTransactionManager transactionManager) {
        this.users = users;
        this.hasher = hasher;
        this.audit = audit;
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public UserRecord load(long userId) {
        return users.findById(userId).orElseThrow(MeController::authenticationRequired);
    }

    /** 1つの更新で置き換える。表示のタイムゾーンは項目があるときだけ変える。 */
    public UserRecord savePreferences(
            long userId,
            String displayName,
            String language,
            String theme,
            String fontSize,
            boolean setTimeZone,
            String timeZone) {
        return tx.execute(status -> {
            int updated = setTimeZone
                    ? jdbc.sql("UPDATE users SET display_name = ?, language = ?, theme = ?, font_size = ?,"
                                    + " display_time_zone = ? WHERE user_id = ?")
                            .params(displayName, language, theme, fontSize, timeZone, userId)
                            .update()
                    : jdbc.sql("UPDATE users SET display_name = ?, language = ?, theme = ?, font_size = ?"
                                    + " WHERE user_id = ?")
                            .params(displayName, language, theme, fontSize, userId)
                            .update();
            if (updated == 0) {
                throw MeController.authenticationRequired();
            }
            return load(userId);
        });
    }

    /**
     * パスワードを変える。照合とハッシュの計算はトランザクションの外で行い、書き込みは照合したハッシュのままのときだけ行う。
     */
    public void changePassword(long userId, String currentPassword, String newPassword) {
        UserRecord user = load(userId);
        if (!hasher.matches(currentPassword, user.passwordHash())) {
            mismatch(userId);
        }
        String newHash = hasher.hash(newPassword);
        Boolean changed = tx.execute(status -> {
            int updated = jdbc.sql("UPDATE users SET password_hash = ? WHERE user_id = ? AND password_hash = ?")
                    .params(newHash, userId, user.passwordHash())
                    .update();
            if (updated == 1) {
                audit.record(AuditEvent.builder(AuditEventType.PASSWORD_CHANGED, AuditResult.SUCCESS)
                        .actorUserId(userId)
                        .targetUserId(userId));
                return true;
            }
            return false;
        });
        if (!Boolean.TRUE.equals(changed)) {
            mismatch(userId);
        }
    }

    private void mismatch(long userId) {
        audit.record(AuditEvent.builder(AuditEventType.PASSWORD_CHANGED, AuditResult.FAILURE)
                .actorUserId(userId)
                .targetUserId(userId)
                .failureReason(AuditFailureReason.CURRENT_PASSWORD_MISMATCH));
        throw new ApiException(ProblemCodes.PASSWORD_CURRENT_MISMATCH);
    }
}
