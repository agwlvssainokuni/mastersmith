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

import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.targetdb.DbProduct;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;

/** SQL の組み立ての DB ごとの違い（BIZ-016・BIZ-028・BIZ-029）。名前は DSL にあるものだけを渡す。 */
public final class SqlDialect {

    private final DbProduct product;

    public SqlDialect(DbProduct product) {
        this.product = product;
    }

    public DbProduct product() {
        return product;
    }

    private boolean postgres() {
        return product == DbProduct.POSTGRESQL;
    }

    /** 識別子を DB の引用符で囲む（中の引用符は二重にする）。 */
    public String quote(String name) {
        if (postgres()) {
            return "\"" + name.replace("\"", "\"\"") + "\"";
        }
        return "`" + name.replace("`", "``") + "`";
    }

    /** スキーマ名で修飾したテーブル。 */
    public String table(String schema, String table) {
        return quote(schema) + "." + quote(table);
    }

    private static String qualified(String alias, String quoted) {
        return alias == null ? quoted : alias + "." + quoted;
    }

    /** 選ぶ列（OTHER は DB が文字にした値）。 */
    public String selectExpr(String alias, String column, ValueType type) {
        String col = qualified(alias, quote(column));
        if (type == ValueType.OTHER) {
            return postgres() ? "CAST(" + col + " AS TEXT)" : "CAST(" + col + " AS CHAR)";
        }
        return col;
    }

    /** 比べる左辺（PostgreSQL の timetz は UTC に直す）。 */
    public String compareExpr(String alias, String column, ValueType type) {
        String col = qualified(alias, quote(column));
        if (postgres() && type == ValueType.TIME_TZ) {
            return "(" + col + " AT TIME ZONE 'UTC')";
        }
        return col;
    }

    /** 並べ替えの句の1つ（NULL は昇順で最後、降順で最初。文字は先頭 100 文字）。 */
    public String orderTerm(String alias, String column, ValueType type, boolean descending) {
        String col = compareExpr(alias, column, type);
        String key = type == ValueType.STRING ? "SUBSTR(" + col + ", 1, 100)" : col;
        String dir = descending ? "DESC" : "ASC";
        if (postgres()) {
            return key + " " + dir + (descending ? " NULLS FIRST" : " NULLS LAST");
        }
        return "(" + col + " IS NULL) " + dir + ", " + key + " " + dir;
    }

    /** 型つきの値をバインドする。 */
    public void bind(PreparedStatement ps, int index, ValueType type, Object value) throws SQLException {
        if (value == null) {
            ps.setObject(index, null);
            return;
        }
        switch (value) {
            case String s -> ps.setString(index, s);
            case BigInteger i -> {
                if (i.bitLength() < 64) {
                    ps.setLong(index, i.longValue());
                } else {
                    ps.setBigDecimal(index, new BigDecimal(i));
                }
            }
            case BigDecimal d -> ps.setBigDecimal(index, d);
            case Boolean b -> ps.setBoolean(index, b);
            case OffsetDateTime odt -> {
                OffsetDateTime utc = odt.withOffsetSameInstant(ZoneOffset.UTC);
                if (postgres()) {
                    ps.setObject(index, utc);
                } else {
                    ps.setObject(index, utc.toLocalDateTime());
                }
            }
            case OffsetTime ot -> ps.setObject(index, type == ValueType.TIME_TZ && isCompareUtc()
                    ? ot.withOffsetSameInstant(ZoneOffset.UTC) : ot);
            default -> ps.setObject(index, value);
        }
    }

    private boolean isCompareUtc() {
        return postgres();
    }

    /** 比べるための値（timetz は UTC に直す）。 */
    public Object compareValue(ValueType type, Object value) {
        if (value instanceof OffsetTime ot && postgres()) {
            return ot.withOffsetSameInstant(ZoneOffset.UTC);
        }
        return value;
    }
}
