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

import cherry.mastersmith.business.TableContext.Column;
import cherry.mastersmith.dsl.model.DslModel.Label;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 定義の応答の形（BIZ-019〜021）。 */
public final class DefinitionViews {

    private DefinitionViews() {}

    public static Map<String, String> label(Label label) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("ja", label == null ? null : label.ja());
        map.put("en", label == null ? null : label.en());
        return map;
    }

    public static List<Map<String, Object>> options(List<OptionItem> items) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (OptionItem item : items) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("value", item.value());
            map.put("label", label(item.label()));
            list.add(map);
        }
        return list;
    }

    private static String decimal(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    /** カラムの項目（BIZ-020）。reference は参照の項目（無ければ null）。 */
    public static Map<String, Object> column(
            TableContext ctx, Column c, String purpose, Function<Column, Object> reference) {
        boolean onCreate = c.editableOnCreate();
        boolean onUpdate = ctx.editableOnUpdate(c);
        boolean writable = onCreate || onUpdate;
        ColumnRules r = c.rules();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("column", c.name());
        map.put("displayName", label(c.def().label()));
        map.put("valueType", c.type().valueType().name());
        map.put("listFormat", c.def().list() == null ? null : c.def().list().format());
        map.put("width", c.def().list() == null ? null : c.def().list().width());
        map.put("editableOnCreate", onCreate);
        map.put("editableOnUpdate", onUpdate);
        map.put("masked", c.password());
        map.put("formPart", formPart(c, purpose));
        map.put("required", writable && r.required());
        map.put("nullable", r.nullable());
        map.put("minLength", writable ? r.minLength() : null);
        map.put("maxLength", writable ? r.maxLength() : null);
        map.put("precision", writable ? r.precision() : null);
        map.put("scale", writable ? r.scale() : null);
        map.put("min", writable ? decimal(r.min()) : null);
        map.put("max", writable ? decimal(r.max()) : null);
        map.put("choices", writable && r.choices() != null ? options(r.choices()) : List.of());
        map.put("hasPattern", writable && r.pattern() != null);
        map.put("reference", reference == null ? null : reference.apply(c));
        return map;
    }

    /** フォーム部品の名前（lookup は text として返す。ただし作成・更新の LOOKUP の参照の項目はそのまま）。 */
    static String formPart(Column c, String purpose) {
        String formPart = c.def().formPart();
        if ("lookup".equals(formPart)) {
            boolean lookupReference = c.def().options() != null
                    && "LOOKUP".equals(c.def().options().source());
            if (!("CREATE".equals(purpose) || "UPDATE".equals(purpose)) || !lookupReference) {
                return "text";
            }
        }
        return formPart;
    }

    /** 検索の項目（BIZ-021）。 */
    public static Map<String, Object> searchField(TableContext.SearchField f) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("column", f.column().name());
        map.put("displayName", label(f.column().def().label()));
        map.put("operator", f.operator());
        map.put("valueType", f.column().type().valueType().name());
        map.put("defaultValue", f.column().def().search().defaultValue());
        map.put("collapsed", f.column().def().search().collapsed());
        map.put("options", options(f.options()));
        return map;
    }
}
