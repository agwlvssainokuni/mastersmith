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
package cherry.mastersmith.targetdb;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.dsl.DslLoadResult;
import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dsl.DslSchemaValidator;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dslmanage.DslGenerator;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.JdbcDatabaseContainer;

class SchemaSnapshotReaderIT {

    static final DslLoader LOADER = new DslLoader(DslSchemaValidator.bundled());

    private static DslModel generate(String type, JdbcDatabaseContainer<?> container, String schema) throws Exception {
        TargetConnections connections = new TargetConnections(
                TargetDbSettings.evaluate(TargetDbContainers.properties(type, container, schema)));
        try {
            SchemaSnapshot snapshot = new SchemaSnapshotReader(connections).read(TargetSchemaSource.Purpose.GENERATE);
            byte[] bytes = DslGenerator.generate(snapshot);
            DslLoadResult result = LOADER.load(bytes);
            assertThat(result.errors()).isEmpty();
            assertThat(DslLoader.hash(DslGenerator.generate(
                            new SchemaSnapshotReader(connections).read(TargetSchemaSource.Purpose.GENERATE))))
                    .isEqualTo(result.hash());
            return result.model();
        } finally {
            connections.destroy();
        }
    }

    @Test
    void generatesFromMysql() throws Exception {
        var mysql = TargetDbContainers.mysql();
        TargetDbContainers.execute(
                mysql,
                "CREATE DATABASE IF NOT EXISTS shop",
                "CREATE TABLE IF NOT EXISTS shop.dept (code VARCHAR(10) NOT NULL COMMENT '部署コード', note VARCHAR(300),"
                        + " PRIMARY KEY (code))",
                "CREATE TABLE IF NOT EXISTS shop.emp (no INT UNSIGNED NOT NULL, dept_code VARCHAR(10) NOT NULL,"
                        + " active TINYINT(1) NOT NULL DEFAULT 1, meta JSON, at DATETIME(3),"
                        + " PRIMARY KEY (no), FOREIGN KEY (dept_code) REFERENCES shop.dept (code))");
        DslModel model = generate("mysql", mysql, "shop");
        var dept = model.table("shop", "dept").orElseThrow().columns();
        assertThat(dept.get("code").label().ja()).isEqualTo("部署コード");
        assertThat(dept.get("code").search().operator()).isEqualTo("EQUALS");
        assertThat(dept.get("note").formPart()).isEqualTo("textarea");
        var emp = model.table("shop", "emp").orElseThrow().columns();
        assertThat(emp.get("no").dbType().name()).isEqualTo("int unsigned");
        assertThat(emp.get("dept_code").formPart()).isEqualTo("select");
        assertThat(emp.get("active").formPart()).isEqualTo("checkbox");
        assertThat(emp.get("active").validations()).isEmpty();
        assertThat(emp.get("meta").search().enabled()).isFalse();
        assertThat(emp.get("at").dbType().precision()).isEqualTo(3L);
        assertThat(model.menus()).hasSize(2);
    }

    @Test
    void generatesFromMariadb() throws Exception {
        var mariadb = TargetDbContainers.mariadb();
        TargetDbContainers.execute(
                mariadb,
                "CREATE DATABASE IF NOT EXISTS shop",
                "CREATE TABLE IF NOT EXISTS shop.t (id INT AUTO_INCREMENT PRIMARY KEY, flag BIT(1), flags BIT(8),"
                        + " u TINYINT(1) UNSIGNED, name VARCHAR(20) DEFAULT NULL)");
        DslModel model = generate("mariadb", mariadb, "shop");
        var t = model.table("shop", "t").orElseThrow().columns();
        assertThat(t.get("id").validations()).isEmpty();
        assertThat(t.get("flag").formPart()).isEqualTo("checkbox");
        assertThat(t.get("flags").search().enabled()).isFalse();
        assertThat(t.get("u").formPart()).isEqualTo("checkbox");
    }

