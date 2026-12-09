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

package cherry.mastersmith.business;

import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.permission.Effective;
import cherry.mastersmith.permission.Target;
import cherry.mastersmith.permission.UserPermissions;
import cherry.mastersmith.targetdb.TargetDbSettings;
import org.springframework.stereotype.Component;

/** テーブルの判定（BIZ-015 の 4〜6・BIZ-035）。権限の写しは要求1件で1回だけ取る。 */
@Component
public class TableContexts {

    private final UserPermissions permissions;
    private final TargetDbSettings settings;

    public TableContexts(UserPermissions permissions, TargetDbSettings settings) {
        this.permissions = permissions;
        this.settings = settings;
    }

    /** DSL 未適用 404・DSL に無い 404・主権限 NONE 403 を判定してテーブルの材料を作る。 */
    public TableContext resolve(long userId, String schema, String table) {
        UserPermissions.Snapshot snapshot = permissions.snapshot(userId);
        DslModel model = snapshot.model();
        if (model == null) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_DSL_NOT_APPLIED);
        }
        if (schema == null || table == null) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_TABLE_NOT_FOUND);
        }
        DslModel.TableDef def = model.table(schema, table)
                .orElseThrow(() -> BusinessErrors.of(ProblemCodes.BUSINESS_TABLE_NOT_FOUND));
        Effective tableEffective = snapshot.effective(Target.table(schema, table));
        if (!tableEffective.visible()) {
            throw BusinessErrors.of(ProblemCodes.ACCESS_DENIED);
        }
        return new TableContext(snapshot, schema, def, tableEffective, settings.product(), settings.writeEnabled());
    }
}
