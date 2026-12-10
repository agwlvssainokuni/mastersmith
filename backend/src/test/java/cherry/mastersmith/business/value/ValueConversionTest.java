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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.targetdb.DbProduct;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class ValueConversionTest {

    private static ValueType type(DbProduct product, String name, String formPart) {
        return ColumnType.of(name, formPart, null, null, product).valueType();
    }

    @Test
    void resolvesValueTypes() {
        assertThat(type(DbProduct.MYSQL, "tinyint(1)", "text")).isEqualTo(ValueType.BOOLEAN);
        assertThat(type(DbProduct.MYSQL, "tinyint", "checkbox")).isEqualTo(ValueType.BOOLEAN);
        assertThat(type(DbProduct.MYSQL, "tinyint", "text")).isEqualTo(ValueType.INTEGER);
        assertThat(type(DbProduct.MARIADB, "bit(1)", null)).isEqualTo(ValueType.BOOLEAN);
        assertThat(type(DbProduct.MARIADB, "bit(8)", null)).isEqualTo(ValueType.BINARY);
        assertThat(type(DbProduct.MYSQL, "int(10) unsigned", null)).isEqualTo(ValueType.INTEGER);
        assertThat(type(DbProduct.MYSQL, "timestamp", null)).isEqualTo(ValueType.DATETIME_TZ);
        assertThat(type(DbProduct.POSTGRESQL, "timestamp", null)).isEqualTo(ValueType.DATETIME);
        assertThat(type(DbProduct.POSTGRESQL, "timestamp(3) with time zone", null))
                .isEqualTo(ValueType.DATETIME_TZ);
        assertThat(type(DbProduct.POSTGRESQL, "timetz", null)).isEqualTo(ValueType.TIME_TZ);
        assertThat(type(DbProduct.POSTGRESQL, "character varying(20)", null)).isEqualTo(ValueType.STRING);
        assertThat(type(DbProduct.POSTGRESQL, "uuid", null)).isEqualTo(ValueType.OTHER);
        assertThat(type(null, "timestamp", null)).isEqualTo(ValueType.OTHER);
        assertThat(type(null, "varchar(10)", null)).isEqualTo(ValueType.STRING);
        assertThat(ColumnType.of("json", "text", null, null, DbProduct.POSTGRESQL)
                        .equalityUsable())
                .isFalse();
        assertThat(ColumnType.of("timestamp(3)", "datetime", null, null, DbProduct.POSTGRESQL)
                        .fractionDigits())
                .isEqualTo(3);
    }

    @Test
    void preprocessesTypeNames() {
        // 「(」から後ろを除く。整数の unsigned と、timestamp(n)・time(n) の後ろの時差の語だけ残す（BIZ-057）
        assertThat(ColumnType.base("decimal(10,2) unsigned")).isEqualTo("decimal");
        assertThat(type(DbProduct.MYSQL, "decimal(10,2) unsigned", null)).isEqualTo(ValueType.DECIMAL);
        assertThat(ColumnType.base("int(10) unsigned zerofill")).isEqualTo("int unsigned");
        assertThat(type(DbProduct.MYSQL, "int(10) unsigned zerofill", null)).isEqualTo(ValueType.INTEGER);
        assertThat(parse(DbProduct.MYSQL, "int(10) unsigned zerofill", "-1").error())
                .isEqualTo("OUT_OF_RANGE");
        assertThat(ColumnType.base("BIGINT(20)  UNSIGNED")).isEqualTo("bigint unsigned");
        assertThat(type(DbProduct.MARIADB, "bigint(20) unsigned", null)).isEqualTo(ValueType.BIG_INTEGER);
        assertThat(type(DbProduct.MYSQL, "tinyint(1) unsigned", "text")).isEqualTo(ValueType.BOOLEAN);
        assertThat(ColumnType.base("varchar(10) character set utf8mb4")).isEqualTo("varchar");
        assertThat(type(DbProduct.MYSQL, "varchar(10) character set utf8mb4", null))
                .isEqualTo(ValueType.STRING);
        assertThat(ColumnType.base("double(8,2) zerofill")).isEqualTo("double");
        assertThat(ColumnType.base("timestamp(3) with time zone")).isEqualTo("timestamp with time zone");
        assertThat(ColumnType.base("time(6) without time zone")).isEqualTo("time without time zone");
        assertThat(type(DbProduct.POSTGRESQL, "time(6) with time zone", null)).isEqualTo(ValueType.TIME_TZ);
        assertThat(type(DbProduct.POSTGRESQL, "time(6) without time zone", null))
                .isEqualTo(ValueType.TIME);
        assertThat(ColumnType.base("numeric(10,2) with time zone")).isEqualTo("numeric");
        assertThat(ColumnType.base("timestamp with time zone")).isEqualTo("timestamp with time zone");
        assertThat(ColumnType.base("int unsigned")).isEqualTo("int unsigned");
    }

    private static ValueCodec.Parsed parse(DbProduct product, String name, String text) {
        return ValueCodec.parse(ColumnType.of(name, "text", null, null, product), text);
    }

    @Test
    void integerRanges() {
        assertThat(parse(DbProduct.MYSQL, "tinyint unsigned", "255").ok()).isTrue();
        assertThat(parse(DbProduct.MYSQL, "tinyint unsigned", "256").error()).isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.MYSQL, "tinyint unsigned", "-1").error()).isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.MYSQL, "tinyint", "-128").ok()).isTrue();
        assertThat(parse(DbProduct.MYSQL, "tinyint", "-129").error()).isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.POSTGRESQL, "int4", "2147483648").error()).isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.POSTGRESQL, "int8", "9223372036854775807").ok())
                .isTrue();
        assertThat(parse(DbProduct.POSTGRESQL, "int8", "9223372036854775808").error())
                .isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.MYSQL, "bigint unsigned", "18446744073709551616")
                        .error())
                .isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.MYSQL, "int", "99999999999999999999").error())
                .isEqualTo("OUT_OF_RANGE");
        assertThat(parse(DbProduct.MYSQL, "int", "12.0").error()).isEqualTo("INVALID_VALUE");
        assertThat(parse(DbProduct.MYSQL, "int", "1a").error()).isEqualTo("INVALID_VALUE");
    }

    @Test
    void parsesOtherTypes() {
        assertThat(parse(DbProduct.MYSQL, "decimal(5,2)", "1e3").error()).isEqualTo("INVALID_VALUE");
        assertThat(parse(DbProduct.MYSQL, "decimal(5,2)", "1.").ok()).isTrue();
        assertThat(parse(DbProduct.MYSQL, "decimal(5,2)", ".5").ok()).isTrue();
        assertThat(parse(DbProduct.POSTGRESQL, "boolean", "TRUE").error()).isEqualTo("INVALID_VALUE");
        assertThat(parse(DbProduct.POSTGRESQL, "boolean", "true").value()).isEqualTo(true);
        assertThat(parse(DbProduct.POSTGRESQL, "timestamptz", "2026-01-01T09:00:00+09:00")
                        .value())
                .isEqualTo(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        assertThat(parse(DbProduct.POSTGRESQL, "timestamptz", "2026-01-01T09:00:00")
                        .value())
                .isEqualTo(OffsetDateTime.parse("2026-01-01T09:00:00Z"));
        assertThat(parse(DbProduct.POSTGRESQL, "date", "2026-02-30").error()).isEqualTo("INVALID_VALUE");
        assertThat(parse(DbProduct.POSTGRESQL, "timestamp", "2026-01-01T10:00").ok())
                .isTrue();
        assertThat(ValueCodec.format(
                        parse(DbProduct.POSTGRESQL, "timetz", "10:00:00+05:45").value()))
                .isEqualTo("10:00:00+05:45");
        assertThat(ValueCodec.format(
                        parse(DbProduct.POSTGRESQL, "timetz", "10:00").value()))
                .isEqualTo("10:00:00+00:00");
        assertThat(ValueCodec.fractionDigits(parse(DbProduct.POSTGRESQL, "timestamp", "2026-01-01T00:00:00.1230")
                        .value()))
                .isEqualTo(3);
        // BIZ-059 の AC の値。DATETIME は DB の値のまま出し、時間帯で変換しない。2026-03-08T02:30 は
        // 夏時間の切り替えで飛ばされる地域がある時刻で、その影響を受けないことも併せて確かめる。
        assertThat(ValueCodec.formatLocal(java.time.LocalDateTime.parse("2026-03-08T02:30:00.12"), 3))
                .isEqualTo("2026-03-08T02:30:00.120");
        assertThat(ValueCodec.formatLocal(java.time.LocalDateTime.parse("2026-03-08T02:30:00"), 0))
                .isEqualTo("2026-03-08T02:30:00");
    }
}
