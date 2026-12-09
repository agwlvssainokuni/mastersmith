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

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 招待の定期の削除（USR-020）。 */
@Component
public class InvitationCleanup {

    private static final Logger log = LoggerFactory.getLogger(InvitationCleanup.class);
    static final int BATCH_SIZE = 1000;

    /** 消した件数。 */
    public record Result(int ended, int expiredPending) {
        public int deleted() {
            return ended + expiredPending;
        }
    }

    private final InvitationRepository invitations;
    private final InvitationSettings settings;
    private final Clock clock;
    private final TransactionTemplate tx;

    public InvitationCleanup(
            InvitationRepository invitations,
            InvitationSettings settings,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.invitations = invitations;
        this.settings = settings;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Scheduled(cron = "${mastersmith.invitation.cleanup-cron:0 45 3 * * *}")
    public void scheduled() {
        run();
    }

    public Result run() {
        Instant boundary = clock.instant().minus(settings.retention());
        int ended = 0;
        int expired = 0;
        try {
            int n;
            do {
                Integer d = tx.execute(s -> invitations.deleteEndedBefore(boundary, BATCH_SIZE));
                n = d == null ? 0 : d;
                ended += n;
            } while (n >= BATCH_SIZE);
            do {
                Integer d = tx.execute(s -> invitations.deleteExpiredPendingBefore(boundary, BATCH_SIZE));
                n = d == null ? 0 : d;
                expired += n;
            } while (n >= BATCH_SIZE);
            log.atInfo()
                    .setMessage("終わった招待を消しました")
                    .addKeyValue("deleted", ended + expired)
                    .addKeyValue("ended", ended)
                    .addKeyValue("expiredPending", expired)
                    .log();
        } catch (RuntimeException e) {
            log.atError().setMessage("招待の定期の削除に失敗しました").setCause(e).log();
        }
        return new Result(ended, expired);
    }
}
