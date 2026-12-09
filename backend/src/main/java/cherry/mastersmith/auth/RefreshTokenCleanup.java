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

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 使い終わったリフレッシュトークンの行の定期の削除（AUTH-054）。 */
@Component
public class RefreshTokenCleanup {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanup.class);
    static final int BATCH_SIZE = 1000;

    private final RefreshTokenRepository refreshTokens;
    private final AuthSettings settings;
    private final Clock clock;
    private final TransactionTemplate tx;

    public RefreshTokenCleanup(
            RefreshTokenRepository refreshTokens,
            AuthSettings settings,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.refreshTokens = refreshTokens;
        this.settings = settings;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Scheduled(cron = "${mastersmith.auth.refresh-token-cleanup-cron:0 30 3 * * *}")
    public void scheduled() {
        run();
    }

    /** 消せる行が無くなるまで 1,000 行ずつ消し、消した件数を返す。 */
    public int run() {
        Instant threshold = clock.instant().minus(settings.cleanupRetention());
        int total = 0;
        try {
            while (true) {
                Integer deleted = tx.execute(s -> refreshTokens.deleteExpiredBefore(threshold, BATCH_SIZE));
                int n = deleted == null ? 0 : deleted;
                total += n;
                if (n < BATCH_SIZE) {
                    break;
                }
            }
            log.atInfo()
                    .setMessage("使い終わったリフレッシュトークンを消しました")
                    .addKeyValue("deletedCount", total)
                    .log();
        } catch (RuntimeException e) {
            log.atError()
                    .setMessage("リフレッシュトークンの定期の削除に失敗しました")
                    .addKeyValue("deletedCount", total)
                    .addKeyValue("exceptionType", e.getClass().getName())
                    .log();
        }
        return total;
    }
}
