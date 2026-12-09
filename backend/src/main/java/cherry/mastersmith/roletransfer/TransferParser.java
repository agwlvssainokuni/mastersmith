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
package cherry.mastersmith.roletransfer;

import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.dsl.DslError;
import cherry.mastersmith.dsl.DslPointers;
import cherry.mastersmith.dsl.YamlDocument;
import cherry.mastersmith.dsl.YamlTreeReader;
import cherry.mastersmith.permission.Setting;
import cherry.mastersmith.permission.Target;
import cherry.mastersmith.role.NameRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/** 受け渡しの YAML の読み込みと中身の検証（ROLE-092・ROLE-094）。 */
public final class TransferParser {

    static final int MAX_ERRORS = 100;
    static final int MAX_DEPTH = 10;
    static final int MAX_EXPANDED_NODES = 500_000;
    static final int MAX_LINE = 65_536;
    private static final Set<String> MAINS = Set.of("NONE", "READ", "FULL");

    /** 読み込みの結果。 */
    public sealed interface Result permits Parsed, Invalid, TooLarge {}

    public record Parsed(TransferFile file) implements Result {}

    public record Invalid(List<TransferFile.Error> errors) implements Result {}

    /** 1行が長すぎた（413）。 */
    public record TooLarge() implements Result {}

