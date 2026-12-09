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

import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.Label;
import cherry.mastersmith.dsl.model.DslModel.SchemaDef;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;

/** プレビューと適用中の差の表（DSL-086）。 */
public record DslDiff(boolean appliedExists, List<SchemaDiff> schemas) {

    /** 区分。 */
    public enum Change {
        ADDED,
        REMOVED,
        CHANGED,
        UNCHANGED
    }

    public record SchemaDiff(String name, Label label, Change change, List<TableDiff> tables) {}

    public record TableDiff(String name, Change change, List<ColumnDiff> columns) {}

    public record ColumnDiff(String name, Change change, List<String> changedItems) {}

    private record Item(String name, Function<ColumnDef, Object> getter) {}

    private static final List<Item> ITEMS = List.of(
            new Item("label.ja", c -> c.label().ja()),
            new Item("label.en", c -> c.label().en()),
            new Item("dbType.name", c -> c.dbType().name()),
            new Item("dbType.length", c -> c.dbType().length()),
            new Item("dbType.precision", c -> c.dbType().precision()),
            new Item("dbType.scale", c -> c.dbType().scale()),
            new Item("dbType.nullable", c -> c.dbType().nullable()),
            new Item("formPart", ColumnDef::formPart),
            new Item("search.enabled", c -> c.search().enabled()),
            new Item("search.operator", c -> c.search().operator()),
            new Item("search.default", c -> c.search().defaultValue()),
            new Item("search.collapsed", c -> c.search().collapsed()),
            new Item("list.visible", c -> c.list().visible()),
            new Item("list.order", c -> c.list().order()),
            new Item("list.width", c -> c.list().width()),
            new Item("list.sortable", c -> c.list().sortable()),
            new Item("list.defaultSort", c -> c.list().defaultSort()),
            new Item("list.format", c -> c.list().format()),
            new Item("detail.visible", ColumnDef::detailVisible),
            new Item("validations", c -> normalize(c.rawValidations())),
            new Item("options", c -> normalize(c.rawOptions())));

    /** 書かなかった項目と null を同じに見るため、null の値の項目を除いた形にする。 */
    private static Object normalize(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                Object v = normalize(e.getValue());
                if (v != null) {
                    map.put(e.getKey(), v);
                }
            }
            return map;
        }
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonNode child : node) {
                list.add(normalize(child));
            }
            return list;
        }
        return node;
    }

    public static DslDiff of(DslModel preview, DslModel applied) {
        List<SchemaDiff> schemas = new ArrayList<>();
        Map<String, SchemaDef> before = applied == null ? Map.of() : applied.schemas();
        for (SchemaDef s : preview.schemas().values()) {
            SchemaDef old = before.get(s.name());
            if (old == null) {
                schemas.add(whole(s, Change.ADDED));
                continue;
            }
            List<TableDiff> tables = new ArrayList<>();
            for (TableDef t : s.tables().values()) {
                TableDef oldTable = old.tables().get(t.name());
                tables.add(oldTable == null ? whole(t, Change.ADDED) : compare(t, oldTable));
            }
            for (TableDef t : old.tables().values()) {
                if (!s.tables().containsKey(t.name())) {
                    tables.add(whole(t, Change.REMOVED));
                }
            }
            Change change = Objects.equals(s.label(), old.label()) ? Change.UNCHANGED : Change.CHANGED;
            schemas.add(new SchemaDiff(s.name(), s.label(), change, tables));
        }
        for (SchemaDef s : before.values()) {
            if (!preview.schemas().containsKey(s.name())) {
                schemas.add(whole(s, Change.REMOVED));
            }
        }
        return new DslDiff(applied != null, schemas);
    }

    private static SchemaDiff whole(SchemaDef s, Change change) {
        List<TableDiff> tables = new ArrayList<>();
        for (TableDef t : s.tables().values()) {
            tables.add(whole(t, change));
        }
        return new SchemaDiff(s.name(), s.label(), change, tables);
    }

    private static TableDiff whole(TableDef t, Change change) {
        List<ColumnDiff> columns = new ArrayList<>();
        for (String name : t.columns().keySet()) {
            columns.add(new ColumnDiff(name, change, List.of()));
        }
        return new TableDiff(t.name(), change, columns);
    }

    private static TableDiff compare(TableDef now, TableDef old) {
        List<ColumnDiff> columns = new ArrayList<>();
        for (ColumnDef c : now.columns().values()) {
            ColumnDef before = old.columns().get(c.name());
            if (before == null) {
                columns.add(new ColumnDiff(c.name(), Change.ADDED, List.of()));
                continue;
            }
            List<String> changed = new ArrayList<>();
            for (Item item : ITEMS) {
                if (!Objects.equals(item.getter().apply(c), item.getter().apply(before))) {
                    changed.add(item.name());
                }
            }
            if (!changed.isEmpty()) {
                columns.add(new ColumnDiff(c.name(), Change.CHANGED, changed));
            }
        }
        for (String name : old.columns().keySet()) {
            if (!now.columns().containsKey(name)) {
                columns.add(new ColumnDiff(name, Change.REMOVED, List.of()));
            }
        }
        boolean changed = !columns.isEmpty()
                || !Objects.equals(now.label(), old.label())
                || now.view() != old.view()
                || !now.primaryKey().equals(old.primaryKey())
                || !now.foreignKeys().equals(old.foreignKeys());
        return new TableDiff(now.name(), changed ? Change.CHANGED : Change.UNCHANGED, columns);
    }
}
