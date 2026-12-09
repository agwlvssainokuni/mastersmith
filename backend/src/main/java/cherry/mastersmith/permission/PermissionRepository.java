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

import cherry.mastersmith.common.persistence.JdbcTimes;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** ロールの権限の設定（{@code permission_settings}。IDB-019）。 */
@Repository
public class PermissionRepository {

    private final JdbcClient jdbc;

    public PermissionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** ロールの明示の設定をすべて読む。 */
    public Map<Target, Setting> settings(long roleId) {
        Map<Target, Setting> map = new LinkedHashMap<>();
        jdbc.sql("SELECT schema_name, table_name, column_name, main_permission, create_permission, delete_permission"
                        + " FROM permission_settings WHERE role_id = ?")
                .param(roleId)
                .query((rs, n) -> {
                    Boolean create = (Boolean) rs.getObject("create_permission");
                    Boolean delete = (Boolean) rs.getObject("delete_permission");
                    map.put(
                            Target.fromKeys(
                                    rs.getString("schema_name"),
                                    rs.getString("table_name"),
                                    rs.getString("column_name")),
                            new Setting(rs.getString("main_permission"), create, delete));
                    return null;
                })
                .list();
        return map;
    }

    /** 対象の行を書く（空の設定なら消す）。 */
    public void put(long roleId, Target target, Setting setting, Instant now) {
        delete(roleId, target);
        if (setting.isEmpty()) {
            return;
        }
        jdbc.sql("INSERT INTO permission_settings (role_id, schema_name, table_name, column_name, main_permission,"
                        + " create_permission, delete_permission, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
                .params(
                        roleId,
                        target.schemaName(),
                        target.tableKey(),
                        target.columnKey(),
                        setting.main(),
                        setting.create(),
                        setting.delete(),
                        JdbcTimes.toDb(now))
                .update();
    }

    public int delete(long roleId, Target target) {
        return jdbc.sql("DELETE FROM permission_settings WHERE role_id = ? AND schema_name = ? AND table_name = ?"
                        + " AND column_name = ?")
                .params(roleId, target.schemaName(), target.tableKey(), target.columnKey())
                .update();
    }

    /** ロールの設定をすべて消す。 */
    public void deleteAll(long roleId) {
        jdbc.sql("DELETE FROM permission_settings WHERE role_id = ?")
                .param(roleId)
                .update();
    }
}
