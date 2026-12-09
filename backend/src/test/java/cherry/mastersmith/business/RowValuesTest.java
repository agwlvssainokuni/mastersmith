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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.targetdb.DbProduct;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

/** DSL の型で読めない値（BIZ-065）。 */
class RowValuesTest {

    private static ResultSet number(BigDecimal value) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getBigDecimal(1)).thenReturn(value);
        return rs;
    }

    private static ResultSet failing(String sqlState) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        SQLException e = new SQLException("bad", sqlState);
        when(rs.getBigDecimal(1)).thenThrow(e);
        when(rs.getBoolean(1)).thenThrow(e);
        return rs;
    }

    @Test
    void readsNumbers() throws SQLException {
        assertThat(RowValues.read(number(new BigDecimal("12")), 1, ValueType.INTEGER, DbProduct.POSTGRESQL))
                .isEqualTo("12");
        // 端数が 0 なら整数として読める
        assertThat(RowValues.read(number(new BigDecimal("12.00")), 1, ValueType.BIG_INTEGER, DbProduct.MYSQL))
                .isEqualTo("12");
        assertThat(RowValues.read(number(new BigDecimal("1.50")), 1, ValueType.DECIMAL, DbProduct.POSTGRESQL))
                .isEqualTo("1.50");
        assertThat(RowValues.read(number(null), 1, ValueType.INTEGER, DbProduct.POSTGRESQL))
                .isNull();
    }

    @Test
    void fractionIsUnreadableAsInteger() throws SQLException {
        // 1.5 を整数として 1 に切り捨てない
        ResultSet rs = number(new BigDecimal("1.5"));
        assertThatThrownBy(() -> RowValues.read(rs, 1, ValueType.INTEGER, DbProduct.POSTGRESQL))
                .isInstanceOf(RowValues.UnreadableValueException.class);
        ResultSet big = number(new BigDecimal("-0.1"));
        assertThatThrownBy(() -> RowValues.read(big, 1, ValueType.BIG_INTEGER, DbProduct.MARIADB))
                .isInstanceOf(RowValues.UnreadableValueException.class);
    }

    @Test
    void conversionFailureIsUnreadable() throws SQLException {
        // 値の変換の失敗（例: PostgreSQL の 22003）は 400 でなく読めない値（409）
        for (ValueType type : new ValueType[] {ValueType.INTEGER, ValueType.BIG_INTEGER, ValueType.DECIMAL}) {
            ResultSet rs = failing("22003");
            assertThatThrownBy(() -> RowValues.read(rs, 1, type, DbProduct.POSTGRESQL))
                    .isInstanceOf(RowValues.UnreadableValueException.class);
        }
        ResultSet bool = failing("22P02");
        assertThatThrownBy(() -> RowValues.read(bool, 1, ValueType.BOOLEAN, DbProduct.POSTGRESQL))
                .isInstanceOf(RowValues.UnreadableValueException.class);
        ResultSet runtime = mock(ResultSet.class);
        when(runtime.getBigDecimal(1)).thenThrow(new NumberFormatException());
        assertThatThrownBy(() -> RowValues.read(runtime, 1, ValueType.DECIMAL, DbProduct.MYSQL))
                .isInstanceOf(RowValues.UnreadableValueException.class);
    }

    @Test
    void connectionFailureIsRethrown() throws SQLException {
        ResultSet rs = failing("08006");
        assertThatThrownBy(() -> RowValues.read(rs, 1, ValueType.INTEGER, DbProduct.POSTGRESQL))
                .isInstanceOf(SQLException.class)
                .hasFieldOrPropertyWithValue("SQLState", "08006");
        ResultSet bool = failing("08003");
        assertThatThrownBy(() -> RowValues.read(bool, 1, ValueType.BOOLEAN, DbProduct.POSTGRESQL))
                .isInstanceOf(SQLException.class);
    }
}
