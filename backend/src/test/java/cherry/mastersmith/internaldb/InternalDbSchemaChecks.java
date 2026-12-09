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
package cherry.mastersmith.internaldb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import cherry.mastersmith.common.persistence.DbFailures;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 内部DB のスキーマの確かめ（Hibernate の {@code validate} の代わり。IDB-002・IDB-004・IDB-027）。
 *
 * <p>空の内部DB に移行を当てた後のカタログ（H2 の {@code INFORMATION_SCHEMA}、PostgreSQL の {@code pg_constraint}・{@code pg_indexes}）
 * と JDBC のメタデータを読み、09-internal-db.md の 3 節の表・列・名前付きの制約と索引と照らす。H2 と PostgreSQL の両方で同じ確かめを流す。
 */
abstract class InternalDbSchemaChecks {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DataSource dataSource;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    InternalDbKind kind;

    // ---- 期待（09-internal-db.md の 3 節） ----

    /** 列の期待（型・NULL の可否・既定値・採番・生成列）。 */
    record Col(String name, String type, boolean nullable, String defaultValue, boolean identity, boolean generated) {}

    private static Col nn(String name, String type) {
        return new Col(name, type, false, null, false, false);
    }

    private static Col nul(String name, String type) {
        return new Col(name, type, true, null, false, false);
    }

    private static Col def(String name, String type, String defaultValue) {
        return new Col(name, type, false, defaultValue, false, false);
    }

    private static Col id(String name) {
        return new Col(name, "BIGINT", false, null, true, false);
    }

    private static final String TS = "TS";

    static final Map<String, List<Col>> TABLES = new LinkedHashMap<>();

