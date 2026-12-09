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

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * DSL の構文の検証（DSL-031）。同梱の JSON Schema（draft 2020-12）を、DSL の JSON Schema が使うキーワードの範囲で解く。
 *
 * <p>局所の {@code $ref}（{@code #/$defs/...}）だけを解き、外部を指す {@code $ref} は組み立てで失敗させる（取りに行かない）。
 */
public final class DslSchemaValidator {

    static final String SCHEMA_LOCATION = "dsl/dsl-schema-v2.json";

    private static final Set<String> SUPPORTED = Set.of(
            "$schema",
            "$id",
            "$defs",
            "$ref",
            "$comment",
            "title",
            "description",
            "examples",
            "default",
            "type",
            "required",
            "additionalProperties",
            "properties",
            "propertyNames",
            "items",
            "enum",
            "const",
            "minimum",
            "maximum",
            "minLength",
            "minItems",
            "minProperties",
            "allOf",
            "if",
            "then",
            "not");

    private final JsonNode schema;

    public DslSchemaValidator(JsonNode schema) {
        this.schema = schema;
        checkSchema(schema);
    }

    /** 同梱の JSON Schema を読む。 */
    public static DslSchemaValidator bundled() {
        try (InputStream in = new ClassPathResource(SCHEMA_LOCATION).getInputStream()) {
            return new DslSchemaValidator(JsonMapper.builder().build().readTree(in));
        } catch (IOException e) {
            throw new IllegalStateException("failed to load the DSL JSON Schema");
        }
    }

    private static void checkSchema(JsonNode node) {
        if (node.isObject()) {
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                String key = e.getKey();
                if ("$ref".equals(key)) {
                    String ref = e.getValue().asString();
                    if (!ref.startsWith("#/$defs/")) {
                        throw new IllegalStateException("the DSL JSON Schema must not refer to external schemas");
                    }
                }
                if (!SUPPORTED.contains(key)) {
                    throw new IllegalStateException("unsupported JSON Schema keyword: " + key);
                }
                if ("properties".equals(key) || "$defs".equals(key)) {
                    for (Map.Entry<String, JsonNode> p : e.getValue().properties()) {
                        checkSchema(p.getValue());
                    }
                } else if (!"enum".equals(key)
                        && !"const".equals(key)
                        && !"examples".equals(key)
                        && !"default".equals(key)) {
                    checkSchema(e.getValue());
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                checkSchema(child);
            }
        }
    }

    /** 検証して、見つかった誤りをすべて返す（同じ誤りは1件にまとめる）。位置は呼び出し側で付ける。 */
    public List<DslError> validate(JsonNode instance) {
        Set<DslError> errors = new LinkedHashSet<>();
        evaluate(schema, instance, "", errors);
        return new ArrayList<>(errors);
    }

    private JsonNode resolve(JsonNode s) {
        JsonNode ref = s.get("$ref");
        if (ref == null) {
            return s;
        }
        String name = ref.asString().substring("#/$defs/".length());
        JsonNode target = schema.get("$defs").get(name);
        if (target == null) {
            throw new IllegalStateException("unknown $ref");
        }
        return target;
    }

    private static DslError error(String pointer, String key, String... args) {
        return new DslError(DslErrorKind.SYNTAX, null, null, pointer.isEmpty() ? null : pointer, key, List.of(args));
    }

    /** 誤りが無ければ true（if の判定に使う）。 */
    private boolean valid(JsonNode s, JsonNode instance, String pointer) {
        Set<DslError> errors = new LinkedHashSet<>();
        evaluate(s, instance, pointer, errors);
        return errors.isEmpty();
    }

    private void evaluate(JsonNode rawSchema, JsonNode instance, String pointer, Set<DslError> errors) {
        JsonNode s = resolve(rawSchema);
        if (s != rawSchema) {
            evaluate(s, instance, pointer, errors);
            return;
        }
        JsonNode type = s.get("type");
        if (type != null && !matchesType(type, instance)) {
            errors.add(error(pointer, "dsl.syntax.type", typeList(type), written(instance)));
            return;
        }
        JsonNode constant = s.get("const");
        if (constant != null && !sameValue(constant, instance)) {
            errors.add(error(pointer, "dsl.syntax.enum", written(instance), written(constant)));
        }
        JsonNode enumeration = s.get("enum");
        if (enumeration != null) {
            boolean found = false;
            StringJoiner allowed = new StringJoiner(",");
            for (JsonNode candidate : enumeration) {
                allowed.add(written(candidate));
                found |= sameValue(candidate, instance);
            }
            if (!found) {
                errors.add(error(pointer, "dsl.syntax.enum", DslLimits.arg(written(instance)), allowed.toString()));
            }
        }
        if (instance.isNumber()) {
            JsonNode minimum = s.get("minimum");
            if (minimum != null && instance.decimalValue().compareTo(minimum.decimalValue()) < 0) {
                errors.add(error(pointer, "dsl.syntax.minimum", written(minimum), written(instance)));
            }
            JsonNode maximum = s.get("maximum");
            if (maximum != null && instance.decimalValue().compareTo(maximum.decimalValue()) > 0) {
                errors.add(error(pointer, "dsl.syntax.maximum", written(maximum), written(instance)));
            }
        }
        if (instance.isString()) {
            JsonNode minLength = s.get("minLength");
            String text = instance.asString();
            if (minLength != null && text.codePointCount(0, text.length()) < minLength.asInt()) {
                errors.add(error(pointer, "dsl.syntax.minLength", written(minLength)));
            }
        }
        if (instance.isArray()) {
            JsonNode minItems = s.get("minItems");
            if (minItems != null && instance.size() < minItems.asInt()) {
                errors.add(error(pointer, "dsl.syntax.minItems", written(minItems)));
            }
            JsonNode items = s.get("items");
            if (items != null) {
                for (int i = 0; i < instance.size(); i++) {
                    evaluate(items, instance.get(i), DslPointers.child(pointer, i), errors);
                }
            }
        }
        if (instance.isObject()) {
            evaluateObject(s, instance, pointer, errors);
        }
        JsonNode allOf = s.get("allOf");
        if (allOf != null) {
            for (JsonNode sub : allOf) {
                evaluate(sub, instance, pointer, errors);
            }
        }
        JsonNode ifSchema = s.get("if");
        if (ifSchema != null && s.get("then") != null && valid(ifSchema, instance, pointer)) {
            evaluate(s.get("then"), instance, pointer, errors);
        }
        JsonNode not = s.get("not");
        if (not != null && valid(not, instance, pointer)) {
            errors.add(error(pointer, "dsl.syntax.invalid", "not"));
        }
    }

    private void evaluateObject(JsonNode s, JsonNode instance, String pointer, Set<DslError> errors) {
        JsonNode required = s.get("required");
        if (required != null) {
            for (JsonNode name : required) {
                if (!instance.has(name.asString())) {
                    errors.add(error(pointer, "dsl.syntax.required", DslLimits.arg(name.asString())));
                }
            }
        }
        JsonNode minProperties = s.get("minProperties");
        if (minProperties != null && instance.size() < minProperties.asInt()) {
            errors.add(error(pointer, "dsl.syntax.minItems", written(minProperties)));
        }
        JsonNode properties = s.get("properties");
        JsonNode additional = s.get("additionalProperties");
        JsonNode propertyNames = s.get("propertyNames");
        Iterator<Map.Entry<String, JsonNode>> fields = instance.properties().iterator();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String child = DslPointers.child(pointer, field.getKey());
            if (propertyNames != null) {
                evaluate(propertyNames, JsonNodeFactory.instance.stringNode(field.getKey()), child, errors);
            }
            JsonNode propertySchema = properties == null ? null : properties.get(field.getKey());
            if (propertySchema != null) {
                evaluate(propertySchema, field.getValue(), child, errors);
            } else if (additional != null) {
                if (additional.isBoolean()) {
                    if (!additional.asBoolean()) {
                        errors.add(error(child, "dsl.syntax.unknownProperty", DslLimits.arg(field.getKey())));
                    }
                } else {
                    evaluate(additional, field.getValue(), child, errors);
                }
            }
        }
    }

    private static boolean matchesType(JsonNode type, JsonNode instance) {
        if (type.isArray()) {
            for (JsonNode t : type) {
                if (matchesType(t.asString(), instance)) {
                    return true;
                }
            }
            return false;
        }
        return matchesType(type.asString(), instance);
    }

    private static boolean matchesType(String type, JsonNode instance) {
        return switch (type) {
            case "object" -> instance.isObject();
            case "array" -> instance.isArray();
            case "string" -> instance.isString();
            case "boolean" -> instance.isBoolean();
            case "null" -> instance.isNull();
            case "number" -> instance.isNumber();
            case "integer" -> instance.isIntegralNumber() || (instance.isNumber() && isWhole(instance.decimalValue()));
            default -> false;
        };
    }

    private static boolean isWhole(BigDecimal value) {
        return value.signum() == 0 || value.stripTrailingZeros().scale() <= 0;
    }

    private static String typeList(JsonNode type) {
        if (!type.isArray()) {
            return type.asString();
        }
        StringJoiner joiner = new StringJoiner(",");
        for (JsonNode t : type) {
            joiner.add(t.asString());
        }
        return joiner.toString();
    }

    private static boolean sameValue(JsonNode expected, JsonNode actual) {
        if (expected.isNumber() && actual.isNumber()) {
            return expected.decimalValue().compareTo(actual.decimalValue()) == 0;
        }
        return expected.equals(actual);
    }

    /** 書かれた値の文字（対応表は object、並びは array。先頭 100 文字）。 */
    static String written(JsonNode value) {
        if (value == null || value.isNull()) {
            return "null";
        }
        if (value.isObject()) {
            return "object";
        }
        if (value.isArray()) {
            return "array";
        }
        if (value.isNumber()) {
            return DslLimits.arg(
                    value.isIntegralNumber()
                            ? value.bigIntegerValue().toString()
                            : value.decimalValue().toPlainString());
        }
        return DslLimits.arg(value.asString());
    }
}
