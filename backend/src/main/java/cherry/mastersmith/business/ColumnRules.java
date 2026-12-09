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

import cherry.mastersmith.business.value.ColumnType;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.Label;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import cherry.mastersmith.dsl.model.DslModel.Validation;
import java.math.BigDecimal;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * カラムの入力の検証の材料（BIZ-044）。定義の応答とサーバーの検証の両方がこれを使う。
 *
 * @param required 必須
 * @param nullable NULL を許す
 * @param minLength 文字数の下限（STRING だけ）
 * @param maxLength 文字数の上限（STRING だけ。最大 10,000）
 * @param precision 全体の桁（DECIMAL だけ）
 * @param scale 小数の桁（DECIMAL で precision があるとき。無ければ 0）
 * @param min 下限（数の型だけ）
 * @param max 上限（数の型だけ）
 * @param choices 固定の選択肢（select・radio の FIXED だけ。無ければ null）
 * @param pattern 正規表現（STRING だけ）
 * @param patternMessage 正規表現の誤りの文
 * @param fractionDigits 秒の端数の桁の上限（日時・時刻）
 * @param unique 一意
 */
public record ColumnRules(
        boolean required,
        boolean nullable,
        Long minLength,
        Long maxLength,
        Long precision,
        Long scale,
        BigDecimal min,
        BigDecimal max,
        List<OptionItem> choices,
        String pattern,
        Label patternMessage,
        Integer fractionDigits,
        boolean unique) {

    public static final long MAX_TEXT = 10_000L;

    public static ColumnRules of(ColumnDef column, ColumnType type) {
        ValueType vt = type.valueType();
        boolean required = false;
        boolean unique = false;
        Long minLength = null;
        Long dslMaxLength = null;
        BigDecimal min = null;
        BigDecimal max = null;
        String pattern = null;
        Label patternMessage = null;
        for (Validation v : column.validations()) {
            switch (v.type()) {
                case "required" -> required = true;
                case "unique" -> unique = true;
                case "minLength" -> minLength = longValue(v.value());
                case "maxLength" -> dslMaxLength = longValue(v.value());
                case "min" -> min = decimal(v.value());
                case "max" -> max = decimal(v.value());
                case "pattern" -> {
                    pattern = v.value() == null ? null : v.value().asString();
                    patternMessage = v.message();
                }
                default -> {
                    // 当てない
                }
            }
        }
        boolean string = vt == ValueType.STRING;
        Long maxLength = null;
        if (string) {
            long m = MAX_TEXT;
            if (dslMaxLength != null) {
                m = Math.min(m, dslMaxLength);
            }
            Long dbLength = column.dbType().length();
            if (dbLength != null && dbLength > 0) {
                m = Math.min(m, dbLength);
            }
            maxLength = m;
        }
        Long precision = null;
        Long scale = null;
        if (vt == ValueType.DECIMAL && column.dbType().precision() != null) {
            precision = column.dbType().precision();
            scale = column.dbType().scale() == null ? 0L : column.dbType().scale();
        }
        List<OptionItem> choices = null;
        String formPart = column.formPart();
        if (("select".equals(formPart) || "radio".equals(formPart))
                && column.options() != null
                && "FIXED".equals(column.options().source())) {
            choices = column.options().items() == null
                    ? List.of()
                    : List.copyOf(column.options().items());
        }
        return new ColumnRules(
                required,
                column.dbType().nullable(),
                string ? minLength : null,
                maxLength,
                precision,
                scale,
                vt.numeric() ? min : null,
                vt.numeric() ? max : null,
                choices,
                string ? pattern : null,
                string ? patternMessage : null,
                type.fractionDigits(),
                unique);
    }

    private static Long longValue(JsonNode node) {
        return node != null && node.isNumber() ? node.asLong() : null;
    }

    private static BigDecimal decimal(JsonNode node) {
        if (node == null || !node.isNumber()) {
            return null;
        }
        return node.decimalValue();
    }
}
