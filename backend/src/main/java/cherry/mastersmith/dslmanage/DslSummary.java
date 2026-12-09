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
import cherry.mastersmith.dsl.model.DslModel.MenuItem;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import cherry.mastersmith.dsl.model.DslModel.SchemaDef;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import cherry.mastersmith.dsl.model.DslModel.TableRef;
import java.util.ArrayList;
import java.util.List;

/** プレビューの要約（DSL-085）。 */
public record DslSummary(
        int schemaCount,
        int tableCount,
        int viewCount,
        int columnCount,
        List<MenuNode> menuTree,
        List<MissingDisplayName> missingDisplayNames,
        int missingDisplayNameTotal) {

    static final int MISSING_LIMIT = 100;

    /** メニューの木の節。 */
    public record MenuNode(Label label, TableRef table, List<MenuNode> children) {}

    /** 未設定の表示名。 */
    public record MissingDisplayName(String path, String language) {}

    public static DslSummary of(DslModel model) {
        int tables = 0;
        int views = 0;
        int columns = 0;
        List<MissingDisplayName> missing = new ArrayList<>();
        for (SchemaDef s : model.schemas().values()) {
            check(missing, "schemas." + s.name() + ".label", s.label());
        }
        menuMissing(model.menus(), "menus", missing);
        for (SchemaDef s : model.schemas().values()) {
            for (TableDef t : s.tables().values()) {
                if (t.view()) {
                    views++;
                } else {
                    tables++;
                }
                String tablePath = "schemas." + s.name() + ".tables." + t.name();
                check(missing, tablePath + ".label", t.label());
                for (ColumnDef c : t.columns().values()) {
                    columns++;
                    String columnPath = tablePath + ".columns." + c.name();
                    check(missing, columnPath + ".label", c.label());
                    if (c.options() != null && "FIXED".equals(c.options().source())) {
                        List<OptionItem> items = c.options().items();
                        for (int i = 0; i < items.size(); i++) {
                            check(
                                    missing,
                                    columnPath + ".options.items." + i + ".label",
                                    items.get(i).label());
                        }
                    }
                }
            }
        }
        return new DslSummary(
                model.schemas().size(),
                tables,
                views,
                columns,
                tree(model.menus()),
                List.copyOf(missing.subList(0, Math.min(MISSING_LIMIT, missing.size()))),
                missing.size());
    }

    private static void menuMissing(List<MenuItem> items, String path, List<MissingDisplayName> missing) {
        for (int i = 0; i < items.size(); i++) {
            String itemPath = path + "." + i;
            check(missing, itemPath + ".label", items.get(i).label());
            menuMissing(items.get(i).items(), itemPath + ".items", missing);
        }
    }

    private static void check(List<MissingDisplayName> missing, String path, Label label) {
        if (label == null) {
            return;
        }
        if (label.ja() == null || label.ja().isBlank()) {
            missing.add(new MissingDisplayName(path, "ja"));
        }
        if (label.en() == null || label.en().isBlank()) {
            missing.add(new MissingDisplayName(path, "en"));
        }
    }

    private static List<MenuNode> tree(List<MenuItem> items) {
        List<MenuNode> nodes = new ArrayList<>();
        for (MenuItem item : items) {
            nodes.add(new MenuNode(item.label(), item.table(), tree(item.items())));
        }
        return nodes;
    }
}
