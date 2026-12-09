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

/**
 * 権限の設定の対象（ROLE-030）。表では下の階層が無いとき空の文字列で持つ。
 *
 * @param schemaName スキーマ名
 * @param tableName テーブル名（スキーマの対象は null）
 * @param columnName カラム名（スキーマ・テーブルの対象は null）
 */
public record Target(String schemaName, String tableName, String columnName) {

    public static Target schema(String schema) {
        return new Target(schema, null, null);
    }

    public static Target table(String schema, String table) {
        return new Target(schema, table, null);
    }

    public static Target column(String schema, String table, String column) {
        return new Target(schema, table, column);
    }

    public boolean isSchema() {
        return tableName == null;
    }

    public boolean isColumn() {
        return columnName != null;
    }

    /** 表の列の値（無い階層は空の文字列）。 */
    public String tableKey() {
        return tableName == null ? "" : tableName;
    }

    public String columnKey() {
        return columnName == null ? "" : columnName;
    }

    /** 表の列の値から作る。 */
    public static Target fromKeys(String schema, String table, String column) {
        return new Target(
                schema,
                table == null || table.isEmpty() ? null : table,
                column == null || column.isEmpty() ? null : column);
    }

    /** 並べる順（スキーマ名 → テーブル名 → カラム名。下位の名前が無いものが先）。 */
    public static int compare(Target a, Target b) {
        int c = cmp(a.schemaName, b.schemaName);
        if (c != 0) {
            return c;
        }
        c = cmp(a.tableKey(), b.tableKey());
        if (c != 0) {
            return c;
        }
        return cmp(a.columnKey(), b.columnKey());
    }

    private static int cmp(String a, String b) {
        int i = 0;
        int j = 0;
        while (i < a.length() && j < b.length()) {
            int ca = a.codePointAt(i);
            int cb = b.codePointAt(j);
            if (ca != cb) {
                return Integer.compare(ca, cb);
            }
            i += Character.charCount(ca);
            j += Character.charCount(cb);
        }
        return Integer.compare(a.length() - i, b.length() - j);
    }
}
