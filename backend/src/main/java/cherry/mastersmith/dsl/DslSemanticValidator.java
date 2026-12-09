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
package cherry.mastersmith.dsl;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/** 意味の検証（DSL-039〜052）。構文の検証を通った木だけを確かめる。 */
public final class DslSemanticValidator {

    private DslSemanticValidator() {}

    /** 誤りを見つかった順にすべて返す。{@code checkMenuDepth} が偽ならメニューの深さを確かめない（起動時）。 */
    public static List<DslError> validate(JsonNode root, boolean checkMenuDepth) {
        List<DslError> errors = new ArrayList<>();
        JsonNode schemas = root.get("schemas");
        if (schemas.size() != 1) {
            errors.add(error("/schemas", "dsl.semantic.schema.count", Integer.toString(schemas.size())));
        }
        menus(root.get("menus"), "/menus", schemas, errors);
        if (checkMenuDepth) {
            menuDepth(root.get("menus"), "/menus", 1, errors);
        }
        for (Map.Entry<String, JsonNode> s : schemas.properties()) {
            String schemaPointer = DslPointers.child("/schemas", s.getKey());
            JsonNode tables = s.getValue().get("tables");
            for (Map.Entry<String, JsonNode> t : tables.properties()) {
                table(
                        t.getKey(),
                        t.getValue(),
                        DslPointers.child(DslPointers.child(schemaPointer, "tables"), t.getKey()),
                        tables,
                        errors);
            }
        }
        return errors;
    }

    private static DslError error(String pointer, String key, String... args) {
        return new DslError(DslErrorKind.SEMANTIC, null, null, pointer, key, List.of(args));
    }

    private static boolean present(JsonNode node) {
        return node != null && !node.isNull();
    }

    private static void menus(JsonNode items, String pointer, JsonNode schemas, List<DslError> errors) {
        if (!present(items)) {
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            String itemPointer = DslPointers.child(pointer, i);
            JsonNode table = item.get("table");
            if (present(table) && table.isObject()) {
                String schema = table.get("schema").asString();
                String name = table.get("name").asString();
                JsonNode s = schemas.get(schema);
                if (s == null || s.get("tables").get(name) == null) {
                    errors.add(error(
                            DslPointers.child(itemPointer, "table"),
                            "dsl.semantic.menu.unknownTable",
                            DslLimits.arg(schema + "." + name)));
                }
            }
            JsonNode children = item.get("items");
            boolean hasChildren = present(children) && children.size() > 0;
            if (!(present(table) && table.isObject()) && !hasChildren) {
                errors.add(error(itemPointer, "dsl.semantic.menu.empty"));
            }
            menus(children, DslPointers.child(itemPointer, "items"), schemas, errors);
        }
    }

    private static void menuDepth(JsonNode items, String pointer, int depth, List<DslError> errors) {
        if (!present(items)) {
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            String itemPointer = DslPointers.child(pointer, i);
            if (depth > DslLimits.MAX_MENU_DEPTH) {
                errors.add(error(itemPointer, "dsl.semantic.menu.depth", Integer.toString(DslLimits.MAX_MENU_DEPTH)));
                continue;
            }
            menuDepth(items.get(i).get("items"), DslPointers.child(itemPointer, "items"), depth + 1, errors);
        }
    }

    private static void table(String name, JsonNode table, String pointer, JsonNode tables, List<DslError> errors) {
        JsonNode columns = table.get("columns");
        JsonNode pk = table.get("primaryKey");
        for (int i = 0; i < pk.size(); i++) {
            column(name, columns, pk.get(i), DslPointers.child(DslPointers.child(pointer, "primaryKey"), i), errors);
        }
        JsonNode fks = table.get("foreignKeys");
        for (int i = 0; i < fks.size(); i++) {
            JsonNode fk = fks.get(i);
            String fkPointer = DslPointers.child(DslPointers.child(pointer, "foreignKeys"), i);
            JsonNode cols = fk.get("columns");
            for (int j = 0; j < cols.size(); j++) {
                column(
                        name,
                        columns,
                        cols.get(j),
                        DslPointers.child(DslPointers.child(fkPointer, "columns"), j),
                        errors);
            }
            String referenced = fk.get("referencedTable").asString();
            JsonNode referencedTable = tables.get(referenced);
            if (referencedTable == null) {
                errors.add(error(
                        DslPointers.child(fkPointer, "referencedTable"),
                        "dsl.semantic.reference.unknownTable",
                        DslLimits.arg(referenced)));
            } else {
                JsonNode refCols = fk.get("referencedColumns");
                for (int j = 0; j < refCols.size(); j++) {
                    column(
                            referenced,
                            referencedTable.get("columns"),
                            refCols.get(j),
                            DslPointers.child(DslPointers.child(fkPointer, "referencedColumns"), j),
                            errors);
                }
            }
        }
        Set<Long> orders = new HashSet<>();
        for (Map.Entry<String, JsonNode> c : columns.properties()) {
            String columnPointer = DslPointers.child(DslPointers.child(pointer, "columns"), c.getKey());
            JsonNode col = c.getValue();
            JsonNode order = col.get("list").get("order");
            if (present(order) && order.isIntegralNumber() && !orders.add(order.asLong())) {
                errors.add(error(
                        DslPointers.child(DslPointers.child(columnPointer, "list"), "order"),
                        "dsl.semantic.list.duplicateOrder",
                        Long.toString(order.asLong())));
            }
            options(col, columnPointer, tables, errors);
            validations(col.get("validations"), DslPointers.child(columnPointer, "validations"), errors);
        }
    }

