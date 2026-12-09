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

import cherry.mastersmith.targetdb.SchemaSnapshot.Column;
import cherry.mastersmith.targetdb.SchemaSnapshot.ForeignKey;
import cherry.mastersmith.targetdb.SchemaSnapshot.Table;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 対象DB の設定のスキーマを読んで写しを作る（DSL の生成・照合が使う）。 */
public class SchemaSnapshotReader implements TargetSchemaSource {

    private static final Logger log = LoggerFactory.getLogger(SchemaSnapshotReader.class);

    private final TargetConnections connections;

    public SchemaSnapshotReader(TargetConnections connections) {
        this.connections = connections;
    }

    @Override
    public SchemaSnapshot read(Purpose purpose) throws TargetDbException {
        TargetDbSettings settings = connections.settings();
        if (!settings.usable()) {
            throw new TargetDbException(TargetDbException.Reason.UNCONFIGURED);
        }
        TargetDbSettings.Purpose p =
                purpose == Purpose.GENERATE ? TargetDbSettings.Purpose.GENERATE : TargetDbSettings.Purpose.COMPARE;
        int timeout = (int) Math.max(1, settings.timeout(p).getSeconds());
        Connection c;
        try {
            c = connections.borrowRead(p);
        } catch (SQLException | RuntimeException e) {
            warn(p, "BORROW", e);
            throw new TargetDbException(TargetDbException.Reason.CONNECTION_FAILED);
        }
        try (c) {
            return settings.product() == DbProduct.POSTGRESQL
                    ? readPostgres(c, settings.schema(), timeout)
                    : readMysql(c, settings.schema(), settings.product(), timeout);
        } catch (SQLException | RuntimeException e) {
            boolean timedOut = TargetDbErrors.isTimeout(e);
            if (timedOut || TargetDbErrors.isDisconnect(e)) {
                connections.evict(c);
            }
            warn(p, timedOut ? "TIMEOUT" : "ERROR", e);
            throw new TargetDbException(
                    timedOut ? TargetDbException.Reason.TIMEOUT : TargetDbException.Reason.CONNECTION_FAILED);
        }
    }

    private static void warn(TargetDbSettings.Purpose purpose, String reason, Throwable e) {
        SQLException s = TargetDbErrors.sqlException(e);
        log.atWarn()
                .setMessage("対象DB のスキーマを読めませんでした")
                .addKeyValue("purpose", purpose.name())
                .addKeyValue("reason", reason)
                .addKeyValue("sqlState", s == null ? null : s.getSQLState())
                .addKeyValue("vendorCode", s == null ? null : s.getErrorCode())
                .addKeyValue("exceptionClass", e.getClass().getName())
                .log();
    }

    private interface RowHandler {
        void handle(ResultSet rs) throws SQLException;
    }

