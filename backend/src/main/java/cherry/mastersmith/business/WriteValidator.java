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
import cherry.mastersmith.business.value.ValueCodec;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.LocalizedText;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** 書き込みの入力の検証（BIZ-043・BIZ-044）。サーバーが正。 */
public final class WriteValidator {

    /** 書き込みの種類。 */
    public enum Mode {
        CREATE,
        UPDATE
    }

    private final TableContext ctx;
    private final Mode mode;
    private final PatternMatcher patterns = new PatternMatcher();

    public WriteValidator(TableContext ctx, Mode mode) {
        this.ctx = ctx;
        this.mode = mode;
    }

    private boolean editable(Column c) {
        return mode == Mode.CREATE ? c.editableOnCreate() : ctx.editableOnUpdate(c);
    }

    /** values を確かめ、誤りが無ければカラムごとの型つきの値（NULL は null）を送った順に返す。 */
    public Map<Column, Object> values(JsonNode node, List<FieldViolation> violations) {
        Map<Column, Object> values = new LinkedHashMap<>();
        boolean object = node != null && node.isObject();
        if (node != null && !node.isMissingNode() && !node.isNull() && !object) {
            throw BusinessErrors.of(cherry.mastersmith.common.error.ProblemCodes.MALFORMED_REQUEST);
        }
        if (mode == Mode.UPDATE && (!object || node.isEmpty())) {
            violations.add(FieldViolation.of("", Reasons.NO_CHANGE));
            return values;
        }
        if (object) {
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                Column c = ctx.readable().get(e.getKey());
                if (c == null) {
                    violations.add(FieldViolation.of("", Reasons.NOT_ALLOWED));
                    continue;
                }
                if (!editable(c)) {
                    violations.add(FieldViolation.of(c.name(), Reasons.NOT_ALLOWED));
                    continue;
                }
                JsonNode v = e.getValue();
                String text;
                if (v == null || v.isNull()) {
                    text = null;
                } else if (v.isContainer()) {
                    violations.add(FieldViolation.of(c.name(), Reasons.INVALID_VALUE));
                    continue;
                } else {
                    text = v.asString();
                }
                FieldViolation violation = check(c, text, values);
                if (violation != null) {
                    violations.add(violation);
                }
            }
        }
        if (mode == Mode.CREATE) {
            for (Column c : ctx.readable().values()) {
                if (c.editableOnCreate() && c.rules().required() && (!object || !node.has(c.name()))) {
                    violations.add(FieldViolation.of(c.name(), Reasons.REQUIRED));
                }
            }
        }
        return values;
    }

    /** 1つの値を表の順に確かめる。通れば values に入れて null を返す。 */
    FieldViolation check(Column c, String text, Map<Column, Object> values) {
        ColumnRules r = c.rules();
        ValueType vt = c.type().valueType();
        String name = c.name();
        if (r.required() && (text == null || text.isEmpty())) {
            return FieldViolation.of(name, Reasons.REQUIRED);
        }
        if (text == null) {
            if (!r.nullable()) {
                return FieldViolation.of(name, Reasons.NOT_NULL);
            }
            values.put(c, null);
            return null;
        }
        if (vt == ValueType.BINARY || vt == ValueType.OTHER) {
            return FieldViolation.of(name, Reasons.NOT_ALLOWED);
        }
        if (text.isEmpty() && vt != ValueType.STRING) {
            return FieldViolation.of(name, Reasons.INVALID_VALUE);
        }
        String formPart = c.def().formPart();
        if (("checkbox".equals(formPart) || "switch".equals(formPart))
                && !"true".equals(text)
                && !"false".equals(text)) {
            return FieldViolation.of(name, Reasons.INVALID_VALUE);
        }
        if (vt == ValueType.STRING) {
            int length = RequestValues.length(text);
            if (r.maxLength() != null && length > r.maxLength()) {
                return FieldViolation.of(name, Reasons.TOO_LONG);
            }
            if (r.minLength() != null && length >= 1 && length < r.minLength()) {
                return FieldViolation.of(name, Reasons.TOO_SHORT);
            }
        }
        if (r.choices() != null && r.choices().stream().map(OptionItem::value).noneMatch(text::equals)) {
            return FieldViolation.of(name, Reasons.NOT_A_CHOICE);
        }
        if (vt == ValueType.STRING && r.pattern() != null && !text.isEmpty()) {
            switch (patterns.match(r.pattern(), text)) {
                case MISMATCH -> {
                    LocalizedText message = r.patternMessage() == null
                            ? null
                            : LocalizedText.of(
                                    r.patternMessage().ja(), r.patternMessage().en());
                    return new FieldViolation(name, Reasons.PATTERN_MISMATCH, message);
                }
                case TIMEOUT -> {
                    return FieldViolation.of(name, Reasons.PATTERN_TIMEOUT);
                }
                default -> {
                    // 合った
                }
            }
        }
        ValueCodec.Parsed parsed = ValueCodec.parse(c.type(), text);
        if (!parsed.ok()) {
            return FieldViolation.of(name, parsed.error());
        }
        Object value = parsed.value();
        if (vt == ValueType.DECIMAL
                && r.precision() != null
                && tooManyDigits((BigDecimal) value, r.precision(), r.scale())) {
            return FieldViolation.of(name, Reasons.TOO_MANY_DIGITS);
        }
        if (vt.numeric()) {
            BigDecimal number = value instanceof BigDecimal d ? d : new BigDecimal((java.math.BigInteger) value);
            if ((r.min() != null && number.compareTo(r.min()) < 0)
                    || (r.max() != null && number.compareTo(r.max()) > 0)) {
                return FieldViolation.of(name, Reasons.OUT_OF_RANGE);
            }
        }
        if (vt.temporal() && r.fractionDigits() != null && ValueCodec.fractionDigits(value) > r.fractionDigits()) {
            return FieldViolation.of(name, Reasons.TOO_MANY_DIGITS);
        }
        values.put(c, value);
        return null;
    }

    static boolean tooManyDigits(BigDecimal value, long precision, long scale) {
        BigDecimal stripped = value.stripTrailingZeros();
        long fraction = Math.max(0, stripped.scale());
        long integer = Math.max(0, stripped.precision() - stripped.scale());
        if (stripped.signum() == 0) {
            integer = 0;
            fraction = 0;
        }
        return fraction > scale || integer > precision - scale;
    }
}
