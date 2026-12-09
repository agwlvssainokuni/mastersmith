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

import cherry.mastersmith.dsl.DslLimits;
import cherry.mastersmith.targetdb.DbProduct;
import cherry.mastersmith.targetdb.SchemaSnapshot;
import cherry.mastersmith.targetdb.SchemaSnapshot.Column;
import cherry.mastersmith.targetdb.SchemaSnapshot.ForeignKey;
import cherry.mastersmith.targetdb.SchemaSnapshot.Table;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Represent;
import org.yaml.snakeyaml.representer.Representer;

/**
 * 対象DB のスキーマの写しから既定の DSL を作る（DSL-100〜110）。同じ写しからはいつも同じバイト列を作る。
 */
public final class DslGenerator {

    static final String HEADER = "# generated from the target database schema by MasterSmith\n";
    static final int COMMENT_MAX = 4096;

    private static final Set<String> SHORT_OR_LONG_TEXT = Set.of("char", "varchar", "nchar", "nvarchar", "bpchar");
    private static final Set<String> LONG_TEXT = Set.of("tinytext", "text", "mediumtext", "longtext", "clob");
    private static final Set<String> NUMBERS = Set.of(
            "tinyint",
            "smallint",
            "mediumint",
            "int",
            "integer",
            "bigint",
            "decimal",
            "numeric",
            "float",
            "double",
            "real",
            "int2",
            "int4",
            "int8",
            "float4",
            "float8");
    private static final Set<String> INTEGERS = Set.of("tinyint", "smallint", "mediumint", "int", "integer", "bigint");
    private static final Pattern UNSIGNED = Pattern.compile("(^|\\s)unsigned(\\s|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TINYINT_ONE = Pattern.compile("(?i)tinyint\\(1\\)(\\s.*)?");

    /** 型の分類（DSL-106）。 */
    enum Category {
        SHORT_TEXT,
        LONG_TEXT,
        BOOLEAN,
        NUMBER,
        DATE,
        DATETIME,
        TIME,
        UNSUPPORTED
    }

    private DslGenerator() {}

    /** 生成する（大きさの上限を超えたら例外）。 */
    public static byte[] generate(SchemaSnapshot snapshot) {
        List<Table> tables = new ArrayList<>(snapshot.tables());
        tables.sort(
                Comparator.comparing((Table t) -> t.name().toLowerCase(Locale.ROOT), DslGenerator::compareCodePoints)
                        .thenComparing(Table::name, DslGenerator::compareCodePoints));
        String schema = snapshot.schemaName();
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", DslLimits.SUPPORTED_VERSION);
        List<Object> menus = new ArrayList<>();
        Map<String, Object> tableMap = new LinkedHashMap<>();
        for (Table table : tables) {
            Map<String, Object> menu = new LinkedHashMap<>();
            menu.put("label", label(table.comment(), table.name()));
            menu.put("table", map("schema", schema, "name", table.name()));
            menus.add(menu);
            tableMap.put(table.name(), table(table, snapshot));
        }
        root.put("menus", menus);
        Map<String, Object> schemaBody = new LinkedHashMap<>();
        schemaBody.put("label", map("ja", schema, "en", schema));
        schemaBody.put("tables", tableMap);
        root.put("schemas", map(schema, schemaBody));
        byte[] bytes = (HEADER + dump(root)).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > DslLimits.MAX_BYTES) {
            throw new IllegalStateException("generated DSL exceeds the size limit");
        }
        return bytes;
    }

