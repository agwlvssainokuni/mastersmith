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

import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dslmanage.AppliedDsl;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 利用者の実効の権限（ROLE-033）。有効な作業ロール1つの設定だけで決め、今の DSL に無い対象は NONE・不可。要求ごとに求める。
 */
@Component
public class UserPermissions {

    /** 1回の要求の中で使う、作業ロールと DSL の組。 */
    public record Snapshot(
            WorkRoleResolver.RoleRef workRole, Map<Target, Setting> settings, DslModel model, String dslHash) {

        /** 対象の実効の値（DSL に無ければ不可）。 */
        public Effective effective(Target target) {
            if (model == null || workRole == null || !inDsl(model, target)) {
                return Effective.DENIED;
            }
            return Effective.of(settings, target);
        }
    }

    private final WorkRoleResolver resolver;
    private final PermissionRepository permissions;
    private final AppliedDsl applied;

    public UserPermissions(WorkRoleResolver resolver, PermissionRepository permissions, AppliedDsl applied) {
        this.resolver = resolver;
        this.permissions = permissions;
        this.applied = applied;
    }

    /** 今の要求での作業ロールと設定と DSL（取り出した DSL のモデルを使い続ける）。 */
    public Snapshot snapshot(long userId) {
        WorkRoleResolver.RoleRef workRole = resolver.resolve(userId).current();
        Map<Target, Setting> settings = workRole == null ? Map.of() : permissions.settings(workRole.roleId());
        AppliedDsl.State state = applied.state();
        return new Snapshot(workRole, settings, state.model(), state.model() == null ? null : state.hash());
    }

    /** 対象が DSL にあるか。 */
    public static boolean inDsl(DslModel model, Target target) {
        if (model == null) {
            return false;
        }
        var schema = model.schemas().get(target.schemaName());
        if (schema == null) {
            return false;
        }
        if (target.isSchema()) {
            return true;
        }
        var table = schema.tables().get(target.tableName());
        if (table == null) {
            return false;
        }
        return !target.isColumn() || table.columns().containsKey(target.columnName());
    }
}
