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

import cherry.mastersmith.targetdb.DbProduct;
import java.math.BigInteger;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DSL の型の名前から決めた、カラムの型の情報（BIZ-057・BIZ-060・BIZ-063）。
 *
 * @param valueType 受け渡しの型
 * @param baseName 前処理の後の型の名前（小文字。「(」から後ろを除き、整数の unsigned と時差の語は残す）
 * @param fractionDigits 秒の端数の桁（日時・時刻。無ければ null）
 * @param equalityUsable 完全一致（=）に使えるか
 */
public record ColumnType(ValueType valueType, String baseName, Integer fractionDigits, boolean equalityUsable) {

    private static final Pattern PAREN = Pattern.compile("\\(([^)]*)\\)");
    private static final Set<String> STRINGS = Set.of(
            "char",
            "varchar",
            "nchar",
            "nvarchar",
            "text",
            "tinytext",
            "mediumtext",
            "longtext",
            "character",
            "character varying",
            "clob",
            "bpchar");
    private static final Set<String> SPATIAL = Set.of(
            "geometry",
            "point",
            "linestring",
            "polygon",
            "multipoint",
            "multilinestring",
            "multipolygon",
            "geometrycollection",
            "geomcollection");
    private static final Set<String> MY_DECIMAL =
            Set.of("decimal", "dec", "fixed", "numeric", "float", "double", "double precision", "real");
    private static final Set<String> MY_BINARY =
            Set.of("binary", "varbinary", "tinyblob", "blob", "mediumblob", "longblob");
    private static final Set<String> PG_DECIMAL =
            Set.of("numeric", "decimal", "real", "double precision", "float4", "float8");
    private static final Set<String> PG_NO_EQUALITY =
            Set.of("json", "xml", "point", "line", "lseg", "box", "path", "polygon", "circle");

    private static final Set<String> INTEGER_NAMES =
            Set.of("tinyint", "smallint", "mediumint", "int", "integer", "bigint");
    private static final Set<String> TIME_NAMES = Set.of("timestamp", "time");
    private static final Pattern TIME_ZONE = Pattern.compile("(^|\\s)(with|without) time zone(\\s|$)");

    /**
     * 前処理（BIZ-057）。小文字にし、最初の「(」から後ろを除き、空白をまとめる。ただし整数の型の {@code unsigned} と、
     * {@code timestamp(n)}・{@code time(n)} の後ろの {@code with time zone}・{@code without time zone} は残す。
     */
    static String base(String name) {
        String lower = name.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
        int paren = lower.indexOf('(');
        if (paren < 0) {
            return lower;
        }
        String head = lower.substring(0, paren).strip();
        String tail = " " + lower.substring(paren) + " ";
        if (INTEGER_NAMES.contains(head) && tail.matches(".*[\\s)]unsigned\\s.*")) {
            return head + " unsigned";
        }
        if (TIME_NAMES.contains(head)) {
            Matcher m = TIME_ZONE.matcher(tail.replace(")", ") "));
            if (m.find()) {
                return head + " " + m.group(2) + " time zone";
            }
        }
        return head;
    }

    /** 名前の括弧の中の最初の数。 */
    static Integer parenNumber(String name) {
        Matcher m = PAREN.matcher(name);
        if (!m.find()) {
            return null;
        }
        String first = m.group(1).split(",")[0].strip();
        try {
            return Integer.parseInt(first);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 型を決める。product が null（対象DB の種類が分からない）なら 3 種類の結果を狭める向きにまとめる。 */
    public static ColumnType of(
            String dbTypeName, String formPart, Long dslLength, Long dslPrecision, DbProduct product) {
        String base = base(dbTypeName);
        Integer paren = parenNumber(dbTypeName);
        ValueType type;
        boolean equality;
        if (product == null) {
            EnumSet<ValueType> types = EnumSet.noneOf(ValueType.class);
            boolean eq = true;
            for (DbProduct p : DbProduct.values()) {
                types.add(type(base, paren, formPart, dslLength, dslPrecision, p));
                eq &= equalityUsable(base, p);
            }
            type = types.contains(ValueType.BINARY)
                    ? ValueType.BINARY
                    : types.size() == 1 ? types.iterator().next() : ValueType.OTHER;
            equality = eq;
        } else {
            type = type(base, paren, formPart, dslLength, dslPrecision, product);
            equality = equalityUsable(base, product);
        }
        Integer digits = null;
        if (type == ValueType.DATETIME
                || type == ValueType.DATETIME_TZ
                || type == ValueType.TIME
                || type == ValueType.TIME_TZ) {
            if (paren != null) {
                digits = Math.max(0, Math.min(9, paren));
            } else if (dslPrecision != null) {
                digits = (int) Math.max(0, Math.min(9, dslPrecision));
            }
        }
        return new ColumnType(type, base, digits, equality && type != ValueType.BINARY);
    }

    private static boolean equalityUsable(String base, DbProduct product) {
        return switch (product) {
            case POSTGRESQL -> !PG_NO_EQUALITY.contains(base);
            case MYSQL -> !base.equals("json");
            case MARIADB -> true;
        };
    }

    private static ValueType type(
            String base, Integer paren, String formPart, Long dslLength, Long dslPrecision, DbProduct product) {
        boolean toggle = "checkbox".equals(formPart) || "switch".equals(formPart);
        if (product == DbProduct.POSTGRESQL) {
            return switch (base) {
                case "bool", "boolean" -> ValueType.BOOLEAN;
                case "timestamptz", "timestamp with time zone" -> ValueType.DATETIME_TZ;
                case "timestamp", "timestamp without time zone" -> ValueType.DATETIME;
                case "timetz", "time with time zone" -> ValueType.TIME_TZ;
                case "time", "time without time zone" -> ValueType.TIME;
                case "smallint", "integer", "int", "int2", "int4" -> ValueType.INTEGER;
                case "bigint", "int8" -> ValueType.BIG_INTEGER;
                case "date" -> ValueType.DATE;
                case "bytea" -> ValueType.BINARY;
                default ->
                    STRINGS.contains(base)
                            ? ValueType.STRING
                            : PG_DECIMAL.contains(base) ? ValueType.DECIMAL : ValueType.OTHER;
            };
        }
        String noUnsigned = base.replace(" unsigned", "").strip();
        if (base.equals("bool") || base.equals("boolean")) {
            return ValueType.BOOLEAN;
        }
        if (noUnsigned.equals("tinyint") && (Integer.valueOf(1).equals(paren) || toggle)) {
            return ValueType.BOOLEAN;
        }
        if (base.equals("bit")) {
            long length =
                    paren != null ? paren : dslPrecision != null ? dslPrecision : dslLength != null ? dslLength : 1;
            return length == 1 ? ValueType.BOOLEAN : ValueType.BINARY;
        }
        if (SPATIAL.contains(base)) {
            return ValueType.BINARY;
        }
        return switch (noUnsigned) {
            case "timestamp" -> ValueType.DATETIME_TZ;
            case "datetime" -> ValueType.DATETIME;
            case "time" -> ValueType.TIME;
            case "tinyint", "smallint", "mediumint", "int", "integer" -> ValueType.INTEGER;
            case "bigint" -> ValueType.BIG_INTEGER;
            case "date" -> ValueType.DATE;
            default ->
                STRINGS.contains(base)
                        ? ValueType.STRING
                        : MY_DECIMAL.contains(base)
                                ? ValueType.DECIMAL
                                : MY_BINARY.contains(base) ? ValueType.BINARY : ValueType.OTHER;
        };
    }

    /** 整数の範囲（BIZ-060）。整数の型でなければ null。 */
    public BigInteger[] integerRange() {
        if (valueType != ValueType.INTEGER && valueType != ValueType.BIG_INTEGER) {
            return null;
        }
        boolean unsigned = baseName.matches(".*(^|\\s)unsigned(\\s|$).*");
        String name = baseName.replace(" unsigned", "").strip();
        long[] range = switch (name) {
            case "tinyint" -> new long[] {-128, 255};
            case "smallint" -> new long[] {-32_768, 65_535};
            case "mediumint" -> new long[] {-8_388_608, 16_777_215};
            case "int", "integer" -> new long[] {-2_147_483_648L, 4_294_967_295L};
            case "int2" -> new long[] {-32_768, 32_767};
            case "int4" -> new long[] {-2_147_483_648L, 2_147_483_647L};
            case "int8" -> new long[] {Long.MIN_VALUE, Long.MAX_VALUE};
            default -> null;
        };
        BigInteger max;
        BigInteger min;
        if (range != null) {
            min = BigInteger.valueOf(range[0]);
            max = BigInteger.valueOf(range[1]);
        } else {
            min = BigInteger.valueOf(Long.MIN_VALUE);
            max = new BigInteger("18446744073709551615");
        }
        if (unsigned) {
            min = BigInteger.ZERO;
        }
        return new BigInteger[] {min, max};
    }
}
