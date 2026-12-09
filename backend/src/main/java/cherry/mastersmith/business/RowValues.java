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
import cherry.mastersmith.business.value.ValueCodec;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.targetdb.DbProduct;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;

/** 結果の値を応答の文字に直す（BIZ-059・BIZ-062・BIZ-065）。 */
public final class RowValues {

    /** 保存されている値を DSL の型で読めない（要求全体を 409 にする）。 */
    public static final class UnreadableValueException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        UnreadableValueException() {
            super(null, null, false, false);
        }
    }

    private RowValues() {}

    /** 1つのセルを読む。NULL は null。 */
    public static String read(ResultSet rs, int index, ValueType type, DbProduct product) throws SQLException {
        return read(rs, index, type, null, product);
    }

    /** 1つのセルを読む。dslDigits は DSL の型の秒の端数の桁（MySQL で使う。無ければ null）。 */
    public static String read(ResultSet rs, int index, ColumnType columnType, DbProduct product) throws SQLException {
        return read(rs, index, columnType.valueType(), columnType.fractionDigits(), product);
    }

    private static String read(ResultSet rs, int index, ValueType type, Integer dslDigits, DbProduct product)
            throws SQLException {
        switch (type) {
            case STRING, OTHER -> {
                return rs.getString(index);
            }
            case INTEGER, BIG_INTEGER -> {
                BigDecimal d = number(rs, index);
                if (d == null) {
                    return null;
                }
                try {
                    // 端数のある値は整数として読めない（切り捨てない。BIZ-065）
                    return d.toBigIntegerExact().toString();
                } catch (ArithmeticException e) {
                    throw new UnreadableValueException();
                }
            }
            case DECIMAL -> {
                BigDecimal d = number(rs, index);
                return d == null ? null : d.toPlainString();
            }
            case BOOLEAN -> {
                if (product == DbProduct.POSTGRESQL) {
                    boolean b;
                    try {
                        b = rs.getBoolean(index);
                    } catch (SQLException e) {
                        throw unreadable(e);
                    }
                    return rs.wasNull() ? null : Boolean.toString(b);
                }
                String raw = rs.getString(index);
                if (raw == null) {
                    return null;
                }
                long v;
                try {
                    v = rs.getLong(index);
                } catch (SQLException e) {
                    throw new UnreadableValueException();
                }
                if (v == 0) {
                    return "false";
                }
                if (v == 1) {
                    return "true";
                }
                throw new UnreadableValueException();
            }
            case DATE, DATETIME, DATETIME_TZ, TIME, TIME_TZ -> {
                return temporal(rs, index, type, dslDigits, product);
            }
            default -> throw new IllegalStateException("BINARY は読まない");
        }
    }

    /** 数として読む。読めなければ（DB の値が DSL の型に合わない）要求全体を 409 にする（BIZ-065・BIZ-017）。 */
    private static BigDecimal number(ResultSet rs, int index) throws SQLException {
        try {
            return rs.getBigDecimal(index);
        } catch (SQLException e) {
            throw unreadable(e);
        } catch (RuntimeException e) {
            throw new UnreadableValueException();
        }
    }

    /** 値の変換の失敗は読めない値にする。通信の断絶（SQLState 08）はそのまま投げる。 */
    private static SQLException unreadable(SQLException e) {
        if (e.getSQLState() != null && e.getSQLState().startsWith("08")) {
            return e;
        }
        throw new UnreadableValueException();
    }

    private static Integer scale(ResultSet rs, int index) {
        try {
            ResultSetMetaData md = rs.getMetaData();
            int s = md.getScale(index);
            return s < 0 || s > 9 ? null : s;
        } catch (SQLException | RuntimeException e) {
            return null;
        }
    }

    private static String temporal(ResultSet rs, int index, ValueType type, Integer dslDigits, DbProduct product)
            throws SQLException {
        String raw = rs.getString(index);
        if (raw == null) {
            return null;
        }
        if (raw.isEmpty() || !Character.isDigit(raw.charAt(0)) || raw.startsWith("0000-00-00") || hourOver(raw, type)) {
            // infinity・負の時刻・ゼロの日付・24 時間を超える時刻などは DB の文字のまま（BIZ-065）
            return raw;
        }
        try {
            // 列情報の桁は日時の型だけに当てる。時刻は値の桁のまま（PostgreSQL の timetz の例に合わせる）
            Integer digits = null;
            if (type == ValueType.DATETIME || type == ValueType.DATETIME_TZ) {
                // MySQL のドライバーは列情報に桁を返さず、timestamp の文字は端数を落とすため、DSL の型の桁を使う
                // （無ければ DB が送った文字から数える）
                if (product == DbProduct.MYSQL) {
                    digits = dslDigits != null ? dslDigits : rawFractionDigits(raw);
                } else {
                    digits = scale(rs, index);
                }
            }
            return switch (type) {
                case DATE -> {
                    LocalDate d = rs.getObject(index, LocalDate.class);
                    yield d == null ? null : d.toString();
                }
                case DATETIME -> {
                    LocalDateTime v = rs.getObject(index, LocalDateTime.class);
                    yield v == null ? null : ValueCodec.formatLocal(v, digits);
                }
                case DATETIME_TZ -> {
                    LocalDateTime utc;
                    if (product == DbProduct.POSTGRESQL) {
                        OffsetDateTime v = rs.getObject(index, OffsetDateTime.class);
                        utc = v == null
                                ? null
                                : v.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
                    } else {
                        utc = rs.getObject(index, LocalDateTime.class);
                    }
                    yield utc == null ? null : ValueCodec.formatLocal(utc, digits) + "+00:00";
                }
                case TIME -> {
                    LocalTime v = rs.getObject(index, LocalTime.class);
                    yield v == null ? null : ValueCodec.formatLocal(v, digits);
                }
                case TIME_TZ -> {
                    OffsetTime v = rs.getObject(index, OffsetTime.class);
                    if (v == null) {
                        yield null;
                    }
                    String offset = v.getOffset().getId();
                    yield ValueCodec.formatLocal(v.toLocalTime(), digits) + ("Z".equals(offset) ? "+00:00" : offset);
                }
                default -> raw;
            };
        } catch (SQLException | RuntimeException e) {
            if (e instanceof SQLException s
                    && s.getSQLState() != null
                    && s.getSQLState().startsWith("08")) {
                throw s;
            }
            return raw;
        }
    }

    private static boolean hourOver(String raw, ValueType type) {
        if (type != ValueType.TIME && type != ValueType.TIME_TZ) {
            return false;
        }
        int colon = raw.indexOf(':');
        if (colon <= 0) {
            return true;
        }
        try {
            return Integer.parseInt(raw.substring(0, colon)) >= 24;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    static int rawFractionDigits(String raw) {
        int dot = raw.indexOf('.', Math.max(0, raw.indexOf(':')));
        if (dot < 0) {
            return 0;
        }
        int n = 0;
        while (dot + 1 + n < raw.length() && Character.isDigit(raw.charAt(dot + 1 + n))) {
            n++;
        }
        return n;
    }

    /** 文字数（コードポイント）で切る。切ったら true を返す配列の1要素目に入れる。 */
    public static String truncate(String value, int limit, boolean[] truncated) {
        if (value == null) {
            return null;
        }
        if (value.codePointCount(0, value.length()) <= limit) {
            return value;
        }
        truncated[0] = true;
        return value.substring(0, value.offsetByCodePoints(0, limit));
    }
}
