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
import cherry.mastersmith.business.TableContext.SortKey;
import cherry.mastersmith.business.value.ColumnType;
import cherry.mastersmith.business.value.ValueCodec;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.dsl.model.DslModel.ColumnDef;
import cherry.mastersmith.dsl.model.DslModel.OptionItem;
import cherry.mastersmith.targetdb.TargetConnections;
import cherry.mastersmith.targetdb.TargetDbSettings;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** 定義・一覧と検索・詳細（3〜5節）。読み取りの API は監査に残さない。 */
@Service
public class BusinessReadService {

    static final int LIST_TRUNCATE = 100;
    static final int DETAIL_TRUNCATE = 10_000;
    static final Set<Integer> SIZES = Set.of(20, 50, 100);
    static final long MAX_PAGE = 1_000_000L;

    private final TableContexts contexts;
    private final TargetConnections connections;
    private final TargetDbSettings settings;

    public BusinessReadService(TableContexts contexts, TargetConnections connections, TargetDbSettings settings) {
        this.contexts = contexts;
        this.connections = connections;
        this.settings = settings;
    }

    // ---- 定義 ----

    /** 定義の API（BIZ-018・BIZ-019）。reference は参照の項目を作る（7e で差し込む。無ければ null）。 */
    public Map<String, Object> definition(long userId, JsonNode body, ReferenceDefinitions referenceDefinitions) {
        JsonNode purposeNode = body.get("purpose");
        String purpose;
        if (purposeNode == null || purposeNode.isMissingNode() || purposeNode.isNull()) {
            purpose = "VIEW";
        } else if (purposeNode.isString() && Set.of("VIEW", "CREATE", "UPDATE").contains(purposeNode.asString())) {
            purpose = purposeNode.asString();
        } else {
            throw BusinessErrors.validation(List.of(), false);
        }
        TableContext ctx =
                contexts.resolve(userId, RequestValues.name(body, "schema"), RequestValues.name(body, "table"));
        DefinitionId current = ctx.definitionId();
        Function<Column, Object> reference = referenceDefinitions == null || "VIEW".equals(purpose)
                ? c -> null
                : referenceDefinitions.forDefinition(ctx, purpose);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("definitionId", current.toJson());
        res.put("definitionChanged", current.changedFrom(body.get("definitionId")));
        res.put("schema", ctx.schemaName());
        res.put("table", ctx.table().name());
        res.put("displayName", DefinitionViews.label(ctx.table().label()));
        res.put("view", ctx.table().view());
        res.put("hasPrimaryKey", !ctx.table().primaryKey().isEmpty());
        res.put("primaryKeyColumns", ctx.detailAllowed() ? ctx.table().primaryKey() : List.of());
        res.put("operations", ctx.operations());
        res.put("restrictionReason", ctx.restrictionReason());
        res.put("writeConfigured", ctx.writeConfigured());
        res.put("rowLabelColumns", ctx.rowLabelColumns());
        List<Map<String, Object>> list = new ArrayList<>();
        for (Column c : ctx.listColumns()) {
            list.add(DefinitionViews.column(ctx, c, purpose, reference));
        }
        res.put("listColumns", list);
        List<Map<String, Object>> detail = new ArrayList<>();
        for (Column c : ctx.detailColumns()) {
            detail.add(DefinitionViews.column(ctx, c, purpose, reference));
        }
        res.put("detailColumns", detail);
        res.put(
                "searchFields",
                ctx.searchFields().stream().map(DefinitionViews::searchField).toList());
        res.put(
                "sortableColumns",
                ctx.sortableColumns().stream().map(Column::name).toList());
        List<Map<String, Object>> defaultSort = new ArrayList<>();
        for (SortKey k : ctx.defaultSort()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("column", k.column().name());
            m.put("direction", k.descending() ? "DESC" : "ASC");
            defaultSort.add(m);
        }
        res.put("defaultSort", defaultSort);
        return res;
    }