    static {
        TABLES.put(
                "users",
                List.of(
                        id("user_id"),
                        nn("email", "VARCHAR(254)"),
                        nn("password_hash", "VARCHAR(100)"),
                        nn("admin_flag", "BOOLEAN"),
                        nn("created_at", TS),
                        def("language", "VARCHAR(2)", "'ja'"),
                        def("theme", "VARCHAR(6)", "'system'"),
                        def("font_size", "VARCHAR(2)", "'md'"),
                        nn("display_name", "VARCHAR(508)"),
                        def("suspended", "BOOLEAN", "false"),
                        nul("display_time_zone", "VARCHAR(64)")));
        TABLES.put(
                "login_attempt_states",
                List.of(nn("subject_id", "BIGINT"), nn("consecutive_failures", "INTEGER"), nul("locked_until", TS)));
        TABLES.put(
                "refresh_tokens",
                List.of(
                        id("token_id"),
                        nn("user_id", "BIGINT"),
                        nn("token_hash", "BINARY(32)"),
                        nn("issued_at", TS),
                        nn("expires_at", TS),
                        nul("revoked_at", TS)));
        TABLES.put(
                "audit_events",
                List.of(
                        id("audit_event_id"),
                        nn("occurred_at", TS),
                        nn("event_type", "VARCHAR(32)"),
                        nn("result", "VARCHAR(16)"),
                        nul("entered_email", "VARCHAR(508)"),
                        nul("failure_reason", "VARCHAR(32)"),
                        nn("source_ip", "VARCHAR(45)"),
                        nul("user_agent", "VARCHAR(1024)"),
                        nul("request_path", "VARCHAR(1024)"),
                        nul("trace_id", "VARCHAR(64)"),
                        nul("actor_user_id", "BIGINT"),
                        nul("dsl_hash", "VARCHAR(64)"),
                        nul("dsl_source", "VARCHAR(16)"),
                        nul("rejection_kind", "VARCHAR(32)"),
                        nul("target_user_id", "BIGINT"),
                        nul("target_invitation_id", "BIGINT"),
                        nul("target_role_id", "BIGINT"),
                        nul("target_group_id", "BIGINT"),
                        nul("detail", "VARCHAR(16384)"),
                        nul("target_schema", "VARCHAR(255)"),
                        nul("target_table", "VARCHAR(255)"),
                        nul("work_role_id", "BIGINT")));
        TABLES.put(
                "dsl_previews",
                List.of(
                        nn("preview_slot", "INTEGER"),
                        nn("preview_id", "UUID"),
                        nn("yaml_bytes", "BLOB"),
                        nn("dsl_hash", "VARCHAR(64)"),
                        nn("source", "VARCHAR(16)"),
                        nn("placed_by_user_id", "BIGINT"),
                        nn("placed_at", TS)));
        TABLES.put(
                "dsl_applied_revisions",
                List.of(
                        id("sequence_no"),
                        nn("revision_id", "UUID"),
                        nn("yaml_bytes", "BLOB"),
                        nn("dsl_hash", "VARCHAR(64)"),
                        nn("source", "VARCHAR(16)"),
                        nn("applied_by_user_id", "BIGINT"),
                        nn("applied_at", TS)));
        TABLES.put(
                "invitations",
                List.of(
                        id("invitation_id"),
                        nn("email", "VARCHAR(254)"),
                        nn("language", "VARCHAR(2)"),
                        nn("token_hash", "BINARY(32)"),
                        nn("invited_by_user_id", "BIGINT"),
                        nn("invited_at", TS),
                        nn("expires_at", TS),
                        nn("send_result", "VARCHAR(8)"),
                        nn("state", "VARCHAR(16)"),
                        nul("ended_at", TS),
                        nul("completed_user_id", "BIGINT"),
                        new Col("pending_email", "VARCHAR(254)", true, null, false, true)));
        TABLES.put(
                "groups",
                List.of(
                        id("group_id"),
                        nn("name", "VARCHAR(128)"),
                        nn("name_key", "VARCHAR(256)"),
                        nn("created_at", TS),
                        nn("updated_at", TS)));
        TABLES.put("group_members", List.of(nn("group_id", "BIGINT"), nn("user_id", "BIGINT"), nn("added_at", TS)));
        TABLES.put(
                "roles",
                List.of(
                        id("role_id"),
                        nn("name", "VARCHAR(128)"),
                        nn("name_key", "VARCHAR(256)"),
                        nn("created_at", TS),
                        nn("updated_at", TS)));
        TABLES.put(
                "permission_settings",
                List.of(
                        nn("role_id", "BIGINT"),
                        nn("schema_name", "VARCHAR(256)"),
                        def("table_name", "VARCHAR(256)", "''"),
                        def("column_name", "VARCHAR(256)", "''"),
                        nul("main_permission", "VARCHAR(8)"),
                        nul("create_permission", "BOOLEAN"),
                        nul("delete_permission", "BOOLEAN"),
                        nn("updated_at", TS)));
        TABLES.put(
                "user_role_assignments",
                List.of(nn("role_id", "BIGINT"), nn("user_id", "BIGINT"), nn("assigned_at", TS)));
        TABLES.put(
                "group_role_assignments",
                List.of(nn("role_id", "BIGINT"), nn("group_id", "BIGINT"), nn("assigned_at", TS)));
        TABLES.put(
                "work_role_selections",
                List.of(nn("user_id", "BIGINT"), nn("role_id", "BIGINT"), nn("updated_at", TS)));
    }

    /** 名前付きの主キー・一意・外部キー・検査の制約（名前 → 種類と表）。 */
    static final Map<String, String> NAMED_CONSTRAINTS = new TreeMap<>(Map.ofEntries(
            Map.entry("uk_users_email", "U users"),
            Map.entry("ck_login_attempt_states_failures", "C login_attempt_states"),
            Map.entry("uk_refresh_tokens_token_hash", "U refresh_tokens"),
            Map.entry("fk_refresh_tokens_user", "F refresh_tokens"),
            Map.entry("ck_dsl_previews_slot", "C dsl_previews"),
            Map.entry("ck_dsl_previews_source", "C dsl_previews"),
            Map.entry("uk_dsl_previews_preview_id", "U dsl_previews"),
            Map.entry("ck_dsl_applied_revisions_source", "C dsl_applied_revisions"),
            Map.entry("uk_dsl_applied_revisions_revision_id", "U dsl_applied_revisions"),
            Map.entry("uk_invitations_token_hash", "U invitations"),
            Map.entry("uk_invitations_pending_email", "U invitations"),
            Map.entry("ck_invitations_state", "C invitations"),
            Map.entry("ck_invitations_send_result", "C invitations"),
            Map.entry("fk_invitations_invited_by", "F invitations"),
            Map.entry("fk_invitations_completed_user", "F invitations"),
            Map.entry("uk_groups_name_key", "U groups"),
            Map.entry("pk_group_members", "P group_members"),
            Map.entry("fk_group_members_group", "F group_members"),
            Map.entry("fk_group_members_user", "F group_members"),
            Map.entry("uk_roles_name_key", "U roles"),
            Map.entry("pk_permission_settings", "P permission_settings"),
            Map.entry("ck_permission_settings_any", "C permission_settings"),
            Map.entry("ck_permission_settings_level", "C permission_settings"),
            Map.entry("ck_permission_settings_column_aux", "C permission_settings"),
            Map.entry("ck_permission_settings_main", "C permission_settings"),
            Map.entry("fk_permission_settings_role", "F permission_settings"),
            Map.entry("pk_user_role_assignments", "P user_role_assignments"),
            Map.entry("fk_user_role_assignments_role", "F user_role_assignments"),
            Map.entry("fk_user_role_assignments_user", "F user_role_assignments"),
            Map.entry("pk_group_role_assignments", "P group_role_assignments"),
            Map.entry("fk_group_role_assignments_role", "F group_role_assignments"),
            Map.entry("fk_group_role_assignments_group", "F group_role_assignments"),
            Map.entry("pk_work_role_selections", "P work_role_selections"),
            Map.entry("fk_work_role_selections_user", "F work_role_selections")));