    private static final class Stop extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Stop() {
            super(null, null, false, false);
        }
    }

    private final YamlDocument document;
    private final List<TransferFile.Error> errors = new ArrayList<>();

    private TransferParser(YamlDocument document) {
        this.document = document;
    }

    public static Result parse(byte[] bytes, int maxBytes) {
        YamlDocument document;
        try {
            document = YamlTreeReader.read(
                    bytes, new YamlTreeReader.Limits(maxBytes, MAX_LINE, MAX_DEPTH, 0, MAX_EXPANDED_NODES));
        } catch (YamlTreeReader.ReadFailure e) {
            DslError error = e.error();
            String reason = switch (error.kind()) {
                case SIZE_LIMIT -> null;
                case DEPTH_LIMIT -> "TOO_DEEP";
                case ALIAS_LIMIT -> "TOO_MANY_ALIASES";
                case FORBIDDEN_TAG -> "TAG_NOT_ALLOWED";
                case DUPLICATE_KEY -> "DUPLICATE_KEY";
                default -> "SYNTAX";
            };
            if (reason == null) {
                return new TooLarge();
            }
            return new Invalid(List.of(new TransferFile.Error(reason, error.line(), error.column(), error.path())));
        }
        TransferParser parser = new TransferParser(document);
        try {
            TransferFile file = parser.validate();
            return parser.errors.isEmpty() ? new Parsed(file) : new Invalid(parser.errors);
        } catch (Stop stop) {
            return new Invalid(parser.errors);
        }
    }

    private void error(String reason, String pointer) {
        int[] pos = document.position(pointer);
        errors.add(new TransferFile.Error(
                reason, pos == null ? null : pos[0], pos == null ? null : pos[1], DslPointers.toPath(pointer)));
        if (errors.size() >= MAX_ERRORS) {
            throw new Stop();
        }
    }

    /** 親の対応表の位置で、無い項目の場所を指す誤り。 */
    private void missing(String parentPointer, String key) {
        int[] pos = document.position(parentPointer);
        errors.add(new TransferFile.Error(
                "MISSING_KEY",
                pos == null ? null : pos[0],
                pos == null ? null : pos[1],
                DslPointers.toPath(DslPointers.child(parentPointer, key))));
        if (errors.size() >= MAX_ERRORS) {
            throw new Stop();
        }
    }

    private TransferFile validate() {
        JsonNode root = document.root();
        if (root == null || !root.isObject()) {
            error("INVALID_VALUE", null);
            return null;
        }
        JsonNode version = root.get("version");
        if (version != null && !(version.isIntegralNumber() && version.canConvertToInt() && version.asInt() == 1)) {
            errors.add(new TransferFile.Error(
                    "UNSUPPORTED_VERSION",
                    pos(DslPointers.child("", "version"), 0),
                    pos(DslPointers.child("", "version"), 1),
                    "version"));
            return null;
        }
        if (version == null) {
            missing("", "version");
        }
        for (Map.Entry<String, JsonNode> e : root.properties()) {
            if (!e.getKey().equals("version") && !e.getKey().equals("roles")) {
                error("UNKNOWN_KEY", DslPointers.child("", e.getKey()));
            }
        }
        JsonNode roles = root.get("roles");
        if (roles == null) {
            missing("", "roles");
            return null;
        }
        String rolesPointer = DslPointers.child("", "roles");
        if (!roles.isObject()) {
            error("INVALID_VALUE", rolesPointer);
            return null;
        }
        List<TransferFile.FileRole> fileRoles = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (Map.Entry<String, JsonNode> e : roles.properties()) {
            String pointer = DslPointers.child(rolesPointer, e.getKey());
            if (NameRules.violation(e.getKey()) != null) {
                error("INVALID_ROLE_NAME", pointer);
                continue;
            }
            String name = NameRules.normalize(e.getKey());
            String key = NameRules.key(name);
            if (!keys.add(key)) {
                error("DUPLICATE_ROLE", pointer);
                continue;
            }
            Map<Target, Setting> settings = role(e.getValue(), pointer);
            fileRoles.add(new TransferFile.FileRole(name, key, settings));
        }
        return new TransferFile(fileRoles);
    }

    private Integer pos(String pointer, int index) {
        int[] p = document.position(pointer);
        return p == null ? null : p[index];
    }

    private Map<Target, Setting> role(JsonNode node, String pointer) {
        Map<Target, Setting> settings = new LinkedHashMap<>();
        if (node == null || !node.isObject()) {
            error("INVALID_VALUE", pointer);
            return settings;
        }
        for (Map.Entry<String, JsonNode> e : node.properties()) {
            if (!e.getKey().equals("schemas")) {
                error("UNKNOWN_KEY", DslPointers.child(pointer, e.getKey()));
            }
        }
        JsonNode schemas = node.get("schemas");
        if (schemas == null) {
            return settings;
        }
        String schemasPointer = DslPointers.child(pointer, "schemas");
        if (!schemas.isObject()) {
            error("INVALID_VALUE", schemasPointer);
            return settings;
        }
        for (Map.Entry<String, JsonNode> s : schemas.properties()) {
            String schemaPointer = DslPointers.child(schemasPointer, s.getKey());
            if (NameRules.targetViolation(s.getKey(), FieldViolation.REQUIRED) != null) {
                error("INVALID_TARGET_NAME", schemaPointer);
                continue;
            }
            level(s.getValue(), schemaPointer, Target.schema(s.getKey()), "tables", settings);
        }
        return settings;
    }

    /** スキーマかテーブルの対応表。 */
    private void level(JsonNode node, String pointer, Target target, String childKey, Map<Target, Setting> settings) {
        if (node == null || !node.isObject()) {
            error("INVALID_VALUE", pointer);
            return;
        }
        for (Map.Entry<String, JsonNode> e : node.properties()) {
            String k = e.getKey();
            if (!k.equals("main") && !k.equals("create") && !k.equals("delete") && !k.equals(childKey)) {
                error("UNKNOWN_KEY", DslPointers.child(pointer, k));
            }
        }
        String main = main(node.get("main"), DslPointers.child(pointer, "main"));
        Boolean create = bool(node.get("create"), DslPointers.child(pointer, "create"));
        Boolean delete = bool(node.get("delete"), DslPointers.child(pointer, "delete"));
        Setting setting = new Setting(main, create, delete);
        if (!setting.isEmpty()) {
            settings.put(target, setting);
        }
        JsonNode children = node.get(childKey);
        if (children == null) {
            return;
        }
        String childrenPointer = DslPointers.child(pointer, childKey);
        if (!children.isObject()) {
            error("INVALID_VALUE", childrenPointer);
            return;
        }
        for (Map.Entry<String, JsonNode> c : children.properties()) {
            String childPointer = DslPointers.child(childrenPointer, c.getKey());
            if (NameRules.targetViolation(c.getKey(), FieldViolation.REQUIRED) != null) {
                error("INVALID_TARGET_NAME", childPointer);
                continue;
            }
            if (childKey.equals("tables")) {
                level(c.getValue(), childPointer, Target.table(target.schemaName(), c.getKey()), "columns", settings);
            } else {
                column(
                        c.getValue(),
                        childPointer,
                        Target.column(target.schemaName(), target.tableName(), c.getKey()),
                        settings);
            }
        }
    }

    private void column(JsonNode node, String pointer, Target target, Map<Target, Setting> settings) {
        String main;
        if (node != null && node.isObject()) {
            if (node.has("create") || node.has("delete")) {
                error("COLUMN_AUX_NOT_ALLOWED", pointer);
                return;
            }
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                if (!e.getKey().equals("main")) {
                    error("UNKNOWN_KEY", DslPointers.child(pointer, e.getKey()));
                }
            }
            main = main(node.get("main"), DslPointers.child(pointer, "main"));
        } else {
            // 値の無いカラム（null）は誤り1件にする
            if (node == null || node.isNull()) {
                error("INVALID_VALUE", pointer);
                return;
            }
            main = main(node, pointer);
        }
        if (main != null) {
            settings.put(target, new Setting(main, null, null));
        }
    }

    private String main(JsonNode node, String pointer) {
        if (node == null) {
            return null;
        }
        if (!node.isString() || !MAINS.contains(node.asString())) {
            error("INVALID_VALUE", pointer);
            return null;
        }
        return node.asString();
    }

    private Boolean bool(JsonNode node, String pointer) {
        if (node == null) {
            return null;
        }
        if (!node.isBoolean()) {
            error("INVALID_VALUE", pointer);
            return null;
        }
        return node.asBoolean();
    }
}
