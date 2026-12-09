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

import cherry.mastersmith.business.value.ColumnType;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import cherry.mastersmith.permission.Effective;
import cherry.mastersmith.permission.Target;
import cherry.mastersmith.permission.UserPermissions;
import cherry.mastersmith.targetdb.DbProduct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 1回の要求の中の、テーブルの権限と定義の材料（6節）。権限の写しを取り直さない。 */
public final class TableContext {

    /** 読めるカラム（主権限が READ か FULL）。 */
    public record Column(ColumnDef def, Effective effective, ColumnType type, ColumnRules rules) {

        public String name() {
            return def.name();
        }

        public boolean full() {
            return Effective.FULL.equals(effective.main());
        }

        public boolean password() {
            return "password".equals(def.formPart());
        }

        /** 値を読んで返すか（password と BINARY は読まない。BIZ-064）。 */
        public boolean valueReadable() {
            return !password() && type.valueType() != ValueType.BINARY;
        }

        /** 作成で入力できるか（BIZ-038）。 */
        public boolean editableOnCreate() {
            ValueType vt = type.valueType();
            return def.detailVisible() && full() && vt != ValueType.BINARY && vt != ValueType.OTHER;
        }
    }

    /** 検索の項目（BIZ-021・BIZ-027）。 */
    public record SearchField(Column column, String operator, List<OptionItem> options) {}

    /** 並べ替えのキー。 */
    public record SortKey(Column column, boolean descending) {}

    private final UserPermissions.Snapshot snapshot;
    private final String schemaName;
    private final TableDef table;
    private final Effective tableEffective;
    private final DbProduct product;
    private final boolean writeConfigured;
    private final Map<String, Column> readable;
    private final boolean detailAllowed;

    TableContext(
            UserPermissions.Snapshot snapshot,
            String schemaName,
            TableDef table,
            Effective tableEffective,
            DbProduct product,
            boolean writeConfigured) {
        this.snapshot = snapshot;
        this.schemaName = schemaName;
        this.table = table;
        this.tableEffective = tableEffective;
        this.product = product;
        this.writeConfigured = writeConfigured;
        Map<String, Column> cols = new LinkedHashMap<>();
        for (ColumnDef def : table.columns().values()) {
            Effective e = snapshot.effective(Target.column(schemaName, table.name(), def.name()));
            if (!e.visible()) {
                continue;
            }
            Long length = def.dbType().length();
            Long precision = def.dbType().precision();
            ColumnType type = ColumnType.of(def.dbType().name(), def.formPart(), length, precision, product);
            cols.put(def.name(), new Column(def, e, type, ColumnRules.of(def, type)));
        }
        this.readable = Collections.unmodifiableMap(cols);
        boolean detail = !table.primaryKey().isEmpty();
        for (String pk : table.primaryKey()) {
            Column c = cols.get(pk);
            if (c == null
                    || c.type().valueType() == ValueType.BINARY
                    || !c.type().equalityUsable()) {
                detail = false;
                break;
            }
        }
        this.detailAllowed = detail;
    }

    public UserPermissions.Snapshot snapshot() {
        return snapshot;
    }

    public DslModel model() {
        return snapshot.model();
    }

    public DefinitionId definitionId() {
        return new DefinitionId(
                snapshot.dslHash(),
                snapshot.workRole() == null ? null : snapshot.workRole().roleId());
    }

    public String schemaName() {
        return schemaName;
    }

    public TableDef table() {
        return table;
    }

    public Effective tableEffective() {
        return tableEffective;
    }

    public DbProduct product() {
        return product;
    }

    public boolean writeConfigured() {
        return writeConfigured;
    }

    /** 読めるカラム（DSL の順）。 */
    public Map<String, Column> readable() {
        return readable;
    }

    /** 名前が読めるカラムなら名前、そうでなければ ""（BIZ-012）。 */
    public String fieldName(String name) {
        return name != null && readable.containsKey(name) ? name : "";
    }

    public boolean detailAllowed() {
        return detailAllowed;
    }

    /** DSL のカラムの型（読めないカラムも求める）。 */
    public ColumnType typeOf(String name) {
        Column c = readable.get(name);
        if (c != null) {
            return c.type();
        }
        ColumnDef def = table.columns().get(name);
        return ColumnType.of(
                def.dbType().name(),
                def.formPart(),
                def.dbType().length(),
                def.dbType().precision(),
                product);
    }

    public List<Column> primaryKey() {
        return table.primaryKey().stream().map(readable::get).toList();
    }

    public boolean editableOnUpdate(Column c) {
        return c.editableOnCreate() && !table.primaryKey().contains(c.name());
    }

    /** 許す操作（BIZ-037）。 */
    public List<String> operations() {
        List<String> ops = new ArrayList<>();
        ops.add("LIST");
        if (detailAllowed) {
            ops.add("DETAIL");
        }
        if (!table.view() && writeConfigured && tableEffective.create()) {
            ops.add("CREATE");
        }
        if (detailAllowed
                && !table.view()
                && writeConfigured
                && readable.values().stream().anyMatch(this::editableOnUpdate)) {
            ops.add("UPDATE");
        }
        if (detailAllowed && !table.view() && writeConfigured && tableEffective.delete()) {
            ops.add("DELETE");
        }
        return ops;
    }