    /** 名前付きの索引（名前 → 表）。 */
    static final Map<String, String> NAMED_INDEXES = new TreeMap<>(Map.of(
            "ix_refresh_tokens_expires_at", "refresh_tokens",
            "ix_refresh_tokens_user_id", "refresh_tokens",
            "ix_audit_events_occurred_at", "audit_events",
            "ix_group_members_user_id", "group_members",
            "ix_user_role_assignments_user_id", "user_role_assignments",
            "ix_group_role_assignments_group_id", "group_role_assignments"));

    /** 外部キー（名前 → 子の列 → 親の表(列)）と、H2 で ON DELETE RESTRICT を付けたか（IDB-023）。 */
    static final Map<String, String> FOREIGN_KEYS = new TreeMap<>(Map.ofEntries(
            Map.entry("fk_refresh_tokens_user", "refresh_tokens.user_id -> users.user_id"),
            Map.entry("fk_invitations_invited_by", "invitations.invited_by_user_id -> users.user_id"),
            Map.entry("fk_invitations_completed_user", "invitations.completed_user_id -> users.user_id"),
            Map.entry("fk_group_members_group", "group_members.group_id -> groups.group_id RESTRICT"),
            Map.entry("fk_group_members_user", "group_members.user_id -> users.user_id"),
            Map.entry("fk_permission_settings_role", "permission_settings.role_id -> roles.role_id RESTRICT"),
            Map.entry("fk_user_role_assignments_role", "user_role_assignments.role_id -> roles.role_id RESTRICT"),
            Map.entry("fk_user_role_assignments_user", "user_role_assignments.user_id -> users.user_id RESTRICT"),
            Map.entry("fk_group_role_assignments_role", "group_role_assignments.role_id -> roles.role_id RESTRICT"),
            Map.entry("fk_group_role_assignments_group", "group_role_assignments.group_id -> groups.group_id RESTRICT"),
            Map.entry("fk_work_role_selections_user", "work_role_selections.user_id -> users.user_id RESTRICT")));

    static final List<String> MIGRATION_DESCRIPTIONS = List.of(
            "u1 baseline",
            "u2 user account",
            "u2 authentication",
            "u4 audit event",
            "u4 dsl management",
            "u4 dsl audit columns",
            "u2 user preferences",
            "u3 invitation",
            "u1 user suspension",
            "u3 group",
            "u4 role",
            "u4 role assignment",
            "u2 business data audit columns",
            "u2 display time zone");

    // ---- カタログの読み取り ----

