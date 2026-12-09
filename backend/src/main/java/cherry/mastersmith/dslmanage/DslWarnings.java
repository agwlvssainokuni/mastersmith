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
package cherry.mastersmith.dslmanage;

import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.DbType;
import cherry.mastersmith.dsl.model.DslModel.SchemaDef;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import cherry.mastersmith.targetdb.SchemaSnapshot;
import cherry.mastersmith.targetdb.TargetDbException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 照合の警告（DSL-087）。警告は失敗にしない。 */
public final class DslWarnings {

    /** 警告の1件。 */
    public record Warning(String kind, String path, String message) {}

    private DslWarnings() {}

    /** 対象DB を使えなかったときの警告（1件だけ）。 */
    public static List<Warning> unavailable(TargetDbException.Reason reason, DisplayLanguage lang) {
        boolean en = lang == DisplayLanguage.EN;
        return switch (reason) {
            case UNCONFIGURED ->
                List.of(new Warning(
                        "TARGET_UNCONFIGURED",
                        null,
                        en
                                ? "The DSL could not be compared because the target database is not configured."
                                : "対象DB の接続先が設定されていないため、照合できませんでした。"));
            case TIMEOUT ->
                List.of(new Warning(
                        "TARGET_UNAVAILABLE",
                        null,
                        en
                                ? "The DSL could not be compared because the target database did not respond in time."
                                : "対象DB が時間内に応答しなかったため、照合できませんでした。"));
            case CONNECTION_FAILED ->
                List.of(new Warning(
                        "TARGET_UNAVAILABLE",
                        null,
                        en
                                ? "The DSL could not be compared because the target database could not be connected."
                                : "対象DB に接続できなかったため、照合できませんでした。"));
        };
    }

    /** モデルを写しと比べる。 */
    public static List<Warning> compare(DslModel model, SchemaSnapshot snapshot, DisplayLanguage lang) {
        boolean en = lang == DisplayLanguage.EN;
        List<Warning> warnings = new ArrayList<>();
        for (SchemaDef s : model.schemas().values()) {
            String schemaPath = "schemas." + s.name();
            if (!s.name().equals(snapshot.schemaName())) {
                warnings.add(new Warning(
                        "SCHEMA_MISMATCH",
                        schemaPath,
                        en
                                ? "The tables could not be compared because the DSL schema \"" + s.name()
                                        + "\" differs from the schema configured for the target database."
                                : "DSL のスキーマ「" + s.name() + "」は対象DB の設定のスキーマと違うため、テーブルを照合できませんでした。"));
                continue;
            }
            for (TableDef t : s.tables().values()) {
                String tablePath = schemaPath + ".tables." + t.name();
                var table = snapshot.table(t.name());
                if (table.isEmpty()) {
                    warnings.add(new Warning(
                            "TABLE_MISSING",
                            tablePath,
                            en
                                    ? "The table \"" + t.name() + "\" does not exist in the target database."
                                    : "対象DB にテーブル「" + t.name() + "」がありません。"));
                    continue;
                }
                for (ColumnDef c : t.columns().values()) {
                    String columnPath = tablePath + ".columns." + c.name();
                    var column = table.get().column(c.name());
                    if (column.isEmpty()) {
                        warnings.add(new Warning(
                                "COLUMN_MISSING",
                                columnPath,
                                en
                                        ? "The column \"" + c.name() + "\" does not exist in the table \"" + t.name()
                                                + "\" of the target database."
                                        : "対象DB のテーブル「" + t.name() + "」にカラム「" + c.name() + "」がありません。"));
                        continue;
                    }
                    if (!sameType(c.dbType(), column.get())) {
                        String dsl = describe(
                                c.dbType().name(),
                                c.dbType().length(),
                                c.dbType().precision(),
                                c.dbType().scale());
                        Long len = column.get().length();
                        String db = describe(
                                column.get().typeName(),
                                len == null || len > Integer.MAX_VALUE ? null : len,
                                targetPrecision(column.get()),
                                column.get().scale());
                        warnings.add(new Warning(
                                "TYPE_MISMATCH",
                                columnPath,
                                en
                                        ? "The type of the column \"" + t.name() + "." + c.name()
                                                + "\" differs from the target database (DSL: " + dsl
                                                + ", target database: "
                                                + db + ")."
                                        : "カラム「" + t.name() + "." + c.name() + "」の型が対象DB と違います（DSL: " + dsl + "、対象DB: "
                                                + db + "）。"));
                    }
                }
            }
        }
        return warnings;
    }

    private static Long targetPrecision(SchemaSnapshot.Column column) {
        return column.precision() != null ? column.precision() : column.datetimePrecision();
    }

    static boolean sameType(DbType dsl, SchemaSnapshot.Column db) {
        String dslName = dsl.name().toLowerCase(Locale.ROOT);
        String dbName = db.typeName().toLowerCase(Locale.ROOT);
        boolean nameMatches = dslName.equals(dbName)
                || dslName.equals(dbName + " unsigned")
                || dslName.replaceAll("\\(.*\\)", "").replace("  ", " ").equals(dbName + " unsigned");
        if (!nameMatches) {
            return false;
        }
        Long length = db.length() == null || db.length() > Integer.MAX_VALUE ? null : db.length();
        if (dsl.length() != null && !dsl.length().equals(length)) {
            return false;
        }
        if (dsl.precision() != null && !dsl.precision().equals(targetPrecision(db))) {
            return false;
        }
        return dsl.scale() == null || dsl.scale().equals(db.scale());
    }

    static String describe(String name, Long length, Long precision, Long scale) {
        if (length != null) {
            return name + "(" + length + ")";
        }
        if (precision != null) {
            return scale == null ? name + "(" + precision + ")" : name + "(" + precision + "," + scale + ")";
        }
        return name;
    }
}
