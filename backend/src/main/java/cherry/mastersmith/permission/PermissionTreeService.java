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

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.SchemaDef;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import cherry.mastersmith.dslmanage.AppliedDsl;
import cherry.mastersmith.role.RoleRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

/** 権限の木（ROLE-041・ROLE-071）。 */
@Service
public class PermissionTreeService {

    /** 管理の木の節。 */
    public record PermissionNode(
            String schemaName,
            String tableName,
            String columnName,
            String displayName,
            Map<String, Object> explicit,
            Map<String, Object> effective,
            String inheritedFrom,
            boolean inMenu,
            boolean inCurrentDsl,
            boolean hasChildren) {}

    public record PermissionNodes(List<PermissionNode> items) {}

    /** 自分の権限の節。 */
    public record MyPermissionNode(
            String schemaName,
            String tableName,
            String columnName,
            String displayName,
            Map<String, Object> effective,
            boolean inMenu,
            boolean hasChildren) {}

    public record MyPermissionNodes(WorkRoleResolver.RoleRef workRole, List<MyPermissionNode> items) {}

    private record DslNode(Target target, String displayName, boolean hasChildren) {}

    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final AppliedDsl applied;
    private final UserPermissions userPermissions;

    public PermissionTreeService(
            RoleRepository roles,
            PermissionRepository permissions,
            AppliedDsl applied,
            UserPermissions userPermissions) {
        this.roles = roles;
        this.permissions = permissions;
        this.applied = applied;
        this.userPermissions = userPermissions;
    }

    /** DSL の節（DSL の順）。 */
    private static List<DslNode> dslNodes(DslModel model, String schema, String table, DisplayLanguage lang) {
        List<DslNode> nodes = new ArrayList<>();
        if (model == null) {
            return nodes;
        }
        if (schema == null) {
            for (SchemaDef s : model.schemas().values()) {
                nodes.add(new DslNode(
                        Target.schema(s.name()),
                        DisplayNames.pick(s.label(), lang, s.name()),
                        !s.tables().isEmpty()));
            }
            return nodes;
        }
        SchemaDef s = model.schemas().get(schema);
        if (s == null) {
            return nodes;
        }
        if (table == null) {
            for (TableDef t : s.tables().values()) {
                nodes.add(new DslNode(
                        Target.table(schema, t.name()),
                        DisplayNames.pick(t.label(), lang, t.name()),
                        !t.columns().isEmpty()));
            }
            return nodes;
        }
        TableDef t = s.tables().get(table);
        if (t == null) {
            return nodes;
        }
        for (ColumnDef c : t.columns().values()) {
            nodes.add(new DslNode(
                    Target.column(schema, table, c.name()), DisplayNames.pick(c.label(), lang, c.name()), false));
        }
        return nodes;
    }

    private static Map<String, Object> explicit(Setting s, boolean column) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("main", s.main());
        map.put("create", column ? null : s.create());
        map.put("delete", column ? null : s.delete());
        return map;
    }

    private static Map<String, Object> effective(Effective e) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("main", e.main());
        map.put("create", e.create());
        map.put("delete", e.delete());
        return map;
    }

    /** ロールの権限の木（管理）。 */
    public PermissionNodes adminTree(long roleId, String schema, String table, DisplayLanguage lang) {
        roles.findRole(roleId).orElseThrow(() -> new ApiException(ProblemCodes.ROLE_NOT_FOUND));
        DslModel model = applied.model().orElseThrow(() -> new ApiException(ProblemCodes.DSL_NOT_APPLIED));
        Map<Target, Setting> settings = permissions.settings(roleId);
        List<PermissionNode> items = new ArrayList<>();
        TreeSet<String> dslNames = new TreeSet<>();
        for (DslNode node : dslNodes(model, schema, table, lang)) {
            Target t = node.target();
            dslNames.add(nameAtLevel(t));
            Setting s = settings.getOrDefault(t, Setting.EMPTY);
            Effective e = Effective.of(settings, t);
            boolean hasChildren = node.hasChildren() || hasRowsBelow(settings, t);
            items.add(new PermissionNode(
                    t.schemaName(),
                    t.tableName(),
                    t.columnName(),
                    node.displayName(),
                    explicit(s, t.isColumn()),
                    effective(e),
                    e.mainFrom(),
                    !t.isSchema() && !t.isColumn() && e.visible(),
                    true,
                    !t.isColumn() && hasChildren));
        }
        TreeSet<String> leftovers = new TreeSet<>(PermissionTreeService::compareNames);
        for (Target t : settings.keySet()) {
            String name = leftoverName(t, schema, table);
            if (name != null && !dslNames.contains(name)) {
                leftovers.add(name);
            }
        }
        for (String name : leftovers) {
            Target t = schema == null
                    ? Target.schema(name)
                    : table == null ? Target.table(schema, name) : Target.column(schema, table, name);
            Setting s = settings.getOrDefault(t, Setting.EMPTY);
            items.add(new PermissionNode(
                    t.schemaName(),
                    t.tableName(),
                    t.columnName(),
                    name,
                    explicit(s, t.isColumn()),
                    effective(Effective.DENIED),
                    "DEFAULT",
                    false,
                    false,
                    !t.isColumn() && hasRowsBelow(settings, t)));
        }
        return new PermissionNodes(items);
    }

    private static int compareNames(String a, String b) {
        return Target.compare(Target.schema(a), Target.schema(b));
    }

    private static String nameAtLevel(Target t) {
        return t.isColumn() ? t.columnName() : t.isSchema() ? t.schemaName() : t.tableName();
    }

    /** その階層で、設定の行が残る名前（無ければ null）。 */
    private static String leftoverName(Target t, String schema, String table) {
        if (schema == null) {
            return t.schemaName();
        }
        if (!t.schemaName().equals(schema) || t.tableName() == null) {
            return null;
        }
        if (table == null) {
            return t.tableName();
        }
        return t.tableName().equals(table) && t.columnName() != null ? t.columnName() : null;
    }

    private static boolean hasRowsBelow(Map<Target, Setting> settings, Target t) {
        for (Target s : settings.keySet()) {
            if (t.isSchema() && s.schemaName().equals(t.schemaName()) && s.tableName() != null) {
                return true;
            }
            if (!t.isSchema()
                    && !t.isColumn()
                    && s.schemaName().equals(t.schemaName())
                    && t.tableName().equals(s.tableName())
                    && s.columnName() != null) {
                return true;
            }
        }
        return false;
    }

    /** 自分の権限の木。 */
    public MyPermissionNodes myTree(long userId, String schema, String table, DisplayLanguage lang) {
        UserPermissions.Snapshot snapshot = userPermissions.snapshot(userId);
        List<MyPermissionNode> items = new ArrayList<>();
        for (DslNode node : dslNodes(snapshot.model(), schema, table, lang)) {
            Target t = node.target();
            Effective e = snapshot.effective(t);
            items.add(new MyPermissionNode(
                    t.schemaName(),
                    t.tableName(),
                    t.columnName(),
                    node.displayName(),
                    effective(e),
                    !t.isSchema() && !t.isColumn() && e.visible(),
                    !t.isColumn() && node.hasChildren()));
        }
        return new MyPermissionNodes(snapshot.workRole(), items);
    }
}
