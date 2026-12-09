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

import cherry.mastersmith.business.TableContext.Column;
import cherry.mastersmith.business.TableContext.SearchField;
import cherry.mastersmith.business.value.ColumnType;
import cherry.mastersmith.business.value.ValueCodec;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.TableDef;
import cherry.mastersmith.permission.Effective;
import cherry.mastersmith.permission.Target;
import cherry.mastersmith.targetdb.TargetConnections;
import cherry.mastersmith.targetdb.TargetDbErrors;
import cherry.mastersmith.targetdb.TargetDbSettings;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** 他テーブル参照（REFERENCE・LOOKUP。9節）。参照先の材料は参照元の権限の写しから作る。 */
@Service
public class ReferenceService implements BusinessReadService.ReferenceDefinitions {

    private static final Logger log = LoggerFactory.getLogger(ReferenceService.class);

    static final int OPTION_LIMIT = 200;
    static final int PICKER_PAGE = 20;
    static final int LABEL_TRUNCATE = 100;

    /** 参照先の状態。 */
    public enum Status {
        AVAILABLE,
        NO_PERMISSION,
        TOO_MANY
    }

    /**
     * 参照先の材料（BIZ-068 の 2 まで）。status が NO_PERMISSION なら table などは null のことがある。label は DSL に
     * ラベルのカラムが無ければ（LOOKUP で任意）null。
     */
    record RefTarget(
            String kind,
            Status status,
            TableContext table,
            Column value,
            Column label,
            List<SearchField> search,
            List<Column> list) {

        boolean labelReadable() {
            return label != null && label.valueReadable();
        }
    }

    /** 読んだ1行。 */
    record RefRow(String value, String label, List<String> cells) {}

    private final TableContexts contexts;
    private final TargetConnections connections;
    private final TargetDbSettings settings;

    public ReferenceService(TableContexts contexts, TargetConnections connections, TargetDbSettings settings) {
        this.contexts = contexts;
        this.connections = connections;
        this.settings = settings;
    }

    static boolean isReference(Column c) {
        var o = c.def().options();
        return o != null && ("REFERENCE".equals(o.source()) || "LOOKUP".equals(o.source()));
    }

    private static RefTarget denied(String kind) {
        return new RefTarget(kind, Status.NO_PERMISSION, null, null, null, List.of(), List.of());
    }

    /** 参照先の材料と、権限による状態（BIZ-068 の 2・BIZ-070）。 */
    RefTarget resolve(TableContext ctx, Column source) {
        DslModel.Options o = source.def().options();
        String kind = o.source();
        TableDef def = ctx.model().schemas().get(ctx.schemaName()).tables().get(o.table());
        if (def == null) {
            return denied(kind);
        }
        Effective eff = ctx.snapshot().effective(Target.table(ctx.schemaName(), def.name()));
        if (!eff.visible()) {
            return denied(kind);
        }
        TableContext ref =
                new TableContext(ctx.snapshot(), ctx.schemaName(), def, eff, ctx.product(), ctx.writeConfigured());
        Column value = ref.readable().get(o.valueColumn());
        if (value == null || !value.valueReadable()) {
            return denied(kind);
        }
        // LOOKUP の labelColumn は任意（DSL-014・DSL-052）。書かれていなければラベルは無し（null）とし、
        // 権限は値のカラムなどで決める。書かれていて読めなければ NO_PERMISSION（BIZ-068 の 2）
        Column label = null;
        if (o.labelColumn() != null) {
            label = ref.readable().get(o.labelColumn());
            if (label == null) {
                return denied(kind);
            }
        }
        List<SearchField> search = new ArrayList<>();
        List<Column> list = new ArrayList<>();
        if ("LOOKUP".equals(kind)) {
            for (DslModel.LookupSearch s :
                    o.lookupSearch() == null ? List.<DslModel.LookupSearch>of() : o.lookupSearch()) {
                Column c = ref.readable().get(s.column());
                if (c == null || !c.valueReadable()) {
                    continue;
                }
                if ("EQUALS".equals(s.operator()) && c.type().equalityUsable()) {
                    search.add(new SearchField(c, "EQUALS", List.of()));
                } else if ("CONTAINS".equals(s.operator()) && c.type().valueType() == ValueType.STRING) {
                    search.add(new SearchField(c, "CONTAINS", List.of()));
                }
            }
            List<DslModel.LookupList> sorted = new ArrayList<>(o.lookupList() == null ? List.of() : o.lookupList());
            sorted.sort(Comparator.comparingLong(DslModel.LookupList::order));
            for (DslModel.LookupList l : sorted) {
                Column c = ref.readable().get(l.column());
                if (c == null) {
                    return denied(kind);
                }
                list.add(c);
            }
            if (search.isEmpty()) {
                return denied(kind);
            }
        }
        return new RefTarget(kind, Status.AVAILABLE, ref, value, label, search, list);
    }

