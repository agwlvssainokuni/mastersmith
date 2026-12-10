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

import cherry.mastersmith.dsl.DslLoadResult;
import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dsl.DslSchemaValidator;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.targetdb.DbProduct;
import cherry.mastersmith.targetdb.SchemaSnapshot;
import cherry.mastersmith.targetdb.SchemaSnapshot.Column;
import cherry.mastersmith.targetdb.SchemaSnapshot.ForeignKey;
import cherry.mastersmith.targetdb.SchemaSnapshot.Table;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class DslGeneratorTest {

    static final DslLoader LOADER = new DslLoader(DslSchemaValidator.bundled());

    static Column col(
            String name,
            String type,
            String columnType,
            Long length,
            Long precision,
            boolean nullable,
            boolean hasDefault,
            String comment) {
        return new Column(name, type, columnType, length, precision, null, null, nullable, hasDefault, comment);
    }

    static SchemaSnapshot shop() {
        Table dept = new Table(
                "dept",
                false,
                null,
                List.of(
                        col("code", "varchar", "varchar(10)", 10L, null, false, false, "部署コード"),
                        col("note", "varchar", "varchar(300)", 300L, null, true, false, null)),
                List.of("code"),
                List.of());
        Table emp = new Table(
                "emp",
                false,
                null,
                List.of(
                        col("no", "int", "int(10) unsigned", null, 10L, false, false, null),
                        col("dept_code", "varchar", "varchar(10)", 10L, null, false, false, null),
                        col("active", "tinyint", "tinyint(1)", null, 3L, false, true, null),
                        col("meta", "json", "json", 4294967295L, null, true, false, null)),
                List.of("no"),
                List.of(new ForeignKey(List.of("dept_code"), "dept", List.of("code"))));
        return new SchemaSnapshot("shop", DbProduct.MYSQL, List.of(emp, dept));
    }

    @Test
    void generatesDefaultDslFromMysqlSchema() {
        byte[] bytes = DslGenerator.generate(shop());
        String text = new String(bytes, StandardCharsets.UTF_8);
        assertThat(text).startsWith("# generated from the target database schema by MasterSmith\nversion: 2\n");
        DslLoadResult result = LOADER.load(bytes);
        assertThat(result.errors()).isEmpty();
        DslModel model = result.model();
        assertThat(model.schema().name()).isEqualTo("shop");
        assertThat(model.schema().label().ja()).isEqualTo("shop");
        assertThat(model.menus()).extracting(m -> m.table().name()).containsExactly("dept", "emp");
        ColumnDef code = model.table("shop", "dept").orElseThrow().columns().get("code");
        assertThat(code.label().ja()).isEqualTo("部署コード");
        assertThat(code.label().en()).isEqualTo("code");
        assertThat(code.formPart()).isEqualTo("text");
        assertThat(code.search().operator()).isEqualTo("EQUALS");
        assertThat(code.list().order()).isEqualTo(1);
        assertThat(code.list().defaultSort()).isEqualTo("ASC");
        assertThat(code.validations()).extracting(DslModel.Validation::type).containsExactly("required", "maxLength");
        ColumnDef note = model.table("shop", "dept").orElseThrow().columns().get("note");
        assertThat(note.formPart()).isEqualTo("textarea");
        assertThat(note.list().visible()).isFalse();
        assertThat(note.list().order()).isNull();
        assertThat(note.validations()).extracting(DslModel.Validation::type).containsExactly("maxLength");
        var emp = model.table("shop", "emp").orElseThrow().columns();
        assertThat(emp.get("no").dbType().name()).isEqualTo("int unsigned");
        assertThat(emp.get("no").search().operator()).isEqualTo("EQUALS");
        assertThat(emp.get("no").list().format()).isEqualTo("NUMBER_GROUPED");
        assertThat(emp.get("dept_code").formPart()).isEqualTo("select");
        assertThat(emp.get("dept_code").search().operator()).isEqualTo("CHOICE");
        assertThat(emp.get("dept_code").list().order()).isEqualTo(2);
        assertThat(emp.get("dept_code").options().source()).isEqualTo("REFERENCE");
        assertThat(emp.get("dept_code").options().labelColumn()).isEqualTo("code");
        assertThat(emp.get("active").formPart()).isEqualTo("checkbox");
        assertThat(emp.get("active").list().order()).isEqualTo(3);
        assertThat(emp.get("active").validations()).isEmpty();
        assertThat(emp.get("meta").search().enabled()).isFalse();
        assertThat(emp.get("meta").detailVisible()).isFalse();
        assertThat(emp.get("meta").dbType().length()).isNull();
        assertThat(model.table("shop", "emp").orElseThrow().foreignKeys()).hasSize(1);
        assertThat(DslLoader.hash(DslGenerator.generate(shop()))).isEqualTo(DslLoader.hash(bytes));
    }

    @Test
    void sortsTablesCaseInsensitivelyThenByCodePoint() {
        Column c = col("id", "int", "int", null, 10L, false, false, null);
        SchemaSnapshot s = new SchemaSnapshot(
                "x",
                DbProduct.MYSQL,
                List.of(
                        new Table("b", false, null, List.of(c), List.of(), List.of()),
                        new Table("A", false, null, List.of(c), List.of(), List.of()),
                        new Table("a", false, null, List.of(c), List.of(), List.of())));
        DslModel model = loadWithoutErrors(DslGenerator.generate(s));
        assertThat(model.schema().tables().keySet()).containsExactly("A", "a", "b");
    }

    /** 生成した DSL を読み込み、誤りが無いことを確かめてからモデルを返す。 */
    private static DslModel loadWithoutErrors(byte[] bytes) {
        DslLoadResult result = LOADER.load(bytes);
        assertThat(result.errors()).isEmpty();
        return result.model();
    }

    @Test
    void cleansComments() {
        assertThat(DslGenerator.cleanComment("部署\u0007コード")).isEqualTo("部署コード");
        assertThat(DslGenerator.cleanComment("  ")).isNull();
        assertThat(DslGenerator.cleanComment("x".repeat(5000))).hasSize(4096);
        Column c = col("id", "int", "int", null, 10L, false, false, "1行目\n2行目");
        SchemaSnapshot s = new SchemaSnapshot(
                "x", DbProduct.MYSQL, List.of(new Table("t", false, "テーブル\r\n説明", List.of(c), List.of(), List.of())));
        byte[] bytes = DslGenerator.generate(s);
        DslModel model = loadWithoutErrors(bytes);
        assertThat(model.schema().tables().get("t").columns().get("id").label().ja())
                .isEqualTo("1行目\n2行目");
        assertThat(model.schema().tables().get("t").label().ja()).isEqualTo("テーブル\r\n説明".replace("\r", ""));
    }

    @Test
    void datetimePrecisionOnlyWhenDifferentFromDefault() {
        Column dt3 = new Column("a", "datetime", "datetime(3)", null, null, null, 3L, true, false, null);
        Column dt0 = new Column("b", "datetime", "datetime", null, null, null, 0L, true, false, null);
        assertThat(DslGenerator.precision(dt3, DslGenerator.Category.DATETIME, DbProduct.MYSQL))
                .isEqualTo(3L);
        assertThat(DslGenerator.precision(dt0, DslGenerator.Category.DATETIME, DbProduct.MYSQL))
                .isNull();
        Column tz = new Column("c", "timestamptz", null, null, null, null, 6L, true, false, null);
        assertThat(DslGenerator.precision(tz, DslGenerator.Category.DATETIME, DbProduct.POSTGRESQL))
                .isNull();
    }
}
