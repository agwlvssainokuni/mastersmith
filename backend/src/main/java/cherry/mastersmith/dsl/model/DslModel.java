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
package cherry.mastersmith.dsl.model;

import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/**
 * 検証を通った DSL を解釈した、変更できない値の木。対象DB の接続情報と権限は持たない（DSL-062）。
 */
public record DslModel(int version, List<MenuItem> menus, Map<String, SchemaDef> schemas) {

    public DslModel {
        menus = List.copyOf(menus);
        schemas = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(schemas));
    }

    /** 表示名。 */
    public record Label(String ja, String en) {}

    /** テーブルの指し先。 */
    public record TableRef(String schema, String name) {}

    /** メニューの項目。 */
    public record MenuItem(Label label, String icon, TableRef table, List<MenuItem> items) {
        public MenuItem {
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    /** スキーマ。 */
    public record SchemaDef(String name, Label label, Map<String, TableDef> tables) {
        public SchemaDef {
            tables = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(tables));
        }
    }

    /** 外部キー。 */
    public record ForeignKey(List<String> columns, String referencedTable, List<String> referencedColumns) {}

    /** テーブル。 */
    public record TableDef(
            String name,
            Label label,
            boolean view,
            List<String> primaryKey,
            List<ForeignKey> foreignKeys,
            Map<String, ColumnDef> columns) {
        public TableDef {
            primaryKey = List.copyOf(primaryKey);
            foreignKeys = List.copyOf(foreignKeys);
            columns = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(columns));
        }
    }

    /** DB 上の型。 */
    public record DbType(String name, Long length, Long precision, Long scale, boolean nullable) {}

    /** 検索の設定。 */
    public record Search(boolean enabled, String operator, String defaultValue, boolean collapsed) {}

    /** 一覧の設定。 */
    public record ListSetting(
            boolean visible, Long order, Long width, boolean sortable, String defaultSort, String format) {}

    /** バリデーション。 */
    public record Validation(String type, JsonNode value, String origin, Label message) {}

    /** 固定の選択肢。 */
    public record OptionItem(String value, Label label) {}

    /** 参照ピッカーの検索の項目。 */
    public record LookupSearch(String column, String operator) {}

    /** 参照ピッカーの一覧の列。 */
    public record LookupList(String column, long order) {}

    /** 選択肢の出どころ。 */
    public record Options(
            String source,
            List<OptionItem> items,
            String table,
            String valueColumn,
            String labelColumn,
            List<LookupSearch> lookupSearch,
            List<LookupList> lookupList) {}

    /** カラム。比べるため validations・options の元の値も持つ。 */
    public record ColumnDef(
            String name,
            Label label,
            DbType dbType,
            String formPart,
            Search search,
            ListSetting list,
            boolean detailVisible,
            List<Validation> validations,
            Options options,
            JsonNode rawValidations,
            JsonNode rawOptions) {
        public ColumnDef {
            validations = List.copyOf(validations);
        }
    }

    /** 唯一のスキーマ。 */
    public SchemaDef schema() {
        return schemas.values().iterator().next();
    }

    /** テーブルを探す（大文字と小文字を区別する）。 */
    public java.util.Optional<TableDef> table(String schemaName, String tableName) {
        SchemaDef s = schemas.get(schemaName);
        return s == null
                ? java.util.Optional.empty()
                : java.util.Optional.ofNullable(s.tables().get(tableName));
    }
}