    @Test
    void generatesFromPostgresql() throws Exception {
        var pg = TargetDbContainers.postgres();
        TargetDbContainers.execute(
                pg,
                "CREATE SCHEMA IF NOT EXISTS sales",
                "CREATE TABLE IF NOT EXISTS sales.dept (code varchar(10) PRIMARY KEY, name text NOT NULL)",
                "COMMENT ON COLUMN sales.dept.code IS '部署コード'",
                "CREATE TABLE IF NOT EXISTS sales.orders (id serial PRIMARY KEY, dept varchar(10) REFERENCES sales.dept(code),"
                        + " at timestamptz NOT NULL, at3 timestamp(3), price numeric(10,2), flag boolean, id2 uuid)",
                "CREATE OR REPLACE VIEW sales.v_orders AS SELECT id, price FROM sales.orders");
        DslModel model = generate("postgresql", pg, "sales");
        var dept = model.table("sales", "dept").orElseThrow();
        assertThat(dept.columns().get("code").label().ja()).isEqualTo("部署コード");
        var orders = model.table("sales", "orders").orElseThrow().columns();
        assertThat(orders.get("id").validations()).isEmpty();
        assertThat(orders.get("dept").formPart()).isEqualTo("select");
        assertThat(orders.get("at").dbType().name()).isEqualTo("timestamptz");
        assertThat(orders.get("at").dbType().precision()).isNull();
        assertThat(orders.get("at").validations())
                .extracting(DslModel.Validation::type)
                .containsExactly("required");
        assertThat(orders.get("at3").dbType().precision()).isEqualTo(3L);
        assertThat(orders.get("price").dbType().precision()).isEqualTo(10L);
        assertThat(orders.get("flag").formPart()).isEqualTo("checkbox");
        assertThat(orders.get("id2").search().enabled()).isFalse();
        assertThat(model.table("sales", "v_orders").orElseThrow().view()).isTrue();
    }

    /** 読み取りだけの利用者（SELECT だけ）でも主キー・外部キーを読める（見本の対象DB の作り方と同じ）。 */
    @Test
    void readsKeysAsSelectOnlyUser() throws Exception {
        var pg = TargetDbContainers.postgres();
        TargetDbContainers.execute(
                pg,
                "CREATE SCHEMA IF NOT EXISTS ro",
                "CREATE TABLE IF NOT EXISTS ro.dept (code varchar(10) PRIMARY KEY)",
                "CREATE TABLE IF NOT EXISTS ro.emp (id serial, sub int, dept varchar(10) REFERENCES ro.dept(code),"
                        + " PRIMARY KEY (sub, id))",
                "DO $$ BEGIN IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'ro_reader') THEN"
                        + " CREATE ROLE ro_reader LOGIN PASSWORD 'ro-pass'; END IF; END $$",
                "GRANT USAGE ON SCHEMA ro TO ro_reader",
                "GRANT SELECT ON ALL TABLES IN SCHEMA ro TO ro_reader");
        TargetDbProperties owner = TargetDbContainers.properties("postgresql", pg, "ro");
        TargetDbProperties reader = new TargetDbProperties(
                owner.type(),
                owner.host(),
                owner.port(),
                owner.database(),
                owner.schema(),
                "ro_reader",
                "ro-pass",
                null,
                null,
                null,
                null,
                owner.write());
        TargetConnections connections = new TargetConnections(TargetDbSettings.evaluate(reader));
        try {
            SchemaSnapshot snapshot = new SchemaSnapshotReader(connections).read(TargetSchemaSource.Purpose.GENERATE);
            var emp = snapshot.tables().stream()
                    .filter(t -> t.name().equals("emp"))
                    .findFirst()
                    .orElseThrow();
            assertThat(emp.primaryKey()).containsExactly("sub", "id");
            assertThat(emp.foreignKeys()).hasSize(1);
        } finally {
            connections.destroy();
        }
    }

    @Test
    void unreachableIsConnectionFailed() {
        TargetDbProperties p = new TargetDbProperties(
                "postgresql", "127.0.0.1", "1", "app", "s", "u", "p", "500ms", null, null, null, null);
        TargetConnections connections = new TargetConnections(TargetDbSettings.evaluate(p));
        try {
            new SchemaSnapshotReader(connections).read(TargetSchemaSource.Purpose.COMPARE);
            org.junit.jupiter.api.Assertions.fail("expected failure");
        } catch (TargetDbException e) {
            assertThat(e.reason()).isEqualTo(TargetDbException.Reason.CONNECTION_FAILED);
        } finally {
            connections.destroy();
        }
    }
}
