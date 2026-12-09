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

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** テストのロールと権限を内部DB に直接作る。 */
@Component
public class TestRoles {

    private final JdbcClient jdbc;

    public TestRoles(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** ロールを作り、利用者に割り当てる。 */
    public long roleFor(long userId) {
        String name = "R" + UUID.randomUUID();
        jdbc.sql("INSERT INTO roles (name, name_key, created_at, updated_at) VALUES (?, ?, ?, ?)")
                .params(name, name.toLowerCase(), now(), now())
                .update();
        long roleId = jdbc.sql("SELECT role_id FROM roles WHERE name = ?")
                .param(name)
                .query(Long.class)
                .single();
        jdbc.sql("INSERT INTO user_role_assignments (role_id, user_id, assigned_at) VALUES (?, ?, ?)")
                .params(roleId, userId, now())
                .update();
        return roleId;
    }

    /** 権限を設定する（table・column は無ければ null）。 */
    public void set(
            long roleId, String schema, String table, String column, String main, Boolean create, Boolean delete) {
        jdbc.sql("INSERT INTO permission_settings (role_id, schema_name, table_name, column_name, main_permission,"
                        + " create_permission, delete_permission, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
                .params(
                        roleId,
                        schema,
                        table == null ? "" : table,
                        column == null ? "" : column,
                        main,
                        create,
                        delete,
                        now())
                .update();
    }
}