    /** 定義の参照の項目を作る口（7e）。 */
    public interface ReferenceDefinitions {
        Function<Column, Object> forDefinition(TableContext ctx, String purpose);
    }

    // ---- 一覧と検索 ----

    /** 条件（型つきの値）。 */
    record Condition(Column column, String operator, Object value, Object from, Object to, List<Object> values) {}

    private static Long pageNumber(JsonNode node, long fallback) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return fallback;
        }
        // 数字だけの文字も数として受ける（仕様は決めておらず、元のアプリに合わせる。07 の確かめきれなかった点）
        if (node.isString() && node.asString().matches("-?[0-9]{1,18}")) {
            return Long.parseLong(node.asString());
        }
        if (!node.isNumber()) {
            return null;
        }
        BigDecimal d = node.decimalValue();
        try {
            return d.stripTrailingZeros().scale() > 0 ? null : d.longValueExact();
        } catch (ArithmeticException e) {
            return null;
        }
    }

    public Map<String, Object> search(long userId, JsonNode body) {
        TableContext ctx =
                contexts.resolve(userId, RequestValues.name(body, "schema"), RequestValues.name(body, "table"));
        DefinitionId current = ctx.definitionId();
        boolean changed = current.changedFrom(body.get("definitionId"));
        List<FieldViolation> violations = new ArrayList<>();
        boolean invalid = false;
        Long page = pageNumber(body.get("page"), 1);
        if (page == null || page < 1 || page > MAX_PAGE) {
            invalid = true;
        }
        Long size = pageNumber(body.get("size"), 20);
        if (size == null || size < 1 || size > 100 || !SIZES.contains(size.intValue())) {
            invalid = true;
        }
        List<Condition> conditions = conditions(ctx, body.get("conditions"), violations);
        List<SortKey> sort = sort(ctx, body.get("sort"), violations);
        if (invalid || !violations.isEmpty()) {
            throw BusinessErrors.validation(violations, changed);
        }
        if (!settings.usable()) {
            throw TargetDbFailures.unconfigured("LIST");
        }
        SqlDialect dialect = new SqlDialect(settings.product());
        List<Object[]> params = new ArrayList<>();
        String where = where(dialect, conditions, params);
        String table = dialect.table(ctx.schemaName(), ctx.table().name());
        int timeout = seconds(TargetDbSettings.Purpose.LIST);
        Connection c = null;
        try {
            c = connections.borrowRead(TargetDbSettings.Purpose.LIST);
            long total;
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM " + table + where)) {
                ps.setQueryTimeout(timeout);
                bindAll(dialect, ps, params, 1);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getLong(1);
                }
            }
            long offset = (page - 1) * size;
            List<Map<String, Object>> items = new ArrayList<>();
            if (offset < total) {
                items = readPage(dialect, c, ctx, table, where, params, sort, size.intValue(), offset, timeout);
            }
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("definitionId", current.toJson());
            res.put("definitionChanged", changed);
            res.put("items", items);
            res.put("page", page);
            res.put("size", size);
            res.put("total", total);
            return res;
        } catch (SQLException | RuntimeException e) {
            throw TargetDbFailures.read("LIST", e, c, connections, changed);
        } finally {
            close(c);
        }
    }

    private int seconds(TargetDbSettings.Purpose purpose) {
        return (int) Math.max(1, settings.timeout(purpose).getSeconds());
    }

    private static void close(Connection c) {
        if (c != null) {
            try {
                c.close();
            } catch (SQLException | RuntimeException e) {
                // 返せなくても応答は変えない
            }
        }
    }

    private List<Condition> conditions(TableContext ctx, JsonNode node, List<FieldViolation> violations) {
        List<Condition> list = new ArrayList<>();
        if (node == null || node.isMissingNode() || node.isNull()) {
            return list;
        }
        if (!node.isArray()) {
            throw BusinessErrors.of(ProblemCodes.MALFORMED_REQUEST);
        }
        Map<String, SearchField> fields = new LinkedHashMap<>();
        for (SearchField f : ctx.searchFields()) {
            fields.put(f.column().name(), f);
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode cond : node) {
            if (cond == null || cond.isNull() || !cond.isObject()) {
                violations.add(FieldViolation.of("", Reasons.NOT_ALLOWED));
                continue;
            }
            String column = RequestValues.name(cond, "column");
            SearchField field = column == null ? null : fields.get(column);
            if (field == null || !seen.add(column)) {
                violations.add(FieldViolation.of(ctx.fieldName(column), Reasons.NOT_ALLOWED));
                continue;
            }
            Condition parsed = condition(field, cond, violations);
            if (parsed != null) {
                list.add(parsed);
            }
        }
        return list;
    }

    private static boolean empty(String value) {
        return value == null || value.isEmpty();
    }

    /** 値を読む。誤りなら null を返し、violations に1つ足す。 */
    private static Object value(Column column, String text, List<FieldViolation> violations) {
        if (RequestValues.length(text) > RequestValues.MAX_VALUE_LENGTH) {
            violations.add(FieldViolation.of(column.name(), Reasons.INVALID_VALUE));
            return null;
        }
        ValueCodec.Parsed parsed = ValueCodec.parse(column.type(), text);
        if (!parsed.ok()) {
            violations.add(FieldViolation.of(column.name(), Reasons.INVALID_VALUE));
            return null;
        }
        return parsed.value();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compare(Object a, Object b) {
        return ((Comparable) a).compareTo(b);
    }

    private static Condition condition(SearchField field, JsonNode cond, List<FieldViolation> violations) {
        Column column = field.column();
        int before = violations.size();
        switch (field.operator()) {
            case "EQUALS", "CONTAINS" -> {
                String text = RequestValues.text(cond.get("value"));
                if (empty(text)) {
                    return null;
                }
                if ("CONTAINS".equals(field.operator())) {
                    if (RequestValues.length(text) > RequestValues.MAX_VALUE_LENGTH) {
                        violations.add(FieldViolation.of(column.name(), Reasons.INVALID_VALUE));
                        return null;
                    }
                    return new Condition(column, "CONTAINS", text, null, null, null);
                }
                Object v = value(column, text, violations);
                return v == null ? null : new Condition(column, "EQUALS", v, null, null, null);
            }
            case "RANGE" -> {
                String fromText = RequestValues.text(cond.get("from"));
                String toText = RequestValues.text(cond.get("to"));
                if (empty(fromText) && empty(toText)) {
                    return null;
                }
                Object from = empty(fromText) ? null : value(column, fromText, violations);
                if (violations.size() > before) {
                    return null;
                }
                Object to = empty(toText) ? null : value(column, toText, violations);
                if (violations.size() > before) {
                    return null;
                }
                if (from != null && to != null && compare(from, to) > 0) {
                    violations.add(FieldViolation.of(column.name(), Reasons.RANGE_REVERSED));
                    return null;
                }
                return new Condition(column, "RANGE", null, from, to, null);
            }
            case "CHOICE" -> {
                JsonNode valuesNode = cond.get("values");
                if (valuesNode == null || valuesNode.isMissingNode() || valuesNode.isNull()) {
                    return null;
                }
                if (!valuesNode.isArray()) {
                    throw BusinessErrors.of(ProblemCodes.MALFORMED_REQUEST);
                }
                Set<String> texts = new LinkedHashSet<>();
                for (JsonNode v : valuesNode) {
                    String text = RequestValues.text(v);
                    if (!empty(text)) {
                        texts.add(text);
                    }
                }
                if (texts.isEmpty()) {
                    return null;
                }
                Set<String> choices = new HashSet<>();
                for (OptionItem item : field.options()) {
                    choices.add(item.value());
                }
                List<Object> values = new ArrayList<>();
                for (String text : texts) {
                    if (RequestValues.length(text) > RequestValues.MAX_VALUE_LENGTH) {
                        violations.add(FieldViolation.of(column.name(), Reasons.INVALID_VALUE));
                        return null;
                    }
                }
                for (String text : texts) {
                    if (!choices.contains(text)) {
                        violations.add(FieldViolation.of(column.name(), Reasons.NOT_A_CHOICE));
                        return null;
                    }
                }
                for (String text : texts) {
                    Object v = value(column, text, violations);
                    if (v == null) {
                        return null;
                    }
                    values.add(v);
                }
                return new Condition(column, "CHOICE", null, null, null, values);
            }
            default -> {
                return null;
            }
        }
    }

    private static List<SortKey> sort(TableContext ctx, JsonNode node, List<FieldViolation> violations) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return ctx.defaultSort();
        }
        if (!node.isObject()) {
            throw BusinessErrors.of(ProblemCodes.MALFORMED_REQUEST);
        }
        String column = RequestValues.name(node, "column");
        Column c = column == null ? null : ctx.readable().get(column);
        int before = violations.size();
        if (c == null || !TableContext.sortable(c)) {
            violations.add(FieldViolation.of(ctx.fieldName(column), Reasons.NOT_ALLOWED));
        }
        JsonNode dir = node.get("direction");
        boolean descending = false;
        if (dir != null && !dir.isMissingNode() && !dir.isNull()) {
            if (dir.isString() && "DESC".equals(dir.asString())) {
                descending = true;
            } else if (!(dir.isString() && "ASC".equals(dir.asString()))) {
                violations.add(FieldViolation.of(ctx.fieldName(column), Reasons.INVALID_VALUE));
            }
        }
        return violations.size() > before ? List.of() : List.of(new SortKey(c, descending));
    }

    static String escapeLike(String value) {
        StringBuilder sb = new StringBuilder("%");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '!' || ch == '%' || ch == '_') {
                sb.append('!');
            }
            sb.append(ch);
        }
        return sb.append('%').toString();
    }

    private static String where(SqlDialect d, List<Condition> conditions, List<Object[]> params) {
        List<String> parts = new ArrayList<>();
        for (Condition c : conditions) {
            ValueType vt = c.column().type().valueType();
            String expr = d.compareExpr(null, c.column().name(), vt);
            switch (c.operator()) {
                case "EQUALS" -> {
                    parts.add(expr + " = ?");
                    params.add(new Object[] {vt, d.compareValue(vt, c.value())});
                }
                case "CONTAINS" -> {
                    parts.add(expr + " LIKE ? ESCAPE '!'");
                    params.add(new Object[] {vt, escapeLike((String) c.value())});
                }
                case "RANGE" -> {
                    if (c.from() != null) {
                        parts.add(expr + " >= ?");
                        params.add(new Object[] {vt, d.compareValue(vt, c.from())});
                    }
                    if (c.to() != null) {
                        parts.add(expr + " <= ?");
                        params.add(new Object[] {vt, d.compareValue(vt, c.to())});
                    }
                }
                case "CHOICE" -> {
                    parts.add(expr + " IN ("
                            + String.join(
                                    ", ",
                                    java.util.Collections.nCopies(c.values().size(), "?")) + ")");
                    for (Object v : c.values()) {
                        params.add(new Object[] {vt, d.compareValue(vt, v)});
                    }
                }
                default -> throw new IllegalStateException();
            }
        }
        return parts.isEmpty() ? "" : " WHERE " + String.join(" AND ", parts);
    }

    private static int bindAll(SqlDialect d, PreparedStatement ps, List<Object[]> params, int start)
            throws SQLException {
        int i = start;
        for (Object[] p : params) {
            d.bind(ps, i++, (ValueType) p[0], p[1]);
        }
        return i;
    }

    /** 選ぶ列（主キー → 表示の列。値を読まない列は入れない）。 */
    private record Selection(List<Column> columns, List<String> exprs) {}

    private static Selection selection(SqlDialect d, String alias, List<Column> key, List<Column> shown) {
        List<Column> cols = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (Column c : key) {
            if (names.add(c.name())) {
                cols.add(c);
            }
        }
        for (Column c : shown) {
            if (c.valueReadable() && names.add(c.name())) {
                cols.add(c);
            }
        }
        List<String> exprs = new ArrayList<>();
        for (Column c : cols) {
            exprs.add(d.selectExpr(alias, c.name(), c.type().valueType()));
        }
        return new Selection(cols, exprs);
    }

    private ValueType pkType(TableContext ctx, String name) {
        Column c = ctx.readable().get(name);
        if (c != null) {
            return c.type().valueType();
        }
        ColumnDef def = ctx.table().columns().get(name);
        return ColumnType.of(
                        def.dbType().name(),
                        def.formPart(),
                        def.dbType().length(),
                        def.dbType().precision(),
                        settings.product())
                .valueType();
    }

    private List<String> orderTerms(SqlDialect d, TableContext ctx, String alias, List<SortKey> sort) {
        List<String> terms = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (SortKey k : sort) {
            terms.add(d.orderTerm(alias, k.column().name(), k.column().type().valueType(), k.descending()));
            used.add(k.column().name());
        }
        for (String pk : ctx.table().primaryKey()) {
            if (used.add(pk)) {
                terms.add(d.orderTerm(alias, pk, pkType(ctx, pk), false));
            }
        }
        return terms;
    }

    private boolean joinable(TableContext ctx) {
        if (ctx.table().primaryKey().isEmpty()) {
            return false;
        }
        for (String pk : ctx.table().primaryKey()) {
            ColumnDef def = ctx.table().columns().get(pk);
            ColumnType t = ColumnType.of(
                    def.dbType().name(),
                    def.formPart(),
                    def.dbType().length(),
                    def.dbType().precision(),
                    settings.product());
            if (t.valueType() == ValueType.BINARY || !t.equalityUsable()) {
                return false;
            }
        }
        return true;
    }

    private List<Map<String, Object>> readPage(
            SqlDialect d,
            Connection c,
            TableContext ctx,
            String table,
            String where,
            List<Object[]> params,
            List<SortKey> sort,
            int size,
            long offset,
            int timeout)
            throws SQLException {
        List<Column> key = ctx.detailAllowed() ? ctx.primaryKey() : List.of();
        List<Column> shown = ctx.listColumns();
        boolean join = joinable(ctx);
        Selection sel = selection(d, join ? "o" : null, key, shown);
        String select = sel.exprs().isEmpty() ? "1" : String.join(", ", sel.exprs());
        String sql;
        if (join) {
            List<String> pkCols = new ArrayList<>();
            List<String> on = new ArrayList<>();
            for (String pk : ctx.table().primaryKey()) {
                pkCols.add(d.quote(pk));
                on.add("o." + d.quote(pk) + " = k." + d.quote(pk));
            }
            String inner = "SELECT " + String.join(", ", pkCols) + " FROM " + table + where + " ORDER BY "
                    + String.join(", ", orderTerms(d, ctx, null, sort)) + " LIMIT ? OFFSET ?";
            sql = "SELECT " + select + " FROM " + table + " o JOIN (" + inner + ") k ON " + String.join(" AND ", on)
                    + " ORDER BY " + String.join(", ", orderTerms(d, ctx, "o", sort));
        } else {
            List<String> terms = orderTerms(d, ctx, null, sort);
            sql = "SELECT " + select + " FROM " + table + where
                    + (terms.isEmpty() ? "" : " ORDER BY " + String.join(", ", terms)) + " LIMIT ? OFFSET ?";
        }
        List<Map<String, Object>> items = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(timeout);
            ps.setMaxRows(size);
            int i = bindAll(d, ps, params, 1);
            ps.setLong(i++, size);
            ps.setLong(i, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(row(rs, sel, key, shown, LIST_TRUNCATE, true));
                }
            }
        }
        return items;
    }

    private Map<String, Object> row(
            ResultSet rs, Selection sel, List<Column> key, List<Column> shown, int limit, boolean listShape)
            throws SQLException {
        Map<String, String> raw = new LinkedHashMap<>();
        for (int i = 0; i < sel.columns().size(); i++) {
            Column c = sel.columns().get(i);
            raw.put(c.name(), RowValues.read(rs, i + 1, c.type(), settings.product()));
        }
        Map<String, Object> keyMap = null;
        if (!key.isEmpty()) {
            keyMap = new LinkedHashMap<>();
            for (Column c : key) {
                keyMap.put(c.name(), raw.get(c.name()));
            }
        }
        Map<String, Object> values = new LinkedHashMap<>();
        List<String> truncated = new ArrayList<>();
        for (Column c : shown) {
            if (!c.valueReadable()) {
                continue;
            }
            String v = raw.get(c.name());
            ValueType vt = c.type().valueType();
            if (vt == ValueType.STRING || vt == ValueType.OTHER) {
                boolean[] cut = new boolean[1];
                v = RowValues.truncate(v, limit, cut);
                if (cut[0]) {
                    truncated.add(c.name());
                }
            }
            values.put(c.name(), v);
        }
        Map<String, Object> item = new LinkedHashMap<>();
        if (listShape || keyMap != null) {
            item.put("key", keyMap);
        }
        item.put("values", values);
        item.put("truncatedColumns", truncated);
        return item;
    }

    // ---- 詳細 ----

    public Map<String, Object> get(long userId, JsonNode body) {
        TableContext ctx =
                contexts.resolve(userId, RequestValues.name(body, "schema"), RequestValues.name(body, "table"));
        DefinitionId current = ctx.definitionId();
        boolean changed = current.changedFrom(body.get("definitionId"));
        if (!ctx.detailAllowed()) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_ROW_OPERATION_NOT_ALLOWED);
        }
        List<FieldViolation> violations = new ArrayList<>();
        Map<Column, Object> key = RequestValues.key(ctx, body.get("key"), violations);
        if (key == null) {
            throw BusinessErrors.validation(violations, changed);
        }
        if (!settings.usable()) {
            throw TargetDbFailures.unconfigured("DETAIL");
        }
        SqlDialect d = new SqlDialect(settings.product());
        List<Column> pk = ctx.primaryKey();
        List<Column> shown = ctx.detailColumns();
        Selection sel = selection(d, null, pk, shown);
        List<String> conds = new ArrayList<>();
        for (Column c : pk) {
            conds.add(d.compareExpr(null, c.name(), c.type().valueType()) + " = ?");
        }
        String sql = "SELECT " + String.join(", ", sel.exprs()) + " FROM "
                + d.table(ctx.schemaName(), ctx.table().name()) + " WHERE " + String.join(" AND ", conds)
                + " LIMIT 2";
        Connection c = null;
        try {
            c = connections.borrowRead(TargetDbSettings.Purpose.DETAIL);
            List<Map<String, Object>> rows = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setQueryTimeout(seconds(TargetDbSettings.Purpose.DETAIL));
                ps.setMaxRows(2);
                int i = 1;
                for (Column col : pk) {
                    ValueType vt = col.type().valueType();
                    d.bind(ps, i++, vt, d.compareValue(vt, key.get(col)));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(row(rs, sel, pk, shown, DETAIL_TRUNCATE, false));
                    }
                }
            }
            if (rows.isEmpty()) {
                throw BusinessErrors.of(ProblemCodes.BUSINESS_ROW_NOT_FOUND);
            }
            if (rows.size() > 1) {
                throw BusinessErrors.of(ProblemCodes.BUSINESS_ROW_NOT_UNIQUE);
            }
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("definitionId", current.toJson());
            res.put("definitionChanged", changed);
            res.putAll(rows.get(0));
            return res;
        } catch (cherry.mastersmith.common.error.ApiException e) {
            throw e;
        } catch (SQLException | RuntimeException e) {
            throw TargetDbFailures.read("DETAIL", e, c, connections, changed);
        } finally {
            close(c);
        }
    }
}
