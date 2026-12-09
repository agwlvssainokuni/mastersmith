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

import java.util.Map;

/**
 * 実効の値と継承の元（ROLE-032）。
 *
 * @param main 実効の主権限
 * @param create 実効の作成
 * @param delete 実効の削除
 * @param mainFrom 主権限の継承の元
 */
public record Effective(String main, boolean create, boolean delete, String mainFrom) {

    public static final String NONE = "NONE";
    public static final String READ = "READ";
    public static final String FULL = "FULL";
    public static final Effective DENIED = new Effective(NONE, false, false, "DEFAULT");

    /** 応答の形 {main, create, delete}。 */
    public Map<String, Object> values() {
        return Map.of("main", main, "create", create, "delete", delete);
    }

    public boolean visible() {
        return !NONE.equals(main);
    }

    /** 1つのロールの明示の設定から、対象の実効の値を求める。 */
    public static Effective of(Map<Target, Setting> settings, Target target) {
        Setting schema = settings.getOrDefault(Target.schema(target.schemaName()), Setting.EMPTY);
        Setting table = target.isSchema()
                ? Setting.EMPTY
                : settings.getOrDefault(Target.table(target.schemaName(), target.tableName()), Setting.EMPTY);
        Setting column = target.isColumn() ? settings.getOrDefault(target, Setting.EMPTY) : Setting.EMPTY;
        String main;
        String from;
        if (column.main() != null) {
            main = column.main();
            from = "EXPLICIT";
        } else if (table.main() != null) {
            main = table.main();
            from = target.isColumn() ? "TABLE" : "EXPLICIT";
        } else if (schema.main() != null) {
            main = schema.main();
            from = target.isSchema() ? "EXPLICIT" : "SCHEMA";
        } else {
            main = NONE;
            from = "DEFAULT";
        }
        boolean create = table.create() != null ? table.create() : schema.create() != null && schema.create();
        boolean delete = table.delete() != null ? table.delete() : schema.delete() != null && schema.delete();
        return new Effective(main, create, delete, from);
    }
}
