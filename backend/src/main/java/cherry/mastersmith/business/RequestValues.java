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

import cherry.mastersmith.business.value.ValueCodec;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** 要求の本文の値の読み取り（名前と値は本文で運ぶ。BIZ-009）。 */
public final class RequestValues {

    public static final int MAX_VALUE_LENGTH = 1_000;

    private RequestValues() {}

    /** 文字の項目（文字でなければ null）。 */
    public static String name(JsonNode body, String field) {
        JsonNode node = body.get(field);
        return node != null && node.isString() ? node.asString() : null;
    }

    /** 値の項目（無い・null は null。数・真偽は文字にする。配列・オブジェクトは本文の形の誤り）。 */
    public static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isContainer()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        return node.asString();
    }

    public static int length(String value) {
        return value.codePointCount(0, value.length());
    }

    /**
     * 主キーの値の確かめ（BIZ-033）。誤りは violations に足し、誤りが無ければカラムごとの型つきの値を返す。
     */
    public static Map<TableContext.Column, Object> key(TableContext ctx, JsonNode keyNode,
            List<FieldViolation> violations) {
        Map<TableContext.Column, Object> key = new LinkedHashMap<>();
        boolean object = keyNode != null && keyNode.isObject();
        int before = violations.size();
        for (TableContext.Column pk : ctx.primaryKey()) {
            JsonNode v = object ? keyNode.get(pk.name()) : null;
            if (v == null || v.isMissingNode()) {
                violations.add(FieldViolation.of(pk.name(), Reasons.KEY_MISMATCH));
                continue;
            }
            if (!v.isString() && !v.isNumber() && !v.isBoolean()) {
                violations.add(FieldViolation.of(pk.name(), Reasons.INVALID_VALUE));
                continue;
            }
            String text = v.asString();
            if (length(text) > MAX_VALUE_LENGTH) {
                violations.add(FieldViolation.of(pk.name(), Reasons.INVALID_VALUE));
                continue;
            }
            ValueCodec.Parsed parsed = ValueCodec.parse(pk.type(), text);
            if (!parsed.ok()) {
                violations.add(FieldViolation.of(pk.name(), Reasons.INVALID_VALUE));
                continue;
            }
            key.put(pk, parsed.value());
        }
        if (object) {
            for (Map.Entry<String, JsonNode> e : keyNode.properties()) {
                if (!ctx.table().primaryKey().contains(e.getKey())) {
                    violations.add(FieldViolation.of(ctx.fieldName(e.getKey()), Reasons.KEY_MISMATCH));
                }
            }
        }
        return violations.size() == before ? key : null;
    }
}