    private static void column(String table, JsonNode columns, JsonNode name, String pointer, List<DslError> errors) {
        if (!name.isString()) {
            return;
        }
        if (columns == null || columns.get(name.asString()) == null) {
            errors.add(error(
                    pointer,
                    "dsl.semantic.reference.unknownColumn",
                    DslLimits.arg(table),
                    DslLimits.arg(name.asString())));
        }
    }

    private static void options(JsonNode col, String columnPointer, JsonNode tables, List<DslError> errors) {
        String formPart = col.get("formPart").asString();
        JsonNode options = col.get("options");
        String source = present(options) ? options.get("source").asString() : null;
        boolean ok = switch (formPart) {
            case "select", "radio" -> "FIXED".equals(source) || "REFERENCE".equals(source);
            case "lookup" -> "LOOKUP".equals(source);
            default -> source == null;
        };
        String optionsPointer = DslPointers.child(columnPointer, "options");
        if (!ok) {
            errors.add(error(
                    present(options) ? optionsPointer : DslPointers.child(columnPointer, "formPart"),
                    "dsl.semantic.options.mismatch",
                    formPart,
                    source == null ? "none" : source));
        }
        if (source == null) {
            return;
        }
        if ("FIXED".equals(source)) {
            JsonNode items = options.get("items");
            Set<String> values = new HashSet<>();
            for (int i = 0; present(items) && i < items.size(); i++) {
                String value = items.get(i).get("value").asString();
                if (!values.add(value)) {
                    errors.add(error(
                            DslPointers.child(
                                    DslPointers.child(DslPointers.child(optionsPointer, "items"), i), "value"),
                            "dsl.semantic.options.duplicateValue",
                            DslLimits.arg(value)));
                }
            }
            return;
        }
        String table = options.get("table").asString();
        JsonNode target = tables.get(table);
        if (target == null) {
            errors.add(error(
                    DslPointers.child(optionsPointer, "table"),
                    "dsl.semantic.reference.unknownTable",
                    DslLimits.arg(table)));
            return;
        }
        JsonNode targetColumns = target.get("columns");
        column(
                table,
                targetColumns,
                options.get("valueColumn"),
                DslPointers.child(optionsPointer, "valueColumn"),
                errors);
        if (present(options.get("labelColumn"))) {
            column(
                    table,
                    targetColumns,
                    options.get("labelColumn"),
                    DslPointers.child(optionsPointer, "labelColumn"),
                    errors);
        }
        if ("LOOKUP".equals(source)) {
            JsonNode search = options.get("lookupSearch");
            for (int i = 0; i < search.size(); i++) {
                column(
                        table,
                        targetColumns,
                        search.get(i).get("column"),
                        DslPointers.child(
                                DslPointers.child(DslPointers.child(optionsPointer, "lookupSearch"), i), "column"),
                        errors);
            }
            JsonNode list = options.get("lookupList");
            for (int i = 0; i < list.size(); i++) {
                column(
                        table,
                        targetColumns,
                        list.get(i).get("column"),
                        DslPointers.child(
                                DslPointers.child(DslPointers.child(optionsPointer, "lookupList"), i), "column"),
                        errors);
            }
        }
    }

    private static void validations(JsonNode validations, String pointer, List<DslError> errors) {
        Integer minIndex = null;
        Integer maxIndex = null;
        Integer minLengthIndex = null;
        Integer maxLengthIndex = null;
        for (int i = 0; i < validations.size(); i++) {
            JsonNode v = validations.get(i);
            String type = v.get("type").asString();
            switch (type) {
                case "min" -> minIndex = minIndex == null ? i : minIndex;
                case "max" -> maxIndex = maxIndex == null ? i : maxIndex;
                case "minLength" -> minLengthIndex = minLengthIndex == null ? i : minLengthIndex;
                case "maxLength" -> maxLengthIndex = maxLengthIndex == null ? i : maxLengthIndex;
                case "pattern" -> {
                    String pattern = v.get("value").asString();
                    String valuePointer = DslPointers.child(DslPointers.child(pointer, i), "value");
                    if (pattern.codePointCount(0, pattern.length()) > DslLimits.MAX_PATTERN_CODE_POINTS) {
                        errors.add(error(
                                valuePointer,
                                "dsl.semantic.validation.patternTooLong",
                                Integer.toString(DslLimits.MAX_PATTERN_CODE_POINTS)));
                    } else if (!PatternChecker.compiles(pattern)) {
                        errors.add(error(valuePointer, "dsl.semantic.validation.invalidPattern"));
                    }
                }
                default -> {
                    // 比べない種類
                }
            }
        }
        compare(validations, pointer, minIndex, maxIndex, "dsl.semantic.validation.minGreaterThanMax", errors);
        compare(
                validations,
                pointer,
                minLengthIndex,
                maxLengthIndex,
                "dsl.semantic.validation.minLengthGreaterThanMaxLength",
                errors);
    }

    private static void compare(
            JsonNode validations,
            String pointer,
            Integer lowIndex,
            Integer highIndex,
            String key,
            List<DslError> errors) {
        if (lowIndex == null || highIndex == null) {
            return;
        }
        BigDecimal low = validations.get(lowIndex).get("value").decimalValue();
        BigDecimal high = validations.get(highIndex).get("value").decimalValue();
        if (low.compareTo(high) > 0) {
            errors.add(error(
                    DslPointers.child(pointer, Math.max(lowIndex, highIndex)),
                    key,
                    low.toPlainString(),
                    high.toPlainString()));
        }
    }
}
