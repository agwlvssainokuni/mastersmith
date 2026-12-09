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

import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.DbType;
import cherry.mastersmith.dsl.model.DslModel.ForeignKey;
import cherry.mastersmith.dsl.model.DslModel.Label;
import cherry.mastersmith.dsl.model.DslModel.ListSetting;
import cherry.mastersmith.dsl.model.DslModel.LookupList;
import cherry.mastersmith.dsl.model.DslModel.LookupSearch;
import cherry.mastersmith.dsl.model.DslModel.MenuItem;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import cherry.mastersmith.dsl.model.DslModel.Options;
import cherry.mastersmith.dsl.model.DslModel.SchemaDef;
import cherry.mastersmith.dsl.model.DslModel.Search;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import cherry.mastersmith.dsl.model.DslModel.TableRef;
import cherry.mastersmith.dsl.model.DslModel.Validation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.NullNode;

/** 構文の検証を通った JSON の木からモデルを作る。 */
public final class DslModelBuilder {

    private DslModelBuilder() {}

    public static DslModel build(JsonNode root) {
        List<MenuItem> menus = menus(root.get("menus"));
        Map<String, SchemaDef> schemas = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> s : root.get("schemas").properties()) {
            Map<String, TableDef> tables = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> t : s.getValue().get("tables").properties()) {
                tables.put(t.getKey(), table(t.getKey(), t.getValue()));
            }
            schemas.put(s.getKey(), new SchemaDef(s.getKey(), label(s.getValue().get("label")), tables));
        }
        return new DslModel(root.get("version").asInt(), menus, schemas);
    }

    static Label label(JsonNode node) {
        return node == null || node.isNull()
                ? null
                : new Label(node.get("ja").asString(), node.get("en").asString());
    }

    private static List<MenuItem> menus(JsonNode node) {
        List<MenuItem> items = new ArrayList<>();
        if (node == null || node.isNull()) {
            return items;
        }
        for (JsonNode item : node) {
            JsonNode table = item.get("table");
            items.add(new MenuItem(
                    label(item.get("label")),
                    text(item.get("icon")),
                    table == null || table.isNull()
                            ? null
                            : new TableRef(
                                    table.get("schema").asString(),
                                    table.get("name").asString()),
                    menus(item.get("items"))));
        }
        return items;
    }

    private static TableDef table(String name, JsonNode node) {
        List<String> pk = strings(node.get("primaryKey"));
        List<ForeignKey> fks = new ArrayList<>();
        for (JsonNode fk : node.get("foreignKeys")) {
            fks.add(new ForeignKey(
                    strings(fk.get("columns")),
                    fk.get("referencedTable").asString(),
                    strings(fk.get("referencedColumns"))));
        }
        Map<String, ColumnDef> columns = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> c : node.get("columns").properties()) {
            columns.put(c.getKey(), column(c.getKey(), c.getValue()));
        }
        return new TableDef(name, label(node.get("label")), node.get("view").asBoolean(), pk, fks, columns);
    }

    private static ColumnDef column(String name, JsonNode node) {
        JsonNode dbType = node.get("dbType");
        JsonNode search = node.get("search");
        JsonNode list = node.get("list");
        List<Validation> validations = new ArrayList<>();
        for (JsonNode v : node.get("validations")) {
            JsonNode value = v.get("value");
            validations.add(new Validation(
                    v.get("type").asString(),
                    value == null || value.isNull() ? null : value,
                    v.get("origin").asString(),
                    label(v.get("message"))));
        }
        JsonNode options = node.get("options");
        return new ColumnDef(
                name,
                label(node.get("label")),
                new DbType(
                        dbType.get("name").asString(),
                        longOrNull(dbType.get("length")),
                        longOrNull(dbType.get("precision")),
                        longOrNull(dbType.get("scale")),
                        dbType.get("nullable").asBoolean()),
                node.get("formPart").asString(),
                new Search(
                        search.get("enabled").asBoolean(),
                        text(search.get("operator")),
                        text(search.get("default")),
                        search.get("collapsed").asBoolean()),
                new ListSetting(
                        list.get("visible").asBoolean(),
                        longOrNull(list.get("order")),
                        longOrNull(list.get("width")),
                        list.get("sortable").asBoolean(),
                        text(list.get("defaultSort")),
                        text(list.get("format"))),
                node.get("detail").get("visible").asBoolean(),
                validations,
                options(options),
                node.get("validations"),
                options == null ? NullNode.getInstance() : options);
    }

    private static Options options(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        List<OptionItem> items = new ArrayList<>();
        if (node.get("items") != null && node.get("items").isArray()) {
            for (JsonNode i : node.get("items")) {
                items.add(new OptionItem(i.get("value").asString(), label(i.get("label"))));
            }
        }
        List<LookupSearch> search = new ArrayList<>();
        if (node.get("lookupSearch") != null && node.get("lookupSearch").isArray()) {
            for (JsonNode i : node.get("lookupSearch")) {
                search.add(new LookupSearch(
                        i.get("column").asString(), i.get("operator").asString()));
            }
        }
        List<LookupList> listColumns = new ArrayList<>();
        if (node.get("lookupList") != null && node.get("lookupList").isArray()) {
            for (JsonNode i : node.get("lookupList")) {
                listColumns.add(new LookupList(
                        i.get("column").asString(), i.get("order").asLong()));
            }
        }
        return new Options(
                node.get("source").asString(),
                items,
                text(node.get("table")),
                text(node.get("valueColumn")),
                text(node.get("labelColumn")),
                search,
                listColumns);
    }

    private static List<String> strings(JsonNode node) {
        List<String> list = new ArrayList<>();
        for (JsonNode n : node) {
            list.add(n.asString());
        }
        return list;
    }

    private static String text(JsonNode node) {
        return node == null || node.isNull() ? null : node.asString();
    }

    private static Long longOrNull(JsonNode node) {
        return node == null || node.isNull() ? null : node.asLong();
    }
}