    /** 行えない操作の理由（BIZ-022）。 */
    public String restrictionReason() {
        if (table.view()) {
            return "VIEW";
        }
        if (table.primaryKey().isEmpty()) {
            return "NO_PRIMARY_KEY";
        }
        for (String pk : table.primaryKey()) {
            if (!readable.containsKey(pk)) {
                return "PRIMARY_KEY_HIDDEN";
            }
        }
        return null;
    }

    private static final Comparator<Column> BY_LIST_ORDER = Comparator.comparing(
            (Column c) -> c.def().list() == null ? null : c.def().list().order(),
            Comparator.nullsLast(Comparator.naturalOrder()));

    /** 一覧の列（list.visible のカラムを list.order の昇順。BIZ-019）。 */
    public List<Column> listColumns() {
        return readable.values().stream()
                .filter(c -> c.def().list() != null && c.def().list().visible())
                .sorted(BY_LIST_ORDER)
                .toList();
    }

    /** 詳細の列（detail.visible のカラムを DSL の順）。 */
    public List<Column> detailColumns() {
        return readable.values().stream().filter(c -> c.def().detailVisible()).toList();
    }

    /** 並べ替えに使えるか（BIZ-029）。 */
    public static boolean sortable(Column c) {
        ValueType vt = c.type().valueType();
        return !c.password()
                && vt != ValueType.BINARY
                && vt != ValueType.OTHER
                && c.def().list() != null
                && c.def().list().sortable();
    }

    public List<Column> sortableColumns() {
        return readable.values().stream().filter(TableContext::sortable).toList();
    }

    /** 既定の並び（list.defaultSort を持つ並べ替えに使えるカラムを list.order の順）。 */
    public List<SortKey> defaultSort() {
        return readable.values().stream()
                .filter(c -> sortable(c) && c.def().list().defaultSort() != null)
                .sorted(BY_LIST_ORDER)
                .map(c -> new SortKey(
                        c, "DESC".equals(c.def().list().defaultSort().toUpperCase(Locale.ROOT))))
                .toList();
    }

    /** 行を見分ける値のカラム（BIZ-023）。 */
    public List<String> rowLabelColumns() {
        if (!detailAllowed) {
            return List.of();
        }
        List<Column> list = listColumns();
        Set<String> listNames = new LinkedHashSet<>();
        list.forEach(c -> listNames.add(c.name()));
        if (listNames.containsAll(table.primaryKey())) {
            return table.primaryKey();
        }
        for (Column c : list) {
            if (c.valueReadable()) {
                return List.of(c.name());
            }
        }
        return List.of();
    }

    /** 検索の項目（BIZ-027。DSL の順）。 */
    public List<SearchField> searchFields() {
        List<SearchField> fields = new ArrayList<>();
        for (Column c : readable.values()) {
            SearchField f = searchField(c);
            if (f != null) {
                fields.add(f);
            }
        }
        return fields;
    }

    // ラベルは値のまま（画面は真偽値の書式で出す。UI-409）。元のアプリの応答に合わせる
    static final List<OptionItem> BOOLEAN_CHOICES = List.of(
            new OptionItem("true", new DslModel.Label("true", "true")),
            new OptionItem("false", new DslModel.Label("false", "false")));

    private static SearchField searchField(Column c) {
        var search = c.def().search();
        ValueType vt = c.type().valueType();
        if (search == null
                || !search.enabled()
                || search.operator() == null
                || c.password()
                || vt == ValueType.BINARY) {
            return null;
        }
        String op = switch (search.operator()) {
            case "EQUALS" -> "EQUALS";
            case "CONTAINS" -> "CONTAINS";
            case "RANGE" -> "RANGE";
            case "CHOICE", "IN" -> "CHOICE";
            default -> null;
        };
        if (op == null) {
            return null;
        }
        List<OptionItem> options = List.of();
        if ("CHOICE".equals(op)) {
            var o = c.def().options();
            if (o != null && "FIXED".equals(o.source())) {
                Map<String, OptionItem> unique = new LinkedHashMap<>();
                for (OptionItem item : o.items() == null ? List.<OptionItem>of() : o.items()) {
                    unique.putIfAbsent(item.value(), item);
                }
                options = List.copyOf(unique.values());
            } else if (o == null && vt == ValueType.BOOLEAN) {
                options = BOOLEAN_CHOICES;
            } else {
                op = "EQUALS";
            }
        }
        boolean usable = switch (op) {
            case "EQUALS", "CHOICE" -> c.type().equalityUsable();
            case "CONTAINS" -> vt == ValueType.STRING;
            case "RANGE" -> vt.numeric() || vt.temporal();
            default -> false;
        };
        return usable ? new SearchField(c, op, options) : null;
    }
}