    private static void query(Connection c, String sql, int timeout, RowHandler handler, Object... params)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(timeout);
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    handler.handle(rs);
                }
            }
        }
    }

    private static Long longOrNull(ResultSet rs, String column) throws SQLException {
        long v = rs.getLong(column);
        return rs.wasNull() ? null : v;
    }

    private record TableInfo(
            boolean view, String comment, List<Column> columns, List<String> pk, Map<String, List<String[]>> fks) {}

    private static SchemaSnapshot assemble(String schema, DbProduct product, Map<String, TableInfo> tables) {
        List<Table> list = new ArrayList<>();
        for (var e : tables.entrySet()) {
            TableInfo t = e.getValue();
            List<ForeignKey> fks = new ArrayList<>();
            for (var fk : t.fks().entrySet()) {
                List<String> cols = new ArrayList<>();
                List<String> refCols = new ArrayList<>();
                String refTable = null;
                for (String[] pair : fk.getValue()) {
                    cols.add(pair[0]);
                    refTable = pair[1];
                    refCols.add(pair[2]);
                }
                fks.add(new ForeignKey(cols, refTable, refCols));
            }
            list.add(new Table(e.getKey(), t.view(), t.comment(), t.columns(), t.pk(), fks));
        }
        return new SchemaSnapshot(schema, product, list);
    }

    private static SchemaSnapshot readMysql(Connection c, String schema, DbProduct product, int timeout)
            throws SQLException {
        Map<String, TableInfo> tables = new LinkedHashMap<>();
        query(
                c,
                "SELECT TABLE_NAME, TABLE_TYPE, TABLE_COMMENT FROM information_schema.TABLES WHERE TABLE_SCHEMA = ?"
                        + " ORDER BY TABLE_NAME",
                timeout,
                rs -> {
                    boolean view = "VIEW".equalsIgnoreCase(rs.getString("TABLE_TYPE"));
                    String comment = view ? null : emptyToNull(rs.getString("TABLE_COMMENT"));
                    tables.put(
                            rs.getString("TABLE_NAME"),
                            new TableInfo(view, comment, new ArrayList<>(), new ArrayList<>(), new LinkedHashMap<>()));
                },
                schema);
        query(
                c,
                "SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, COLUMN_TYPE, CHARACTER_MAXIMUM_LENGTH, NUMERIC_PRECISION,"
                        + " NUMERIC_SCALE, DATETIME_PRECISION, IS_NULLABLE, COLUMN_DEFAULT, EXTRA, COLUMN_COMMENT"
                        + " FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ? ORDER BY TABLE_NAME, ORDINAL_POSITION",
                timeout,
                rs -> {
                    TableInfo t = tables.get(rs.getString("TABLE_NAME"));
                    if (t == null) {
                        return;
                    }
                    String extra = rs.getString("EXTRA") == null
                            ? ""
                            : rs.getString("EXTRA").toLowerCase(Locale.ROOT);
                    String def = rs.getString("COLUMN_DEFAULT");
                    boolean hasDefault = (def != null && !(product == DbProduct.MARIADB && "NULL".equals(def)))
                            || extra.contains("auto_increment")
                            || extra.contains("generated");
                    t.columns()
                            .add(new Column(
                                    rs.getString("COLUMN_NAME"),
                                    rs.getString("DATA_TYPE"),
                                    rs.getString("COLUMN_TYPE"),
                                    longOrNull(rs, "CHARACTER_MAXIMUM_LENGTH"),
                                    longOrNull(rs, "NUMERIC_PRECISION"),
                                    longOrNull(rs, "NUMERIC_SCALE"),
                                    longOrNull(rs, "DATETIME_PRECISION"),
                                    "YES".equalsIgnoreCase(rs.getString("IS_NULLABLE")),
                                    hasDefault,
                                    emptyToNull(rs.getString("COLUMN_COMMENT"))));
                },
                schema);
        query(
                c,
                "SELECT TABLE_NAME, COLUMN_NAME FROM information_schema.KEY_COLUMN_USAGE WHERE TABLE_SCHEMA = ?"
                        + " AND CONSTRAINT_NAME = 'PRIMARY' ORDER BY TABLE_NAME, ORDINAL_POSITION",
                timeout,
                rs -> {
                    TableInfo t = tables.get(rs.getString("TABLE_NAME"));
                    if (t != null) {
                        t.pk().add(rs.getString("COLUMN_NAME"));
                    }
                },
                schema);
        query(
                c,
                "SELECT TABLE_NAME, CONSTRAINT_NAME, COLUMN_NAME, REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME"
                        + " FROM information_schema.KEY_COLUMN_USAGE WHERE TABLE_SCHEMA = ? AND REFERENCED_TABLE_NAME IS NOT NULL"
                        + " AND REFERENCED_TABLE_SCHEMA = ? ORDER BY TABLE_NAME, CONSTRAINT_NAME, ORDINAL_POSITION",
                timeout,
                rs -> {
                    TableInfo t = tables.get(rs.getString("TABLE_NAME"));
                    if (t != null) {
                        t.fks()
                                .computeIfAbsent(rs.getString("CONSTRAINT_NAME"), k -> new ArrayList<>())
                                .add(new String[] {
                                    rs.getString("COLUMN_NAME"),
                                    rs.getString("REFERENCED_TABLE_NAME"),
                                    rs.getString("REFERENCED_COLUMN_NAME")
                                });
                    }
                },
                schema,
                schema);
        return assemble(schema, product, tables);
    }

    private static SchemaSnapshot readPostgres(Connection c, String schema, int timeout) throws SQLException {
        Map<String, TableInfo> tables = new LinkedHashMap<>();
        query(
                c,
                "SELECT cl.relname, cl.relkind, obj_description(cl.oid, 'pg_class') AS comment FROM pg_class cl"
                        + " JOIN pg_namespace n ON n.oid = cl.relnamespace WHERE n.nspname = ? AND cl.relkind IN ('r', 'p', 'v')"
                        + " ORDER BY cl.relname",
                timeout,
                rs -> tables.put(
                        rs.getString("relname"),
                        new TableInfo(
                                "v".equals(rs.getString("relkind")),
                                emptyToNull(rs.getString("comment")),
                                new ArrayList<>(),
                                new ArrayList<>(),
                                new LinkedHashMap<>())),
                schema);
        query(
                c,
                "SELECT c.table_name, c.column_name, c.udt_name, c.data_type, c.character_maximum_length,"
                        + " c.numeric_precision, c.numeric_scale, c.datetime_precision, c.is_nullable, c.column_default,"
                        + " c.is_identity, c.is_generated, col_description(cl.oid, c.ordinal_position::int) AS comment"
                        + " FROM information_schema.columns c JOIN pg_namespace n ON n.nspname = c.table_schema"
                        + " JOIN pg_class cl ON cl.relnamespace = n.oid AND cl.relname = c.table_name"
                        + " WHERE c.table_schema = ? ORDER BY c.table_name, c.ordinal_position",
                timeout,
                rs -> {
                    TableInfo t = tables.get(rs.getString("table_name"));
                    if (t == null) {
                        return;
                    }
                    String udt = rs.getString("udt_name");
                    Long length = longOrNull(rs, "character_maximum_length");
                    Long precision = longOrNull(rs, "numeric_precision");
                    if ("bit".equals(udt) || "varbit".equals(udt)) {
                        precision = length;
                        length = null;
                    }
                    boolean hasDefault = rs.getString("column_default") != null
                            || "YES".equalsIgnoreCase(rs.getString("is_identity"))
                            || !"NEVER".equalsIgnoreCase(String.valueOf(rs.getString("is_generated")));
                    t.columns()
                            .add(new Column(
                                    rs.getString("column_name"),
                                    udt,
                                    null,
                                    length,
                                    precision,
                                    longOrNull(rs, "numeric_scale"),
                                    longOrNull(rs, "datetime_precision"),
                                    "YES".equalsIgnoreCase(rs.getString("is_nullable")),
                                    hasDefault,
                                    emptyToNull(rs.getString("comment"))));
                },
                schema);
        query(
                c,
                // information_schema.table_constraints は SELECT だけの利用者に制約を見せないため、カタログから読む
                "SELECT cl.relname AS table_name, a.attname AS column_name FROM pg_constraint con"
                        + " JOIN pg_class cl ON cl.oid = con.conrelid JOIN pg_namespace n ON n.oid = cl.relnamespace"
                        + " CROSS JOIN LATERAL unnest(con.conkey) WITH ORDINALITY AS k(att, ord)"
                        + " JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.att"
                        + " WHERE con.contype = 'p' AND n.nspname = ?"
                        + " ORDER BY cl.relname, k.ord",
                timeout,
                rs -> {
                    TableInfo t = tables.get(rs.getString("table_name"));
                    if (t != null) {
                        t.pk().add(rs.getString("column_name"));
                    }
                },
                schema);
        query(
                c,
                "SELECT con.conname, src.relname AS table_name, a.attname AS column_name, ref.relname AS ref_table,"
                        + " ra.attname AS ref_column, k.ord FROM pg_constraint con"
                        + " JOIN pg_class src ON src.oid = con.conrelid JOIN pg_namespace n ON n.oid = src.relnamespace"
                        + " JOIN pg_class ref ON ref.oid = con.confrelid JOIN pg_namespace rn ON rn.oid = ref.relnamespace"
                        + " CROSS JOIN LATERAL unnest(con.conkey, con.confkey) WITH ORDINALITY AS k(src_att, ref_att, ord)"
                        + " JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.src_att"
                        + " JOIN pg_attribute ra ON ra.attrelid = con.confrelid AND ra.attnum = k.ref_att"
                        + " WHERE con.contype = 'f' AND n.nspname = ? AND rn.nspname = ?"
                        + " ORDER BY src.relname, con.conname, k.ord",
                timeout,
                rs -> {
                    TableInfo t = tables.get(rs.getString("table_name"));
                    if (t != null) {
                        t.fks()
                                .computeIfAbsent(rs.getString("conname"), k -> new ArrayList<>())
                                .add(new String[] {
                                    rs.getString("column_name"), rs.getString("ref_table"), rs.getString("ref_column")
                                });
                    }
                },
                schema,
                schema);
        return assemble(schema, DbProduct.POSTGRESQL, tables);
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
