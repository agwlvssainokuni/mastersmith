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
package cherry.mastersmith.dslmanage;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dsl.DslSchemaValidator;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.support.TestDsl;
import cherry.mastersmith.targetdb.DbProduct;
import cherry.mastersmith.targetdb.SchemaSnapshot;
import cherry.mastersmith.targetdb.SchemaSnapshot.Column;
import cherry.mastersmith.targetdb.SchemaSnapshot.Table;
import cherry.mastersmith.targetdb.TargetDbException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class DslWarningsTest {

    static DslModel sample() {
        var result = new DslLoader(DslSchemaValidator.bundled())
                .load(TestDsl.sample().getBytes(StandardCharsets.UTF_8));
        return result.model();
    }

    static Column col(String name, String type, Long length, Long precision, Long scale, Long dtPrecision) {
        return new Column(name, type, type, length, precision, scale, dtPrecision, true, false, null);
    }

    @Test
    void reportsMissingTablesColumnsAndTypeDifferences() {
        Table dept = new Table(
                "dept_mst",
                false,
                null,
                List.of(
                        col("dept_code", "varchar", 10L, null, null, null),
                        col("dept_name", "varchar", 30L, null, null, null),
                        col("kind", "char", 1L, null, null, null)),
                List.of("dept_code"),
                List.of());
        Table emp = new Table(
                "emp_mst",
                false,
                null,
                List.of(
                        col("emp_no", "int", null, 10L, 0L, null),
                        col("dept_code", "varchar", 10L, null, null, null),
                        col("boss_dept", "varchar", 10L, null, null, null)),
                List.of("emp_no"),
                List.of());
        SchemaSnapshot snapshot = new SchemaSnapshot("sales", DbProduct.MYSQL, List.of(dept, emp));
        var ja = DslWarnings.compare(sample(), snapshot, DisplayLanguage.JA);
        assertThat(ja)
                .extracting(DslWarnings.Warning::kind, DslWarnings.Warning::path)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                                "TYPE_MISMATCH", "schemas.sales.tables.dept_mst.columns.dept_name"),
                        org.assertj.core.groups.Tuple.tuple(
                                "COLUMN_MISSING", "schemas.sales.tables.emp_mst.columns.joined_on"),
                        org.assertj.core.groups.Tuple.tuple("TABLE_MISSING", "schemas.sales.tables.emp_view"));
        assertThat(ja.get(0).message()).contains("DSL: VARCHAR(40)").contains("対象DB: varchar(30)");
        var en = DslWarnings.compare(sample(), snapshot, DisplayLanguage.EN);
        assertThat(en.get(1).message()).contains("does not exist in the table \"emp_mst\"");
        assertThat(en.get(2).message()).contains("The table \"emp_view\" does not exist");
    }

    @Test
    void reportsSchemaMismatch() {
        var w = DslWarnings.compare(
                sample(), new SchemaSnapshot("other", DbProduct.POSTGRESQL, List.of()), DisplayLanguage.EN);
        assertThat(w).hasSize(1);
        assertThat(w.get(0).kind()).isEqualTo("SCHEMA_MISMATCH");
        assertThat(DslWarnings.compare(
                                sample(),
                                new SchemaSnapshot("other", DbProduct.POSTGRESQL, List.of()),
                                DisplayLanguage.JA)
                        .get(0)
                        .message())
                .contains("照合できませんでした");
    }

    @Test
    void unavailableMessages() {
        for (DisplayLanguage lang : DisplayLanguage.values()) {
            assertThat(DslWarnings.unavailable(TargetDbException.Reason.UNCONFIGURED, lang)
                            .get(0)
                            .kind())
                    .isEqualTo("TARGET_UNCONFIGURED");
            assertThat(DslWarnings.unavailable(TargetDbException.Reason.TIMEOUT, lang)
                            .get(0)
                            .kind())
                    .isEqualTo("TARGET_UNAVAILABLE");
            assertThat(DslWarnings.unavailable(TargetDbException.Reason.CONNECTION_FAILED, lang)
                            .get(0)
                            .kind())
                    .isEqualTo("TARGET_UNAVAILABLE");
            for (TargetDbException.Reason reason : TargetDbException.Reason.values()) {
                assertThat(DslWarnings.unavailable(reason, lang))
                        .as(reason + "/" + lang)
                        .hasSize(1);
                assertThat(DslWarnings.unavailable(reason, lang).get(0).message())
                        .as(reason + "/" + lang)
                        .isNotBlank();
            }
        }
    }

    @Test
    void comparesTypes() {
        var unsigned = new DslModel.DbType("int unsigned", null, null, null, false);
        assertThat(DslWarnings.sameType(unsigned, col("x", "int", null, null, null, null)))
                .isTrue();
        var withParen = new DslModel.DbType("int(10) unsigned", null, null, null, false);
        assertThat(DslWarnings.sameType(withParen, col("x", "int", null, null, null, null)))
                .isTrue();
        var decimal = new DslModel.DbType("numeric", null, 10L, 2L, true);
        assertThat(DslWarnings.sameType(decimal, col("x", "numeric", null, 10L, 2L, null)))
                .isTrue();
        assertThat(DslWarnings.sameType(decimal, col("x", "numeric", null, 10L, 3L, null)))
                .isFalse();
        assertThat(DslWarnings.sameType(decimal, col("x", "numeric", null, 12L, 2L, null)))
                .isFalse();
        var ts = new DslModel.DbType("timestamp", null, 3L, null, true);
        assertThat(DslWarnings.sameType(ts, col("x", "timestamp", null, null, null, 3L)))
                .isTrue();
        assertThat(DslWarnings.sameType(ts, col("x", "text", null, null, null, 3L)))
                .isFalse();
        var text = new DslModel.DbType("text", null, null, null, true);
        assertThat(DslWarnings.sameType(text, col("x", "text", 4_294_967_295L, null, null, null)))
                .isTrue();
        assertThat(DslWarnings.describe("numeric", null, 10L, null)).isEqualTo("numeric(10)");
        assertThat(DslWarnings.describe("numeric", null, 10L, 2L)).isEqualTo("numeric(10,2)");
    }
}
