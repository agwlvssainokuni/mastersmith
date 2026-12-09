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
package cherry.mastersmith.permission;

import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.MenuItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 業務のメニュー（ROLE-080〜083）。要求ごとに作り直す。 */
@Service
public class NavigationService {

    public record TableKey(String schemaName, String tableName) {}

    public record NavNode(
            String id,
            Map<String, String> label,
            String icon,
            TableKey table,
            String tableKind,
            boolean navigable,
            List<NavNode> items) {}

    public record Navigation(List<NavNode> items, String emptyReason) {}

    private final UserPermissions userPermissions;
    private final AllowedIcons icons;

    public NavigationService(UserPermissions userPermissions, AllowedIcons icons) {
        this.userPermissions = userPermissions;
        this.icons = icons;
    }

    public Navigation navigation(long userId) {
        UserPermissions.Snapshot snapshot = userPermissions.snapshot(userId);
        DslModel model = snapshot.model();
        if (model == null || model.menus().isEmpty()) {
            return new Navigation(List.of(), "NOT_CONFIGURED");
        }
        List<NavNode> items = build(model.menus(), "", snapshot, model);
        return new Navigation(items, items.isEmpty() ? "NOTHING_VISIBLE" : null);
    }

    private List<NavNode> build(
            List<MenuItem> menus, String prefix, UserPermissions.Snapshot snapshot, DslModel model) {
        List<NavNode> nodes = new ArrayList<>();
        for (int i = 0; i < menus.size(); i++) {
            MenuItem item = menus.get(i);
            String id = prefix.isEmpty() ? Integer.toString(i) : prefix + "." + i;
            List<NavNode> children = build(item.items(), id, snapshot, model);
            boolean visible = false;
            String kind = null;
            if (item.table() != null) {
                Target target = Target.table(item.table().schema(), item.table().name());
                visible = snapshot.effective(target).visible();
                var table = model.table(item.table().schema(), item.table().name());
                kind = table.map(t -> t.view() ? "VIEW" : "TABLE").orElse(null);
            }
            Map<String, String> label = new java.util.LinkedHashMap<>();
            label.put("ja", item.label().ja());
            label.put("en", item.label().en());
            String icon = icons.resolve(item.icon());
            if (visible) {
                nodes.add(new NavNode(
                        id,
                        label,
                        icon,
                        new TableKey(item.table().schema(), item.table().name()),
                        kind,
                        true,
                        children));
            } else if (!children.isEmpty()) {
                nodes.add(new NavNode(id, label, icon, null, null, false, children));
            }
        }
        return nodes;
    }
}