    // ---- 読み取り ----

    private void warn(String reason, Throwable e, boolean budgetExceeded) {
        SQLException s = e == null ? null : TargetDbErrors.sqlException(e);
        log.atWarn()
                .setMessage("対象DB の参照先の読み取りに失敗しました")
                .addKeyValue("purpose", "REFERENCE")
                .addKeyValue("reason", reason)
                .addKeyValue("sqlState", s == null ? null : s.getSQLState())
                .addKeyValue("vendorCode", s == null ? null : s.getErrorCode())
                .addKeyValue("exceptionClass", e == null ? null : e.getClass().getName())
                .addKeyValue("budgetExceeded", budgetExceeded)
                .log();
    }

    /** 読み取りの失敗を写す（締め切り超えは時間切れ）。 */
    private RuntimeException failure(Throwable e, Connection c, boolean definitionChanged) {
        if (e instanceof ApiException api) {
            return api;
        }
        if (e instanceof ReadBudget.Exceeded) {
            warn("TIMEOUT", null, true);
            return BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_TIMEOUT);
        }
        return TargetDbFailures.read("REFERENCE", e, c, connections, definitionChanged);
    }

    /** 1回の要求で借りる読み取りの接続（初めて要るときに借りる）。 */
    private final class Session implements AutoCloseable {
        private Connection connection;
        private ReadBudget budget;

        Connection connection() throws SQLException {
            if (connection == null) {
                if (!settings.usable()) {
                    throw TargetDbFailures.unconfigured("REFERENCE");
                }
                budget = new ReadBudget(
                        settings.referenceReadTotal(), settings.timeout(TargetDbSettings.Purpose.REFERENCE));
                connection = connections.borrowRead(TargetDbSettings.Purpose.REFERENCE);
            }
            return connection;
        }

        int timeout() {
            return budget.nextTimeoutSeconds();
        }

        @Override
        public void close() {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException | RuntimeException e) {
                    // 返せなくても応答は変えない
                }
            }
        }
    }

    /** 固定の並び（ラベル → 値 → 参照先の主キー。NULL は最後。文字は先頭 100 文字）。 */
    private static List<String> fixedOrder(SqlDialect d, RefTarget t) {
        List<String> terms = new ArrayList<>();
        Set<String> used = new HashSet<>();
        if (t.labelReadable() && t.label().type().valueType() != ValueType.OTHER) {
            terms.add(d.orderTerm(null, t.label().name(), t.label().type().valueType(), false));
            used.add(t.label().name());
        }
        if (used.add(t.value().name()) && t.value().type().valueType() != ValueType.OTHER) {
            terms.add(d.orderTerm(null, t.value().name(), t.value().type().valueType(), false));
        }
        for (String pk : t.table().table().primaryKey()) {
            ColumnType type = t.table().typeOf(pk);
            if (used.add(pk) && type.valueType() != ValueType.OTHER && type.valueType() != ValueType.BINARY) {
                terms.add(d.orderTerm(null, pk, type.valueType(), false));
            }
        }
        return terms;
    }

    /** 参照先の行を読む。conditions は WHERE に足す条件、params はその値。 */
    private List<RefRow> read(
            Session session,
            RefTarget t,
            List<String> conditions,
            List<Object[]> params,
            boolean withCells,
            int limit,
            long offset)
            throws SQLException {
        SqlDialect d = new SqlDialect(settings.product());
        ValueType vt = t.value().type().valueType();
        List<String> selects = new ArrayList<>();
        selects.add(d.selectExpr(null, t.value().name(), vt));
        boolean label = t.labelReadable();
        if (label) {
            selects.add(d.selectExpr(null, t.label().name(), t.label().type().valueType()));
        }
        List<Column> cells = withCells ? t.list() : List.of();
        for (Column c : cells) {
            selects.add(
                    c.valueReadable() ? d.selectExpr(null, c.name(), c.type().valueType()) : "NULL");
        }
        List<String> where = new ArrayList<>();
        where.add(d.quote(t.value().name()) + " IS NOT NULL");
        if (vt == ValueType.STRING || vt == ValueType.OTHER) {
            where.add("CHAR_LENGTH(" + d.selectExpr(null, t.value().name(), vt) + ") <= 10000");
        }
        where.addAll(conditions);
        List<String> order = fixedOrder(d, t);
        String sql = "SELECT " + String.join(", ", selects) + " FROM "
                + d.table(t.table().schemaName(), t.table().table().name()) + " WHERE " + String.join(" AND ", where)
                + (order.isEmpty() ? "" : " ORDER BY " + String.join(", ", order)) + " LIMIT ?"
                + (offset > 0 ? " OFFSET ?" : "");
        Connection c = session.connection();
        List<RefRow> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(session.timeout());
            ps.setMaxRows(limit);
            int i = 1;
            for (Object[] p : params) {
                d.bind(ps, i++, (ValueType) p[0], p[1]);
            }
            ps.setLong(i++, limit);
            if (offset > 0) {
                ps.setLong(i, offset);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int col = 1;
                    String value = RowValues.read(rs, col++, t.value().type(), settings.product());
                    String labelText = null;
                    if (label) {
                        labelText = truncate(RowValues.read(rs, col++, t.label().type(), settings.product()));
                    }
                    List<String> cellValues = new ArrayList<>();
                    for (Column cell : cells) {
                        String v =
                                cell.valueReadable() ? RowValues.read(rs, col, cell.type(), settings.product()) : null;
                        col++;
                        cellValues.add(truncate(v));
                    }
                    rows.add(new RefRow(value, labelText, cellValues));
                }
            }
        }
        return rows;
    }

    private static String truncate(String value) {
        return RowValues.truncate(value, LABEL_TRUNCATE, new boolean[1]);
    }

    /** REFERENCE の選択肢（201 行まで読み、同じ値の2行目以降を落とす）。201 行目があれば null。 */
    private List<RefRow> options(Session session, RefTarget t) throws SQLException {
        List<RefRow> rows = read(session, t, List.of(), List.of(), false, OPTION_LIMIT + 1, 0);
        if (rows.size() > OPTION_LIMIT) {
            return null;
        }
        Set<Object> seen = new HashSet<>();
        List<RefRow> unique = new ArrayList<>();
        for (RefRow row : rows) {
            if (seen.add(TypedValues.key(t.value().type(), row.value()))) {
                unique.add(row);
            }
        }
        return unique;
    }

    // ---- 定義の参照の項目（BIZ-068） ----

    private static Map<String, Object> column(Column c) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("column", c.name());
        map.put("displayName", DefinitionViews.label(c.def().label()));
        return map;
    }

    @Override
    public Function<Column, Object> forDefinition(TableContext ctx, String purpose) {
        Map<String, Object> result = new HashMap<>();
        Map<List<String>, List<RefRow>> cache = new HashMap<>();
        try (Session session = new Session()) {
            for (Column c : ctx.readable().values()) {
                if (!isReference(c)) {
                    continue;
                }
                String kind = c.def().options().source();
                boolean editable = "CREATE".equals(purpose) ? c.editableOnCreate() : ctx.editableOnUpdate(c);
                RefTarget t = editable ? resolve(ctx, c) : denied(kind);
                Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("kind", kind);
                if (t.status() != Status.AVAILABLE) {
                    ref.put("status", Status.NO_PERMISSION.name());
                    result.put(c.name(), ref);
                    continue;
                }
                if ("REFERENCE".equals(kind)) {
                    List<String> cacheKey = Arrays.asList(
                            t.table().table().name(),
                            t.value().name(),
                            t.label() == null ? null : t.label().name());
                    List<RefRow> rows;
                    if (cache.containsKey(cacheKey)) {
                        rows = cache.get(cacheKey);
                    } else {
                        try {
                            rows = options(session, t);
                        } catch (SQLException | RuntimeException e) {
                            throw failure(e, session.connection, false);
                        }
                        cache.put(cacheKey, rows);
                    }
                    if (rows == null) {
                        ref.put("status", Status.TOO_MANY.name());
                        result.put(c.name(), ref);
                        continue;
                    }
                    ref.put("status", Status.AVAILABLE.name());
                    List<Map<String, Object>> options = new ArrayList<>();
                    for (RefRow row : rows) {
                        Map<String, Object> o = new LinkedHashMap<>();
                        o.put("value", row.value());
                        o.put("label", row.label());
                        options.add(o);
                    }
                    ref.put("options", options);
                } else {
                    ref.put("status", Status.AVAILABLE.name());
                    Map<String, Object> picker = new LinkedHashMap<>();
                    List<Map<String, Object>> search = new ArrayList<>();
                    for (SearchField f : t.search()) {
                        Map<String, Object> m = column(f.column());
                        m.put("operator", f.operator());
                        m.put("valueType", f.column().type().valueType().name());
                        search.add(m);
                    }
                    List<Map<String, Object>> list = new ArrayList<>();
                    for (Column l : t.list()) {
                        Map<String, Object> m = column(l);
                        m.put("valueType", l.type().valueType().name());
                        list.add(m);
                    }
                    picker.put("searchFields", search);
                    picker.put("listColumns", list);
                    ref.put("picker", picker);
                }
                if (t.label() != null) {
                    // ラベルのカラムが無ければ項目を出さない（ラベルは常に null）
                    ref.put("labelValueType", t.label().type().valueType().name());
                }
                result.put(c.name(), ref);
            }
        }
        return c -> result.get(c.name());
    }

    // ---- 参照先の API（BIZ-071〜BIZ-074） ----

    private static ApiException badRequest() {
        return new ApiException(ProblemCodes.VALIDATION_FAILED, null, Map.of());
    }

    private static ApiException denied() {
        return BusinessErrors.of(ProblemCodes.ACCESS_DENIED);
    }

    private static boolean present(JsonNode node) {
        return node != null && !node.isMissingNode() && !node.isNull();
    }

    public Map<String, Object> rows(long userId, JsonNode body) {
        String schema = RequestValues.name(body, "schema");
        String table = RequestValues.name(body, "table");
        String columnName = RequestValues.name(body, "column");
        JsonNode conditionsNode = body.get("conditions");
        JsonNode valueNode = body.get("value");
        boolean search = present(conditionsNode);
        if (schema == null || table == null || columnName == null || search == present(valueNode)) {
            throw badRequest();
        }
        Map<String, String> conditions = new LinkedHashMap<>();
        String value = null;
        long page = 0;
        if (search) {
            if (!conditionsNode.isArray()) {
                throw badRequest();
            }
            boolean anyValue = false;
            for (JsonNode cond : conditionsNode) {
                String column = cond == null || !cond.isObject() ? null : RequestValues.name(cond, "column");
                if (column == null || conditions.containsKey(column)) {
                    throw badRequest();
                }
                JsonNode v = cond.get("value");
                if (present(v) && v.isContainer()) {
                    throw badRequest();
                }
                String text = present(v) ? v.asString() : null;
                if (text != null && RequestValues.length(text) > RequestValues.MAX_VALUE_LENGTH) {
                    throw badRequest();
                }
                anyValue |= text != null && !text.isEmpty();
                conditions.put(column, text);
            }
            if (!anyValue) {
                throw badRequest();
            }
            JsonNode pageNode = body.get("page");
            if (!present(pageNode) || !pageNode.isNumber()) {
                throw badRequest();
            }
            try {
                java.math.BigDecimal p = pageNode.decimalValue();
                if (p.stripTrailingZeros().scale() > 0) {
                    throw badRequest();
                }
                page = p.longValueExact();
            } catch (ArithmeticException e) {
                throw badRequest();
            }
            if (page < 1 || page > BusinessReadService.MAX_PAGE) {
                throw badRequest();
            }
        } else {
            if (valueNode.isContainer()) {
                throw badRequest();
            }
            value = valueNode.asString();
            if (RequestValues.length(value) > RequestValues.MAX_VALUE_LENGTH) {
                throw badRequest();
            }
        }
        TableContext ctx;
        try {
            ctx = contexts.resolve(userId, schema, table);
        } catch (ApiException e) {
            throw denied();
        }
        Column source = ctx.readable().get(columnName);
        if (source == null || !source.full() || !isReference(source)) {
            throw denied();
        }
        RefTarget t = resolve(ctx, source);
        if (t.status() != Status.AVAILABLE) {
            throw denied();
        }
        return search ? pickerSearch(t, conditions, page) : label(t, value);
    }

    private Map<String, Object> pickerSearch(RefTarget t, Map<String, String> conditions, long page) {
        if (!"LOOKUP".equals(t.kind())) {
            throw denied();
        }
        Map<String, SearchField> fields = new LinkedHashMap<>();
        for (SearchField f : t.search()) {
            fields.put(f.column().name(), f);
        }
        for (String column : conditions.keySet()) {
            if (!fields.containsKey(column)) {
                throw denied();
            }
        }
        SqlDialect d = new SqlDialect(settings.product());
        List<FieldViolation> violations = new ArrayList<>();
        List<String> where = new ArrayList<>();
        List<Object[]> params = new ArrayList<>();
        for (Map.Entry<String, String> e : conditions.entrySet()) {
            String text = e.getValue();
            if (text == null || text.isEmpty()) {
                continue;
            }
            SearchField f = fields.get(e.getKey());
            ValueType vt = f.column().type().valueType();
            String expr = d.compareExpr(null, f.column().name(), vt);
            if ("CONTAINS".equals(f.operator())) {
                where.add(expr + " LIKE ? ESCAPE '!'");
                params.add(new Object[] {vt, BusinessReadService.escapeLike(text)});
            } else {
                ValueCodec.Parsed parsed = ValueCodec.parse(f.column().type(), text);
                if (!parsed.ok()) {
                    violations.add(FieldViolation.of(f.column().name(), Reasons.INVALID_VALUE));
                    continue;
                }
                where.add(expr + " = ?");
                params.add(new Object[] {vt, d.compareValue(vt, parsed.value())});
            }
        }
        if (!violations.isEmpty()) {
            throw cherry.mastersmith.common.error.ApiException.validation(violations);
        }
        try (Session session = new Session()) {
            List<RefRow> rows;
            try {
                rows = read(session, t, where, params, true, PICKER_PAGE + 1, (page - 1) * PICKER_PAGE);
            } catch (SQLException | RuntimeException e) {
                throw failure(e, session.connection, false);
            }
            Map<String, Object> res = new LinkedHashMap<>();
            List<Map<String, Object>> list = new ArrayList<>();
            for (RefRow row : rows.subList(0, Math.min(PICKER_PAGE, rows.size()))) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("value", row.value());
                m.put("label", row.label());
                m.put("cells", row.cells());
                list.add(m);
            }
            res.put("rows", list);
            res.put("page", page);
            res.put("hasNext", rows.size() > PICKER_PAGE);
            return res;
        }
    }

    private Map<String, Object> label(RefTarget t, String value) {
        ValueCodec.Parsed parsed = ValueCodec.parse(t.value().type(), value);
        if (!parsed.ok()) {
            throw denied();
        }
        SqlDialect d = new SqlDialect(settings.product());
        ValueType vt = t.value().type().valueType();
        try (Session session = new Session()) {
            List<RefRow> rows;
            try {
                rows = read(
                        session,
                        t,
                        List.of(d.compareExpr(null, t.value().name(), vt) + " = ?"),
                        List.<Object[]>of(new Object[] {vt, d.compareValue(vt, parsed.value())}),
                        false,
                        1,
                        0);
            } catch (SQLException | RuntimeException e) {
                throw failure(e, session.connection, false);
            }
            if (rows.isEmpty()) {
                throw denied();
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("value", rows.get(0).value());
            row.put("label", rows.get(0).label());
            row.put("cells", List.of());
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("rows", List.of(row));
            res.put("page", null);
            res.put("hasNext", false);
            return res;
        }
    }

    // ---- 保存前の参照の確かめ（BIZ-075） ----

    /** 作成で入力でき、NOT NULL の参照のカラム（必須の参照項目）。 */
    static boolean requiredReference(Column c) {
        return isReference(c) && c.editableOnCreate() && !c.rules().nullable();
    }

    /** ⑨ で他の誤りがあるときの 400 の誤り（参照先を読めない必須の参照項目の保留した誤りは落とす）。 */
    List<FieldViolation> dropDeferredWithoutPermission(
            TableContext ctx, List<FieldViolation> violations, Set<String> deferred) {
        Map<String, Status> statuses = new HashMap<>();
        List<FieldViolation> kept = new ArrayList<>();
        for (FieldViolation v : violations) {
            if (deferred.contains(v.field())) {
                Column c = ctx.readable().get(v.field());
                Status s =
                        statuses.computeIfAbsent(v.field(), k -> resolve(ctx, c).status());
                if (s == Status.NO_PERMISSION) {
                    continue;
                }
            }
            kept.add(v);
        }
        return kept;
    }

    /**
     * 保存前の参照の確かめ。deferred は ⑨ で保留した必須の参照項目の誤り（作成だけ）。拒否・失敗は業務の例外で返す。
     */
    void checkBeforeWrite(
            TableContext ctx,
            boolean create,
            Map<Column, Object> values,
            Map<Column, Object> key,
            Map<String, FieldViolation> deferred) {
        List<Column> refs = ctx.readable().values().stream()
                .filter(ReferenceService::isReference)
                .toList();
        if (refs.isEmpty()) {
            return;
        }
        Map<String, Object> sent = new HashMap<>();
        values.forEach((c, v) -> sent.put(c.name(), v));
        try (Session session = new Session()) {
            try {
                // 更新は先に更新前の行を読む
                Map<String, Object> before = new HashMap<>();
                boolean anySent = refs.stream().anyMatch(c -> sent.get(c.name()) != null);
                if (!create && anySent) {
                    before = previousRow(session, ctx, refs, key);
                }
                List<FieldViolation> invalid = new ArrayList<>();
                List<FieldViolation> missing = new ArrayList<>();
                for (Column c : refs) {
                    Object value = sent.get(c.name());
                    boolean required = create && requiredReference(c);
                    if (value == null && !required) {
                        continue;
                    }
                    if (!create
                            && before.containsKey(c.name())
                            && before.get(c.name()) != null
                            && before.get(c.name()).equals(TypedValues.normalize(value))) {
                        continue;
                    }
                    RefTarget t = resolve(ctx, c);
                    Status status = t.status();
                    if (required
                            && status == Status.AVAILABLE
                            && "REFERENCE".equals(t.kind())
                            && options(session, t) == null) {
                        status = Status.TOO_MANY;
                    }
                    if (required && value == null) {
                        if (status != Status.AVAILABLE) {
                            missing.add(FieldViolation.of(c.name(), Reasons.NOT_EDITABLE_NOT_NULL));
                        } else if (deferred.containsKey(c.name())) {
                            invalid.add(deferred.get(c.name()));
                        }
                        continue;
                    }
                    if (value == null) {
                        continue;
                    }
                    if (status != Status.AVAILABLE || !exists(session, t, value)) {
                        missing.add(FieldViolation.of(c.name(), Reasons.REFERENCE_NOT_FOUND));
                    }
                }
                if (!invalid.isEmpty()) {
                    throw BusinessErrors.validation(invalid, false);
                }
                if (!missing.isEmpty()) {
                    throw BusinessErrors.conflict(ProblemCodes.BUSINESS_REFERENCE_NOT_FOUND, missing);
                }
            } catch (SQLException | RuntimeException e) {
                throw failure(e, session.connection, false);
            }
        }
    }

    /** 更新前の行の参照のカラムの値（型つきの比べる鍵）。0 行 404・2 行以上 409。 */
    private Map<String, Object> previousRow(
            Session session, TableContext ctx, List<Column> refs, Map<Column, Object> key) throws SQLException {
        SqlDialect d = new SqlDialect(settings.product());
        List<String> selects = new ArrayList<>();
        for (Column c : refs) {
            selects.add(d.selectExpr(null, c.name(), c.type().valueType()));
        }
        List<String> conds = new ArrayList<>();
        for (Column c : key.keySet()) {
            conds.add(d.compareExpr(null, c.name(), c.type().valueType()) + " = ?");
        }
        String sql = "SELECT " + String.join(", ", selects) + " FROM "
                + d.table(ctx.schemaName(), ctx.table().name()) + " WHERE " + String.join(" AND ", conds) + " LIMIT 2";
        Connection c = session.connection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(session.timeout());
            ps.setMaxRows(2);
            int i = 1;
            for (Map.Entry<Column, Object> e : key.entrySet()) {
                ValueType vt = e.getKey().type().valueType();
                d.bind(ps, i++, vt, d.compareValue(vt, e.getValue()));
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw BusinessErrors.of(ProblemCodes.BUSINESS_ROW_NOT_FOUND);
                }
                Map<String, Object> row = new HashMap<>();
                for (int k = 0; k < refs.size(); k++) {
                    Column ref = refs.get(k);
                    String text;
                    try {
                        text = RowValues.read(rs, k + 1, ref.type(), settings.product());
                    } catch (RowValues.UnreadableValueException e) {
                        text = null;
                    }
                    row.put(ref.name(), TypedValues.key(ref.type(), text));
                }
                if (rs.next()) {
                    throw BusinessErrors.of(ProblemCodes.BUSINESS_ROW_NOT_UNIQUE);
                }
                return row;
            }
        }
    }

    /** 値が参照先にあるか（201 行まで読み、最初の 200 行に型つきで厳密に一致する行があるか）。 */
    private boolean exists(Session session, RefTarget t, Object sentValue) throws SQLException {
        ValueCodec.Parsed parsed = ValueCodec.parse(t.value().type(), ValueCodec.format(sentValue));
        if (!parsed.ok()) {
            return false;
        }
        SqlDialect d = new SqlDialect(settings.product());
        ValueType vt = t.value().type().valueType();
        List<RefRow> rows = read(
                session,
                t,
                List.of(d.compareExpr(null, t.value().name(), vt) + " = ?"),
                List.<Object[]>of(new Object[] {vt, d.compareValue(vt, parsed.value())}),
                false,
                OPTION_LIMIT + 1,
                0);
        Object wanted = TypedValues.normalize(parsed.value());
        for (RefRow row : rows.subList(0, Math.min(OPTION_LIMIT, rows.size()))) {
            if (wanted.equals(TypedValues.key(t.value().type(), row.value()))) {
                return true;
            }
        }
        return false;
    }

    /** 本文で空（項目なし・null・空の文字）の必須の参照項目の名前。 */
    static Set<String> emptyRequiredReferences(TableContext ctx, JsonNode valuesNode) {
        Set<String> names = new LinkedHashSet<>();
        for (Column c : ctx.readable().values()) {
            if (!requiredReference(c)) {
                continue;
            }
            JsonNode v = valuesNode == null || !valuesNode.isObject() ? null : valuesNode.get(c.name());
            if (v == null || v.isNull() || (v.isString() && v.asString().isEmpty())) {
                names.add(c.name());
            }
        }
        return names;
    }
}
