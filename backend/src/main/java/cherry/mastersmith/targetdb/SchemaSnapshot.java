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

package cherry.mastersmith.targetdb;

import java.util.List;

/**
 * 対象DB のスキーマの写し（設定のスキーマ1つ）。接続情報は持たない。
 *
 * @param schemaName 設定のスキーマ名（MySQL・MariaDB ではデータベース名）
 * @param product 製品
 * @param tables テーブルとビュー
 */
public record SchemaSnapshot(String schemaName, DbProduct product, List<Table> tables) {

    public SchemaSnapshot {
        tables = List.copyOf(tables);
    }

    /** テーブルかビュー。 */
    public record Table(
            String name,
            boolean view,
            String comment,
            List<Column> columns,
            List<String> primaryKey,
            List<ForeignKey> foreignKeys) {
        public Table {
            columns = List.copyOf(columns);
            primaryKey = List.copyOf(primaryKey);
            foreignKeys = List.copyOf(foreignKeys);
        }

        public java.util.Optional<Column> column(String columnName) {
            return columns.stream().filter(c -> c.name().equals(columnName)).findFirst();
        }
    }

    /**
     * カラム（定義の順）。
     *
     * @param typeName 型の名前（MySQL・MariaDB は DATA_TYPE、PostgreSQL は udt_name）
     * @param columnType 型の全体の表記（MySQL・MariaDB の COLUMN_TYPE。無ければ null）
     * @param length 長さ（文字の最大の長さ）
     * @param precision 数の精度
     * @param scale 小数の桁
     * @param datetimePrecision 日時・時刻の秒の端数の桁
     * @param nullable NULL を許すか
     * @param hasDefault 既定値があるか
     * @param comment コメント
     */
    public record Column(
            String name,
            String typeName,
            String columnType,
            Long length,
            Long precision,
            Long scale,
            Long datetimePrecision,
            boolean nullable,
            boolean hasDefault,
            String comment) {}

    /** 外部キー。 */
    public record ForeignKey(List<String> columns, String referencedTable, List<String> referencedColumns) {
        public ForeignKey {
            columns = List.copyOf(columns);
            referencedColumns = List.copyOf(referencedColumns);
        }
    }

    public java.util.Optional<Table> table(String tableName) {
        return tables.stream().filter(t -> t.name().equals(tableName)).findFirst();
    }
}
