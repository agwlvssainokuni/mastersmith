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
package cherry.mastersmith.permission;

import static cherry.mastersmith.role.RoleAudit.detail;

import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.common.persistence.JdbcTimes;
import cherry.mastersmith.role.RoleAudit;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 作業ロールの読み取りと切り替え（ROLE-061）。 */
@Service
public class WorkRoleService {

    public record WorkRole(List<WorkRoleResolver.RoleRef> roles, WorkRoleResolver.RoleRef current) {}

    private final WorkRoleResolver resolver;
    private final RoleAudit audit;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final TransactionTemplate tx;

    public WorkRoleService(
            WorkRoleResolver resolver,
            RoleAudit audit,
            JdbcClient jdbc,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.resolver = resolver;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public WorkRole get(long userId) {
        WorkRoleResolver.Resolution r = resolver.resolve(userId);
        return new WorkRole(r.roles(), r.current());
    }

    public void switchTo(long userId, long roleId) {
        WorkRoleResolver.Resolution r = resolver.resolve(userId);
        var target = r.roles().stream().filter(x -> x.roleId() == roleId).findFirst();
        if (target.isEmpty()) {
            audit.record(
                    userId,
                    new RoleAudit.Entry(
                            AuditEventType.WORK_ROLE_SWITCHED,
                            AuditFailureReason.ROLE_NOT_ASSIGNED,
                            roleId,
                            null,
                            userId,
                            null));
            throw new ApiException(ProblemCodes.ROLE_NOT_ASSIGNED);
        }
        if (r.stored() != null && r.stored() == roleId) {
            return;
        }
        Instant now = clock.instant();
        try {
            tx.executeWithoutResult(status -> {
                Object[] params = {roleId, JdbcTimes.toDb(now), userId};
                String update = "UPDATE work_role_selections SET role_id = ?, updated_at = ? WHERE user_id = ?";
                if (jdbc.sql(update).params(params).update() == 0) {
                    Object savepoint = status.createSavepoint();
                    try {
                        jdbc.sql("INSERT INTO work_role_selections (role_id, updated_at, user_id) VALUES (?, ?, ?)")
                                .params(params)
                                .update();
                        status.releaseSavepoint(savepoint);
                    } catch (RuntimeException e) {
                        if (!DbFailures.isUniqueViolation(e)) {
                            throw e;
                        }
                        status.rollbackToSavepoint(savepoint);
                        jdbc.sql(update).params(params).update();
                    }
                }
                WorkRoleResolver.RoleRef from = r.current();
                audit.record(
                        userId,
                        new RoleAudit.Entry(
                                AuditEventType.WORK_ROLE_SWITCHED,
                                null,
                                roleId,
                                null,
                                userId,
                                detail(
                                        "fromRoleId",
                                        from == null ? null : from.roleId(),
                                        "fromRoleName",
                                        from == null ? null : from.name(),
                                        "toRoleName",
                                        target.get().name(),
                                        "storedBeforeRoleId",
                                        r.stored())));
            });
        } catch (RuntimeException e) {
            if (DbFailures.isLockFailure(e) || DbFailures.isUniqueViolation(e)) {
                throw new ApiException(ProblemCodes.ROLE_BUSY);
            }
            throw e;
        }
    }
}