    static int compareCodePoints(String a, String b) {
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

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    /** 表示名（DSL-103）。 */
    static Map<String, Object> label(String comment, String name) {
        String cleaned = cleanComment(comment);
        return map("ja", cleaned == null ? name : cleaned, "en", name);
    }

    static String cleanComment(String comment) {
        if (comment == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        comment.codePoints().forEach(cp -> {
            boolean control = (cp <= 0x1F && cp != 0x0A && cp != 0x09) || cp == 0x7F || (cp >= 0x80 && cp <= 0x9F);
            if (!control) {
                sb.appendCodePoint(cp);
            }
        });
        String cleaned = sb.toString();
        if (cleaned.isBlank()) {
            return null;
        }
        if (cleaned.codePointCount(0, cleaned.length()) > COMMENT_MAX) {
            cleaned = cleaned.substring(0, cleaned.offsetByCodePoints(0, COMMENT_MAX));
        }
        return cleaned;
    }

    private static Map<String, Object> table(Table table, SchemaSnapshot snapshot) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("label", label(table.comment(), table.name()));
        body.put("view", table.view());
        List<ForeignKey> fks = new ArrayList<>();
        if (!table.view()) {
            for (ForeignKey fk : table.foreignKeys()) {
                var referenced = snapshot.table(fk.referencedTable());
                if (referenced.isPresent()
                        && fk.referencedColumns().stream()
                                .allMatch(c -> referenced.get().column(c).isPresent())) {
                    fks.add(fk);
                }
            }
        }
        body.put("primaryKey", table.view() ? List.of() : new ArrayList<>(table.primaryKey()));
        List<Object> fkList = new ArrayList<>();
        for (ForeignKey fk : fks) {
            fkList.add(map(
                    "columns", new ArrayList<>(fk.columns()),
                    "referencedTable", fk.referencedTable(),
                    "referencedColumns", new ArrayList<>(fk.referencedColumns())));
        }
        body.put("foreignKeys", fkList);
        Map<String, ForeignKey> singleColumnFk = new HashMap<>();
        for (ForeignKey fk : fks) {
            if (fk.columns().size() == 1) {
                singleColumnFk.putIfAbsent(fk.columns().getFirst(), fk);
            }
        }
        List<String> pk = table.view() ? List.of() : table.primaryKey();
        Map<String, Object> columns = new LinkedHashMap<>();
        long order = 0;
        for (Column column : table.columns()) {
            Category category = category(column);
            Defaults d = Defaults.of(category);
            ForeignKey fk = singleColumnFk.get(column.name());
            String formPart = fk != null ? "select" : d.formPart;
            String operator = fk != null ? "CHOICE" : d.operator;
            if (fk == null && operator != null && pk.contains(column.name())) {
                operator = "EQUALS";
            }
            boolean listed = d.listed;
            Long listOrder = listed ? ++order : null;
            String defaultSort = listed && !pk.isEmpty() && pk.getFirst().equals(column.name()) ? "ASC" : null;
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("label", label(column.comment(), column.name()));
            Long length = column.length() == null || column.length() > Integer.MAX_VALUE ? null : column.length();
            c.put(
                    "dbType",
                    map(
                            "name", typeName(column),
                            "length", length,
                            "precision", precision(column, category, snapshot.product()),
                            "scale", column.scale(),
                            "nullable", column.nullable()));
            c.put("formPart", formPart);
            c.put(
                    "search",
                    map("enabled", operator != null, "operator", operator, "default", null, "collapsed", false));
            c.put(
                    "list",
                    map(
                            "visible", listed,
                            "order", listOrder,
                            "width", null,
                            "sortable", listed,
                            "defaultSort", defaultSort,
                            "format", d.format));
            c.put("detail", map("visible", d.detailVisible));
            List<Object> validations = new ArrayList<>();
            if (!column.nullable() && !column.hasDefault()) {
                validations.add(map("type", "required", "origin", "DB"));
            }
            if ((category == Category.SHORT_TEXT || category == Category.LONG_TEXT) && length != null) {
                validations.add(map("type", "maxLength", "value", length, "origin", "DB"));
            }
            c.put("validations", validations);
            c.put(
                    "options",
                    fk == null
                            ? null
                            : map(
                                    "source", "REFERENCE",
                                    "table", fk.referencedTable(),
                                    "valueColumn", fk.referencedColumns().getFirst(),
                                    "labelColumn", fk.referencedColumns().getFirst()));
            columns.put(column.name(), c);
        }
        body.put("columns", columns);
        return body;
    }

    /** 分類ごとの初期値（DSL-107）。 */
    private record Defaults(String formPart, String operator, boolean listed, boolean detailVisible, String format) {
        static Defaults of(Category category) {
            return switch (category) {
                case SHORT_TEXT -> new Defaults("text", "CONTAINS", true, true, null);
                case LONG_TEXT -> new Defaults("textarea", "CONTAINS", false, true, null);
                case NUMBER -> new Defaults("number", "RANGE", true, true, "NUMBER_GROUPED");
                case BOOLEAN -> new Defaults("checkbox", "CHOICE", true, true, "BOOLEAN_YES_NO");
                case DATE -> new Defaults("date", "RANGE", true, true, "DATE");
                case DATETIME -> new Defaults("datetime", "RANGE", true, true, "DATETIME");
                case TIME -> new Defaults("text", "EQUALS", true, true, "TIME");
                case UNSUPPORTED -> new Defaults("text", null, false, false, null);
            };
        }
    }

    /** 型の分類（DSL-106）。 */
    static Category category(Column column) {
        String type = column.typeName().toLowerCase(Locale.ROOT);
        if (SHORT_OR_LONG_TEXT.contains(type)) {
            return column.length() != null && column.length() <= 255 ? Category.SHORT_TEXT : Category.LONG_TEXT;
        }
        if (LONG_TEXT.contains(type)) {
            return Category.LONG_TEXT;
        }
        if (type.equals("boolean") || type.equals("bool")) {
            return Category.BOOLEAN;
        }
        if (type.equals("tinyint")
                && column.columnType() != null
                && TINYINT_ONE.matcher(column.columnType().strip()).matches()) {
            return Category.BOOLEAN;
        }
        if (type.equals("bit") && column.precision() != null && column.precision() == 1) {
            return Category.BOOLEAN;
        }
        if (NUMBERS.contains(type)) {
            return Category.NUMBER;
        }
        if (type.equals("date")) {
            return Category.DATE;
        }
        if (type.equals("datetime") || type.equals("timestamp") || type.equals("timestamptz")) {
            return Category.DATETIME;
        }
        if (type.equals("time") || type.equals("timetz")) {
            return Category.TIME;
        }
        return Category.UNSUPPORTED;
    }

    static String typeName(Column column) {
        String lower = column.typeName().toLowerCase(Locale.ROOT);
        if (INTEGERS.contains(lower)
                && column.columnType() != null
                && UNSIGNED.matcher(column.columnType()).find()) {
            return column.typeName() + " unsigned";
        }
        return column.typeName();
    }

    static Long precision(Column column, Category category, DbProduct product) {
        if (category == Category.DATETIME || category == Category.TIME) {
            long defaultDigits = product == DbProduct.POSTGRESQL ? 6 : 0;
            Long digits = column.datetimePrecision();
            return digits == null || digits == defaultDigits ? null : digits;
        }
        if (category == Category.DATE
                || column.typeName().toLowerCase(Locale.ROOT).startsWith("interval")) {
            return null;
        }
        return column.precision();
    }

    private static String dump(Map<String, Object> root) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(2);
        options.setIndentWithIndicator(true);
        options.setWidth(Integer.MAX_VALUE);
        options.setSplitLines(false);
        options.setLineBreak(DumperOptions.LineBreak.UNIX);
        options.setAllowUnicode(true);
        options.setDereferenceAliases(true);
        return new Yaml(new QuotingRepresenter(options), options).dump(root);
    }

    /** 改行の文字を含む文字列は二重引用符の形で書く。 */
    private static final class QuotingRepresenter extends Representer {
        QuotingRepresenter(DumperOptions options) {
            super(options);
            Represent original = this.representers.get(String.class);
            this.representers.put(String.class, data -> {
                String value = (String) data;
                if (value.indexOf('\n') >= 0
                        || value.indexOf('\r') >= 0
                        || value.indexOf('\u0085') >= 0
                        || value.indexOf(' ') >= 0
                        || value.indexOf(' ') >= 0) {
                    return representScalar(Tag.STR, value, DumperOptions.ScalarStyle.DOUBLE_QUOTED);
                }
                Node node = original.representData(data);
                return node;
            });
        }
    }
}
