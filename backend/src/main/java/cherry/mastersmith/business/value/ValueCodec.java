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
package cherry.mastersmith.business.value;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.regex.Pattern;

/** 要求の値（文字）を受け渡しの型として読み、応答の文字に直す（BIZ-059〜066）。 */
public final class ValueCodec {

    private static final Pattern INTEGER = Pattern.compile("[+-]?[0-9]+");
    private static final Pattern DECIMAL = Pattern.compile("[+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)");
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final Pattern LOCAL_DATETIME =
            Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}(:[0-9]{2}(\\.[0-9]{1,9})?)?");
    private static final Pattern OFFSET = Pattern.compile("(Z|z|[+-][0-9]{2}:[0-9]{2})$");
    private static final Pattern LOCAL_TIME = Pattern.compile("[0-9]{2}:[0-9]{2}(:[0-9]{2}(\\.[0-9]{1,9})?)?");

    /** 読んだ結果。 */
    public record Parsed(Object value, String error) {

        public static final String INVALID = "INVALID_VALUE";
        public static final String OUT_OF_RANGE = "OUT_OF_RANGE";

        static Parsed ok(Object value) {
            return new Parsed(value, null);
        }

        static Parsed fail(String error) {
            return new Parsed(null, error);
        }

        public boolean ok() {
            return error == null;
        }
    }

    private ValueCodec() {}

    /** 要求の値を型として読む（空でない文字）。整数の形で範囲の外なら OUT_OF_RANGE。 */
    public static Parsed parse(ColumnType type, String text) {
        try {
            return switch (type.valueType()) {
                case STRING, OTHER -> Parsed.ok(text);
                case INTEGER, BIG_INTEGER -> {
                    if (!INTEGER.matcher(text).matches()) {
                        yield Parsed.fail(Parsed.INVALID);
                    }
                    BigInteger v = new BigInteger(text.startsWith("+") ? text.substring(1) : text);
                    BigInteger[] range = type.integerRange();
                    if (v.compareTo(range[0]) < 0 || v.compareTo(range[1]) > 0) {
                        yield Parsed.fail(Parsed.OUT_OF_RANGE);
                    }
                    yield Parsed.ok(v);
                }
                case DECIMAL ->
                    DECIMAL.matcher(text).matches()
                            ? Parsed.ok(new BigDecimal(text.endsWith(".") ? text + "0" : text))
                            : Parsed.fail(Parsed.INVALID);
                case BOOLEAN ->
                    "true".equals(text)
                            ? Parsed.ok(Boolean.TRUE)
                            : "false".equals(text) ? Parsed.ok(Boolean.FALSE) : Parsed.fail(Parsed.INVALID);
                case DATE ->
                    DATE.matcher(text).matches() ? Parsed.ok(LocalDate.parse(text)) : Parsed.fail(Parsed.INVALID);
                case DATETIME ->
                    LOCAL_DATETIME.matcher(text).matches()
                            ? Parsed.ok(LocalDateTime.parse(text))
                            : Parsed.fail(Parsed.INVALID);
                case DATETIME_TZ -> {
                    if (OFFSET.matcher(text).find()) {
                        String local = text.replaceFirst("(Z|z|[+-][0-9]{2}:[0-9]{2})$", "");
                        if (!LOCAL_DATETIME.matcher(local).matches()) {
                            yield Parsed.fail(Parsed.INVALID);
                        }
                        yield Parsed.ok(OffsetDateTime.parse(
                                        local + text.substring(local.length()).toUpperCase())
                                .withOffsetSameInstant(ZoneOffset.UTC));
                    }
                    yield LOCAL_DATETIME.matcher(text).matches()
                            ? Parsed.ok(LocalDateTime.parse(text).atOffset(ZoneOffset.UTC))
                            : Parsed.fail(Parsed.INVALID);
                }
                case TIME ->
                    LOCAL_TIME.matcher(text).matches() ? Parsed.ok(LocalTime.parse(text)) : Parsed.fail(Parsed.INVALID);
                case TIME_TZ -> {
                    if (OFFSET.matcher(text).find()) {
                        String local = text.replaceFirst("(Z|z|[+-][0-9]{2}:[0-9]{2})$", "");
                        if (!LOCAL_TIME.matcher(local).matches()) {
                            yield Parsed.fail(Parsed.INVALID);
                        }
                        yield Parsed.ok(OffsetTime.parse(
                                local + text.substring(local.length()).toUpperCase()));
                    }
                    yield LOCAL_TIME.matcher(text).matches()
                            ? Parsed.ok(LocalTime.parse(text).atOffset(ZoneOffset.UTC))
                            : Parsed.fail(Parsed.INVALID);
                }
                case BINARY -> Parsed.fail(Parsed.INVALID);
            };
        } catch (DateTimeParseException | ArithmeticException | NumberFormatException e) {
            return Parsed.fail(Parsed.INVALID);
        }
    }

    /** 秒の端数の桁（末尾の 0 を数えない）。 */
    public static int fractionDigits(Object value) {
        int nanos;
        if (value instanceof TemporalAccessor t && t.isSupported(ChronoField.NANO_OF_SECOND)) {
            nanos = t.get(ChronoField.NANO_OF_SECOND);
        } else {
            return 0;
        }
        if (nanos == 0) {
            return 0;
        }
        String s = String.format("%09d", nanos).replaceAll("0+$", "");
        return s.length();
    }

    /** 型つきの値を応答・監査の文字に直す（作成で送った値の key に使う）。 */
    public static String format(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal d) {
            return d.toPlainString();
        }
        if (value instanceof OffsetDateTime odt) {
            OffsetDateTime utc = odt.withOffsetSameInstant(ZoneOffset.UTC);
            return utc.toLocalDateTime().toString().replaceAll("T(\\d{2}:\\d{2})$", "T$1:00") + "+00:00";
        }
        if (value instanceof LocalDateTime ldt) {
            return withSeconds(ldt.toString());
        }
        if (value instanceof LocalTime lt) {
            String s = lt.toString();
            return s.length() == 5 ? s + ":00" : s;
        }
        if (value instanceof OffsetTime ot) {
            String local = ot.toLocalTime().toString();
            local = local.length() == 5 ? local + ":00" : local;
            String offset = ot.getOffset().getId();
            return local + ("Z".equals(offset) ? "+00:00" : offset);
        }
        return value.toString();
    }

    private static String withSeconds(String iso) {
        return iso.length() == 16 ? iso + ":00" : iso;
    }

    /** 日時を桁をそろえて文字にする（digits が null なら値の桁のまま）。 */
    public static String formatLocal(LocalDateTime value, Integer digits) {
        String base = String.format(
                "%04d-%02d-%02dT%02d:%02d:%02d",
                value.getYear(),
                value.getMonthValue(),
                value.getDayOfMonth(),
                value.getHour(),
                value.getMinute(),
                value.getSecond());
        return base + fraction(value.getNano(), digits);
    }

    public static String formatLocal(LocalTime value, Integer digits) {
        return String.format("%02d:%02d:%02d", value.getHour(), value.getMinute(), value.getSecond())
                + fraction(value.getNano(), digits);
    }

    static String fraction(int nanos, Integer digits) {
        if (digits == null) {
            if (nanos == 0) {
                return "";
            }
            return "." + String.format("%09d", nanos).replaceAll("0+$", "");
        }
        if (digits <= 0) {
            return "";
        }
        return "." + String.format("%09d", nanos).substring(0, Math.min(9, digits));
    }
}
