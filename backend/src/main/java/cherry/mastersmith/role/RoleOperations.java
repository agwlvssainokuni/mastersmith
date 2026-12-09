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

package cherry.mastersmith.role;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.persistence.DbFailures;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ロール・グループの変える操作の共通の流れ。業務の拒否は巻き戻してから監査に残し、排他の待ちの上限切れは BUSY にする（監査に残さない）。
 */
@Component
public class RoleOperations {

    private final TransactionTemplate tx;
    private final RoleAudit audit;

    public RoleOperations(PlatformTransactionManager transactionManager, RoleAudit audit) {
        this.tx = new TransactionTemplate(transactionManager);
        this.audit = audit;
    }

    /** 排他つきの読み取り。待ちの上限を過ぎたら {@code busyCode} の 409。 */
    public static <T> T locked(String busyCode, Supplier<T> action) {
        try {
            return action.get();
        } catch (RuntimeException e) {
            if (DbFailures.isLockFailure(e)) {
                throw new ApiException(busyCode);
            }
            throw e;
        }
    }

    /** 操作を1つのトランザクションで行う。成功の監査は確定の後、拒否の監査は巻き戻した後に残す。 */
    public <T> T run(long actorId, String busyCode, Supplier<T> action) {
        try {
            return tx.execute(status -> action.get());
        } catch (RoleRejection rejection) {
            audit.record(actorId, rejection.audit());
            throw rejection.response();
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            if (DbFailures.isLockFailure(e)) {
                throw new ApiException(busyCode);
            }
            throw e;
        }
    }
}