    private boolean postgres() {
        return kind == InternalDbKind.POSTGRESQL;
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    /** 名前付きでない主キーを除いた、主キー・一意・外部キー・検査の制約（名前 → 種類と表）。 */
    private Map<String, String> catalogConstraints() {
        String sql = postgres()
                ? "SELECT c.conname AS name, UPPER(c.contype::text) AS type, t.relname AS table_name"
                        + " FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid"
                        + " JOIN pg_namespace n ON n.oid = t.relnamespace"
                        + " WHERE n.nspname = current_schema() AND c.contype IN ('p', 'u', 'f', 'c')"
                : "SELECT CONSTRAINT_NAME AS name, LEFT(CONSTRAINT_TYPE, 1) AS type, TABLE_NAME AS table_name"
                        + " FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = 'PUBLIC'";
        Map<String, String> result = new TreeMap<>();
        jdbc.sql(sql).query(rs -> {
            String table = lower(rs.getString("table_name"));
            if (!table.equals("flyway_schema_history")) {
                result.put(lower(rs.getString("name")), rs.getString("type") + " " + table);
            }
        });
        return result;
    }

    private Map<String, String> catalogIndexes() {
        String sql = postgres()
                ? "SELECT indexname AS name, tablename AS table_name FROM pg_indexes WHERE schemaname = current_schema()"
                : "SELECT INDEX_NAME AS name, TABLE_NAME AS table_name FROM INFORMATION_SCHEMA.INDEXES"
                        + " WHERE TABLE_SCHEMA = 'PUBLIC'";
        Map<String, String> result = new TreeMap<>();
        jdbc.sql(sql).query(rs -> {
            result.put(lower(rs.getString("name")), lower(rs.getString("table_name")));
        });
        return result;
    }

    private <T> T withMetaData(MetaDataReader<T> reader) throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            return reader.read(c.getMetaData());
        }
    }

    @FunctionalInterface
    private interface MetaDataReader<T> {
        T read(DatabaseMetaData meta) throws SQLException;
    }

    private String catalogName(String name) {
        return postgres() ? name : name.toUpperCase(Locale.ROOT);
    }

    private String schemaName() {
        return postgres() ? "public" : "PUBLIC";
    }

    /** 列の型を、期待の書き方（H2 の移行の書き方）にそろえる。 */
    private static String typeOf(String typeName, int size) {
        String t = typeName.toLowerCase(Locale.ROOT);
        return switch (t) {
            case "bigint", "int8", "bigserial" -> "BIGINT";
            case "integer", "int4", "int" -> "INTEGER";
            case "boolean", "bool" -> "BOOLEAN";
            case "uuid" -> "UUID";
            case "timestamp with time zone", "timestamptz" -> TS;
            case "character varying", "varchar" -> "VARCHAR(" + size + ")";
            case "binary" -> "BINARY(" + size + ")";
            case "binary large object", "blob" -> "BLOB";
            case "bytea" -> "BYTEA";
            default -> t;
        };
    }

    /** 期待の型を、PostgreSQL の対応（IDB-024）に読み替える。 */
    private String expectedType(String type) {
        if (postgres() && (type.equals("BINARY(32)") || type.equals("BLOB"))) {
            return "BYTEA";
        }
        return type;
    }

    /** 既定値の表記をそろえる（PostgreSQL の型の注記 {@code ::…} を除き、小文字にする）。 */
    private static String normalizeDefault(String value) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        int cast = v.indexOf("::");
        if (cast >= 0) {
            v = v.substring(0, cast);
        }
        return v.toLowerCase(Locale.ROOT);
    }

    // ---- 確かめ ----

    /** AC-IDB-027-1: 14 の表と Flyway の履歴の表がある。 */
    @Test
    void hasExactlyTheFourteenTables() throws SQLException {
        List<String> tables = withMetaData(meta -> {
            List<String> list = new ArrayList<>();
            String[] types = postgres() ? new String[] {"TABLE"} : new String[] {"BASE TABLE"};
            try (ResultSet rs = meta.getTables(null, schemaName(), "%", types)) {
                while (rs.next()) {
                    list.add(lower(rs.getString("TABLE_NAME")));
                }
            }
            return list;
        });
        List<String> expected = new ArrayList<>(TABLES.keySet());
        expected.add("flyway_schema_history");
        assertThat(tables).containsExactlyInAnyOrderElementsOf(expected);
    }

    /** 3節: 列の名前と物理の順・型・NULL の可否・既定値・採番・生成列。 */
    @Test
    void columnsMatchTheSpecification() throws SQLException {
        for (var entry : TABLES.entrySet()) {
            String table = entry.getKey();
            List<Col> actual = withMetaData(meta -> {
                List<Col> list = new ArrayList<>();
                try (ResultSet rs = meta.getColumns(null, schemaName(), catalogName(table), "%")) {
                    while (rs.next()) {
                        boolean identity = "YES".equals(rs.getString("IS_AUTOINCREMENT"));
                        boolean generated = "YES".equals(rs.getString("IS_GENERATEDCOLUMN"));
                        String defaultValue =
                                identity || generated ? null : normalizeDefault(rs.getString("COLUMN_DEF"));
                        list.add(new Col(
                                lower(rs.getString("COLUMN_NAME")),
                                typeOf(rs.getString("TYPE_NAME"), rs.getInt("COLUMN_SIZE")),
                                rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable,
                                defaultValue,
                                identity,
                                generated));
                    }
                }
                return list;
            });
            List<Col> expected = entry.getValue().stream()
                    .map(c -> new Col(
                            c.name(),
                            expectedType(c.type()),
                            c.nullable(),
                            normalizeDefault(c.defaultValue()),
                            c.identity(),
                            c.generated()))
                    .toList();
            assertThat(actual).as(table).containsExactlyElementsOf(expected);
        }
    }

    /** AC-IDB-004-1: 名前付きの制約がすべて同じ名前で、ほかに名前付きの一意・外部キー・検査の制約が無い。 */
    @Test
    void namedConstraintsMatch() {
        Map<String, String> actual = catalogConstraints();
        Map<String, String> named = new TreeMap<>();
        int primaryKeys = 0;
        for (var e : actual.entrySet()) {
            if (e.getValue().startsWith("P ")) {
                primaryKeys++;
                if (!e.getKey().startsWith("pk_")) {
                    // 名前の無い主キー（DB が自動で付けた名前）は比べない
                    continue;
                }
            }
            named.put(e.getKey(), e.getValue());
        }
        assertThat(named).isEqualTo(NAMED_CONSTRAINTS);
        assertThat(primaryKeys).as("すべての表に主キーがある").isEqualTo(TABLES.size());
    }

    /** AC-IDB-004-1: 名前付きの索引がすべて同じ名前で、ほかに ix_ の索引が無い。 */
    @Test
    void namedIndexesMatch() {
        Map<String, String> ix = new TreeMap<>();
        catalogIndexes().forEach((name, table) -> {
            if (name.startsWith("ix_")) {
                ix.put(name, table);
            }
        });
        assertThat(ix).isEqualTo(NAMED_INDEXES);
    }

    /** IDB-023・IDB-025: 外部キーの子と親、削除の指定（PostgreSQL は指定なし）。 */
    @Test
    void foreignKeysMatch() throws SQLException {
        Map<String, String> actual = withMetaData(meta -> {
            Map<String, String> map = new TreeMap<>();
            for (String table : TABLES.keySet()) {
                try (ResultSet rs = meta.getImportedKeys(null, schemaName(), catalogName(table))) {
                    while (rs.next()) {
                        int deleteRule = rs.getShort("DELETE_RULE");
                        map.put(
                                lower(rs.getString("FK_NAME")),
                                table + "." + lower(rs.getString("FKCOLUMN_NAME")) + " -> "
                                        + lower(rs.getString("PKTABLE_NAME")) + "."
                                        + lower(rs.getString("PKCOLUMN_NAME"))
                                        + (deleteRule == DatabaseMetaData.importedKeyRestrict ? " RESTRICT" : "")
                                        + (deleteRule == DatabaseMetaData.importedKeyCascade
                                                        || deleteRule == DatabaseMetaData.importedKeySetNull
                                                        || deleteRule == DatabaseMetaData.importedKeySetDefault
                                                ? " UNEXPECTED_RULE"
                                                : ""));
                    }
                }
            }
            return map;
        });
        Map<String, String> expected = new TreeMap<>();
        FOREIGN_KEYS.forEach((name, value) -> expected.put(name, postgres() ? value.replace(" RESTRICT", "") : value));
        if (postgres()) {
            assertThat(actual).isEqualTo(expected);
        } else {
            // H2 は削除の指定なしも RESTRICT と同じ扱いで返すことがあるため、RESTRICT を付けたものだけを確かめる
            assertThat(actual.keySet()).isEqualTo(expected.keySet());
            expected.forEach((name, value) -> {
                if (value.endsWith(" RESTRICT")) {
                    assertThat(actual.get(name)).as(name).isEqualTo(value);
                } else {
                    assertThat(actual.get(name)).as(name).startsWith(value);
                }
            });
        }
    }

    /** AC-IDB-003-3・AC-IDB-027-1: 版 1〜14 が成功で入り、説明が一致する（履歴の表は Flyway が引用符つきの小文字で作る）。 */
    @Test
    void flywayHistoryMatches() {
        List<String> descriptions = jdbc.sql("SELECT \"description\" FROM \"flyway_schema_history\""
                        + " WHERE \"success\" AND \"version\" IS NOT NULL ORDER BY \"installed_rank\"")
                .query(String.class)
                .list();
        assertThat(descriptions).containsExactlyElementsOf(MIGRATION_DESCRIPTIONS);
        List<String> versions = jdbc.sql("SELECT \"version\" FROM \"flyway_schema_history\""
                        + " WHERE \"version\" IS NOT NULL ORDER BY \"installed_rank\"")
                .query(String.class)
                .list();
        assertThat(versions).containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14");
    }

    /** AC-IDB-010-1: ダミーの8行。 */
    @Test
    void dummyLoginAttemptRows() {
        List<Long> ids = jdbc.sql("SELECT subject_id FROM login_attempt_states"
                        + " WHERE subject_id < 0 AND consecutive_failures = 0 AND locked_until IS NULL"
                        + " ORDER BY subject_id DESC")
                .query(Long.class)
                .list();
        assertThat(ids).containsExactly(-1L, -2L, -3L, -4L, -5L, -6L, -7L, -8L);
    }

    // ---- 制約の違反（巻き戻すトランザクションの中で行う） ----

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

    /** 巻き戻すトランザクションの中で準備をし、最後の文の失敗を返す。 */
    private Throwable failureOf(Consumer<JdbcClient> setup, String sql, Object... params) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Throwable[] failure = new Throwable[1];
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            setup.accept(jdbc);
            failure[0] = catchThrowable(() -> jdbc.sql(sql).params(params).update());
        });
        assertThat(failure[0]).as(sql).isNotNull();
        return failure[0];
    }

    private static void noSetup(JdbcClient client) {}

    private static long user(JdbcClient client, String email) {
        client.sql("INSERT INTO users (email, password_hash, admin_flag, created_at, display_name)"
                        + " VALUES (?, 'x', FALSE, ?, ?)")
                .params(email, NOW, email)
                .update();
        return client.sql("SELECT user_id FROM users WHERE email = ?")
                .param(email)
                .query(Long.class)
                .single();
    }

    private static String sqlState(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    private static String messages(Throwable failure) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = failure; t != null; t = t.getCause()) {
            sb.append(t.getMessage()).append('\n');
        }
        return sb.toString().toUpperCase(Locale.ROOT);
    }

    /** 検査の違反（H2 は 23513、PostgreSQL は 23514）で、違反の文に制約の名前（大文字にして比べる）がある。 */
    private static void assertCheckViolation(Throwable failure, String constraint) {
        assertThat(sqlState(failure)).as(constraint).isIn("23513", "23514");
        assertThat(messages(failure)).as(constraint).contains(constraint.toUpperCase(Locale.ROOT));
    }

    /** AC-IDB-009-1・AC-IDB-009-3: メールアドレスの一意と既定値。 */
    @Test
    void usersUniqueEmailAndDefaults() {
        Throwable failure = failureOf(
                c -> {
                    long userId = user(c, "schema-a@example.com");
                    Map<String, Object> row = c.sql(
                                    "SELECT language, theme, font_size, suspended, display_time_zone FROM users"
                                            + " WHERE user_id = ?")
                            .param(userId)
                            .query()
                            .singleRow();
                    Map<String, Object> lowerKeys = new TreeMap<>();
                    row.forEach((k, v) -> lowerKeys.put(lower(k), v));
                    assertThat(lowerKeys.get("language")).isEqualTo("ja");
                    assertThat(lowerKeys.get("theme")).isEqualTo("system");
                    assertThat(lowerKeys.get("font_size")).isEqualTo("md");
                    assertThat(lowerKeys.get("suspended")).isEqualTo(false);
                    assertThat(lowerKeys.get("display_time_zone")).isNull();
                },
                "INSERT INTO users (email, password_hash, admin_flag, created_at, display_name)"
                        + " VALUES ('schema-a@example.com', 'x', FALSE, ?, 'a')",
                NOW);
        assertThat(sqlState(failure)).isEqualTo("23505");
        assertThat(DbFailures.isUniqueViolationOf(failure, "uk_users_email")).isTrue();
    }

    /** AC-IDB-010-2: 連続失敗の回数は 0 以上。 */
    @Test
    void loginAttemptFailuresCheck() {
        assertCheckViolation(
                failureOf(
                        InternalDbSchemaChecks::noSetup,
                        "UPDATE login_attempt_states SET consecutive_failures = -1 WHERE subject_id = -1"),
                "ck_login_attempt_states_failures");
    }

    /** AC-IDB-013-1・AC-IDB-013-2: プレビューの枠と出どころ。 */
    @Test
    void dslPreviewChecks() {
        String insert = "INSERT INTO dsl_previews (preview_slot, preview_id, yaml_bytes, dsl_hash, source,"
                + " placed_by_user_id, placed_at) VALUES (?, ?, ?, 'h', ?, 1, ?)";
        assertCheckViolation(
                failureOf(InternalDbSchemaChecks::noSetup, insert, 2, UUID.randomUUID(), new byte[] {1}, "PASTE", NOW),
                "ck_dsl_previews_slot");
        assertCheckViolation(
                failureOf(InternalDbSchemaChecks::noSetup, insert, 1, UUID.randomUUID(), new byte[] {1}, "OTHER", NOW),
                "ck_dsl_previews_source");
        assertCheckViolation(
                failureOf(
                        InternalDbSchemaChecks::noSetup,
                        "INSERT INTO dsl_applied_revisions (revision_id, yaml_bytes, dsl_hash, source,"
                                + " applied_by_user_id, applied_at) VALUES (?, ?, 'h', 'OTHER', 1, ?)",
                        UUID.randomUUID(),
                        new byte[] {1},
                        NOW),
                "ck_dsl_applied_revisions_source");
    }

    private static final String INVITE = "INSERT INTO invitations (email, language, token_hash, invited_by_user_id,"
            + " invited_at, expires_at, send_result, state) VALUES (?, 'ja', ?, ?, ?, ?, 'SENT', ?)";

    private static byte[] hash(int seed) {
        byte[] bytes = new byte[32];
        bytes[0] = (byte) seed;
        bytes[1] = (byte) (seed >> 8);
        return bytes;
    }

    /** AC-IDB-015-1〜3: 招待中の宛先の一意（生成列）と状態の検査。 */
    @Test
    void invitationPendingEmailUniqueness() {
        Throwable failure = failureOf(
                c -> {
                    long by = user(c, "schema-inviter@example.com");
                    c.sql(INVITE)
                            .params("c@example.com", hash(1), by, NOW, NOW, "CANCELLED")
                            .update();
                    c.sql(INVITE)
                            .params("c@example.com", hash(2), by, NOW, NOW, "CANCELLED")
                            .update();
                    // 終わった招待が2行あっても、招待中を1行足せる（AC-IDB-015-2）
                    c.sql(INVITE)
                            .params("c@example.com", hash(3), by, NOW, NOW, "PENDING")
                            .update();
                    c.sql(INVITE)
                            .params("d@example.com", hash(4), by, NOW, NOW, "PENDING")
                            .update();
                    // 招待中から終わった状態にすると生成列は NULL になる（AC-IDB-015-3）
                    c.sql("UPDATE invitations SET state = 'COMPLETED' WHERE email = 'd@example.com'")
                            .update();
                    assertThat(c.sql("SELECT pending_email FROM invitations WHERE email = 'd@example.com'")
                                    .query(String.class)
                                    .optional())
                            .isEmpty();
                    assertThat(c.sql("SELECT pending_email FROM invitations WHERE email = 'c@example.com'"
                                            + " AND state = 'PENDING'")
                                    .query(String.class)
                                    .single())
                            .isEqualTo("c@example.com");
                },
                "INSERT INTO invitations (email, language, token_hash, invited_by_user_id, invited_at, expires_at,"
                        + " send_result, state) SELECT 'c@example.com', 'ja', ?, invited_by_user_id, ?, ?, 'SENT',"
                        + " 'PENDING' FROM invitations WHERE email = 'c@example.com' AND state = 'PENDING'",
                hash(5),
                NOW,
                NOW);
        assertThat(sqlState(failure)).isEqualTo("23505");
        assertThat(DbFailures.isUniqueViolationOf(failure, "uk_invitations_pending_email"))
                .isTrue();
        assertCheckViolation(
                failureOf(
                        c -> user(c, "schema-inviter2@example.com"),
                        "INSERT INTO invitations (email, language, token_hash, invited_by_user_id, invited_at,"
                                + " expires_at, send_result, state) SELECT 'e@example.com', 'ja', ?, user_id, ?, ?,"
                                + " 'SENT', 'EXPIRED' FROM users WHERE email = 'schema-inviter2@example.com'",
                        hash(6),
                        NOW,
                        NOW),
                "ck_invitations_state");
    }

    /** AC-IDB-019-1〜4: 権限の設定の検査。 */
    @Test
    void permissionSettingChecks() {
        Consumer<JdbcClient> role = c -> c.sql("INSERT INTO roles (name, name_key, created_at, updated_at)"
                        + " VALUES ('schema-role', 'schema-role', ?, ?)")
                .params(NOW, NOW)
                .update();
        String insert = "INSERT INTO permission_settings (role_id, schema_name, table_name, column_name,"
                + " main_permission, create_permission, delete_permission, updated_at)"
                + " SELECT role_id, 's', CAST(? AS VARCHAR(256)), CAST(? AS VARCHAR(256)), CAST(? AS VARCHAR(8)),"
                + " CAST(? AS BOOLEAN), CAST(NULL AS BOOLEAN), ? FROM roles WHERE name_key = 'schema-role'";
        assertCheckViolation(failureOf(role, insert, "t", "", null, null, NOW), "ck_permission_settings_any");
        assertCheckViolation(failureOf(role, insert, "", "c", "READ", null, NOW), "ck_permission_settings_level");
        assertCheckViolation(failureOf(role, insert, "t", "c", null, true, NOW), "ck_permission_settings_column_aux");
        assertCheckViolation(failureOf(role, insert, "t", "", "WRITE", null, NOW), "ck_permission_settings_main");
    }

    /** AC-IDB-023-1・AC-IDB-023-2: 参照の残る親の行は消せず、違反の文に外部キーの名前がある。 */
    @Test
    void foreignKeysRejectDeletingReferencedParents() {
        Throwable group = failureOf(
                c -> {
                    long userId = user(c, "schema-member@example.com");
                    c.sql("INSERT INTO groups (name, name_key, created_at, updated_at)"
                                    + " VALUES ('schema-group', 'schema-group', ?, ?)")
                            .params(NOW, NOW)
                            .update();
                    c.sql("INSERT INTO group_members (group_id, user_id, added_at)"
                                    + " SELECT group_id, ?, ? FROM groups WHERE name_key = 'schema-group'")
                            .params(userId, NOW)
                            .update();
                },
                "DELETE FROM groups WHERE name_key = 'schema-group'");
        assertThat(sqlState(group)).isEqualTo("23503");
        assertThat(DbFailures.isForeignKeyViolationOf(group, "fk_group_members_group"))
                .isTrue();

        Throwable role = failureOf(
                c -> {
                    long userId = user(c, "schema-assignee@example.com");
                    c.sql("INSERT INTO roles (name, name_key, created_at, updated_at)"
                                    + " VALUES ('schema-role2', 'schema-role2', ?, ?)")
                            .params(NOW, NOW)
                            .update();
                    c.sql("INSERT INTO user_role_assignments (role_id, user_id, assigned_at)"
                                    + " SELECT role_id, ?, ? FROM roles WHERE name_key = 'schema-role2'")
                            .params(userId, NOW)
                            .update();
                },
                "DELETE FROM roles WHERE name_key = 'schema-role2'");
        assertThat(sqlState(role)).isEqualTo("23503");
        assertThat(DbFailures.isForeignKeyViolationOf(role, "fk_user_role_assignments_role"))
                .isTrue();
    }
}
