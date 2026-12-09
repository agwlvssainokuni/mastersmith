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

package cherry.mastersmith.common.web;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import tools.jackson.databind.JsonNode;

/**
 * 要求の本文（JSON のオブジェクト）から項目を読む。決めた項目のほかは読み捨てる。
 */
public final class JsonBody {

    /** 項目の形。 */
    public enum Kind {
        MISSING,
        NULL,
        STRING,
        OTHER
    }

    /** 読んだ項目。 */
    public record Field(Kind kind, String value) {

        /** 値が無い（項目なし・null・空の文字列）。 */
        public boolean isAbsentOrEmpty() {
            return kind == Kind.MISSING || kind == Kind.NULL || (kind == Kind.STRING && value.isEmpty());
        }

        /** 文字列なら値、そうでなければ null。 */
        public String stringOrNull() {
            return kind == Kind.STRING ? value : null;
        }

        @Override
        public String toString() {
            return "Field[" + kind + "]";
        }
    }

    private final JsonNode node;

    private JsonBody(JsonNode node) {
        this.node = node;
    }

    /** 本文の JSON がオブジェクトでなければ 400 MALFORMED_REQUEST。 */
    public static JsonBody of(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        return new JsonBody(node);
    }

    public Field field(String name) {
        JsonNode value = node.get(name);
        if (value == null || value.isMissingNode()) {
            return new Field(Kind.MISSING, null);
        }
        if (value.isNull()) {
            return new Field(Kind.NULL, null);
        }
        if (value.isString()) {
            return new Field(Kind.STRING, value.asString());
        }
        return new Field(Kind.OTHER, null);
    }

    /** 整数の項目。無い・null なら null。整数でない値は 400 MALFORMED_REQUEST（本文の読み取りの誤り）。 */
    public Long longField(String name) {
        JsonNode value = node.get(name);
        if (value == null || value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (value.isIntegralNumber() && value.canConvertToLong()) {
            return value.asLong();
        }
        if (value.isString() && value.asString().matches("-?[0-9]{1,18}")) {
            return Long.parseLong(value.asString());
        }
        throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
    }

    /** 文字列の項目（数・真偽は文字にする。対応表・並びは 400 MALFORMED_REQUEST）。無い・null なら null。 */
    public String textField(String name) {
        JsonNode value = node.get(name);
        if (value == null || value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (value.isContainer()) {
            throw new ApiException(ProblemCodes.MALFORMED_REQUEST);
        }
        return value.asString();
    }

    /** 元の木。 */
    public JsonNode node() {
        return node;
    }

    @Override
    public String toString() {
        return "JsonBody[***]";
    }
}
