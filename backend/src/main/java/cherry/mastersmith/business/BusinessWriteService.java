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

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.business.TableContext.Column;
import cherry.mastersmith.business.value.ColumnType;
import cherry.mastersmith.business.value.ValueCodec;
import cherry.mastersmith.business.value.ValueType;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.targetdb.DbProduct;
import cherry.mastersmith.targetdb.TargetConnections;
import cherry.mastersmith.targetdb.TargetDbErrors;
import cherry.mastersmith.targetdb.TargetDbSettings;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** 作成・更新・削除（7節）。対象DB の接続を返してから監査に残す。 */
@Service
public class BusinessWriteService {

    private static final Logger log = LoggerFactory.getLogger(BusinessWriteService.class);

    /** 書き込みの種類。 */
    enum Op {
        CREATE(AuditEventType.BUSINESS_ROW_CREATED),
        UPDATE(AuditEventType.BUSINESS_ROW_UPDATED),
        DELETE(AuditEventType.BUSINESS_ROW_DELETED);

        final AuditEventType event;

        Op(AuditEventType event) {
            this.event = event;
        }
    }

    /** 書き込みの結果（成功なら failure は null）。 */
    private record Executed(Map<String, String> createdKey, ApiException failure, AuditResult result) {}

    private final TableContexts contexts;
    private final TargetConnections connections;
    private final TargetDbSettings settings;
    private final AuditRecorder audit;
    private final ReferenceService references;

    public BusinessWriteService(
            TableContexts contexts,
            TargetConnections connections,
            TargetDbSettings settings,
            AuditRecorder audit,
            ReferenceService references) {
        this.contexts = contexts;
        this.connections = connections;
        this.settings = settings;
        this.audit = audit;
        this.references = references;
    }

    // ---- 判定の順（BIZ-041） ----

    private TableContext begin(long userId, JsonNode body) {
        TableContext ctx =
                contexts.resolve(userId, RequestValues.name(body, "schema"), RequestValues.name(body, "table"));
        if (!ctx.definitionId().matches(body.get("definitionId"))) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_DEFINITION_CHANGED);
        }
        return ctx;
    }

    private void record(
            long userId,
            TableContext ctx,
            Op op,
            AuditResult result,
            AuditFailureReason reason,
            String detail,
            String path) {
        audit.record(AuditEvent.builder(op.event, result)
                .actorUserId(userId)
                .failureReason(reason)
                .businessTarget(
                        ctx.schemaName(), ctx.table().name(), ctx.definitionId().workRoleId())
                .requestPath(path)
                .detail(detail)
                .businessKeySummary(ctx.table().primaryKey().size(), isKeyTruncated(detail)));
    }

    /** 監査の detail（BIZ-055）が主キーの値を切り詰めたものか。 */
    static boolean isKeyTruncated(String detail) {
        return detail != null && detail.endsWith("\"keyTruncated\":true}");
    }

    private void rejectOperation(long userId, TableContext ctx, Op op, boolean privileged, String path) {
        if (privileged) {
            record(userId, ctx, op, AuditResult.FAILURE, AuditFailureReason.BUSINESS_ROW_OP_NOT_ALLOWED, null, path);
        }
        throw BusinessErrors.of(ProblemCodes.BUSINESS_ROW_OPERATION_NOT_ALLOWED);
    }

    private Map<String, Object> response(TableContext ctx) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("definitionId", ctx.definitionId().toJson());
        return res;
    }

    private static AuditFailureReason reasonOf(String code) {
        return switch (code) {
            case ProblemCodes.BUSINESS_ROW_OPERATION_NOT_ALLOWED -> AuditFailureReason.BUSINESS_ROW_OP_NOT_ALLOWED;
            case ProblemCodes.BUSINESS_ROW_NOT_FOUND -> AuditFailureReason.BUSINESS_ROW_NOT_FOUND;
            case ProblemCodes.BUSINESS_ROW_NOT_UNIQUE -> AuditFailureReason.BUSINESS_ROW_NOT_UNIQUE;
            case ProblemCodes.BUSINESS_DUPLICATE_VALUE -> AuditFailureReason.BUSINESS_DUPLICATE_VALUE;
            case ProblemCodes.BUSINESS_REFERENCE_NOT_FOUND -> AuditFailureReason.BUSINESS_REFERENCE_NOT_FOUND;
            case ProblemCodes.BUSINESS_SAVE_REJECTED -> AuditFailureReason.BUSINESS_SAVE_REJECTED;
            case ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE -> AuditFailureReason.BUSINESS_TARGET_DB_UNAVAILABLE;
            case ProblemCodes.BUSINESS_TARGET_DB_TIMEOUT -> AuditFailureReason.BUSINESS_TARGET_DB_TIMEOUT;
            case ProblemCodes.BUSINESS_TARGET_DB_MISMATCH -> AuditFailureReason.BUSINESS_TARGET_DB_MISMATCH;
            default -> null;
        };
    }

    /** 保存前の参照の確かめ（⑩）。拒否は監査に残す。 */
    private void checkReferences(
            long userId,
            TableContext ctx,
            Op op,
            Map<Column, Object> values,
            Map<Column, Object> key,
            Map<String, FieldViolation> deferred,
            String detail,
            String path) {
        try {
            references.checkBeforeWrite(ctx, op == Op.CREATE, values, key, deferred);
        } catch (ApiException e) {
            AuditFailureReason reason = reasonOf(e.code());
            if (reason != null) {
                record(
                        userId,
                        ctx,
                        op,
                        e.code().equals(ProblemCodes.BUSINESS_TARGET_DB_TIMEOUT)
                                ? AuditResult.UNKNOWN
                                : AuditResult.FAILURE,
                        reason,
                        detail,
                        path);
            }
            throw e;
        }
    }

    private void finish(long userId, TableContext ctx, Op op, Executed executed, String detail, String path) {
        if (executed.failure() == null) {
            record(userId, ctx, op, AuditResult.SUCCESS, null, detail, path);
            return;
        }
        AuditFailureReason reason = reasonOf(executed.failure().code());
        if (reason != null) {
            record(userId, ctx, op, executed.result(), reason, detail, path);
        }
        throw executed.failure();
    }

    // ---- 作成 ----

    public Map<String, Object> create(long userId, JsonNode body, String path) {
        TableContext ctx = begin(userId, body);
        boolean privileged = ctx.tableEffective().create();
        if (ctx.table().view()) {
            rejectOperation(userId, ctx, Op.CREATE, privileged, path);
        }
        if (!privileged) {
            throw BusinessErrors.of(ProblemCodes.ACCESS_DENIED);
        }
        if (!ctx.writeConfigured()) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_WRITE_NOT_CONFIGURED);
        }
        List<FieldViolation> violations = new ArrayList<>();
        Map<Column, Object> values =
                new WriteValidator(ctx, WriteValidator.Mode.CREATE).values(body.get("values"), violations);
        // 必須の参照項目の空の誤りは ⑩ まで保留する（BIZ-075 の 3）
        java.util.Set<String> emptyRequired = ReferenceService.emptyRequiredReferences(ctx, body.get("values"));
        Map<String, FieldViolation> deferred = new LinkedHashMap<>();
        List<FieldViolation> others = new ArrayList<>();
        for (FieldViolation v : violations) {
            if (emptyRequired.contains(v.field()) && !deferred.containsKey(v.field())) {
                deferred.put(v.field(), v);
            } else {
                others.add(v);
            }
        }
        if (!others.isEmpty()) {
            throw BusinessErrors.validation(
                    references.dropDeferredWithoutPermission(ctx, violations, deferred.keySet()), false);
        }
        checkReferences(userId, ctx, Op.CREATE, values, Map.of(), deferred, null, path);
        Executed executed = execute(ctx, Op.CREATE, values, Map.of());
        Map<String, String> key = executed.createdKey();
        finish(userId, ctx, Op.CREATE, executed, executed.failure() == null ? AuditKeyDetail.of(key) : null, path);
        Map<String, Object> res = response(ctx);
        if (key != null && ctx.detailAllowed()) {
            res.put("key", key);
        }
        return res;
    }

    // ---- 更新・削除 ----

    private static Map<String, String> keyText(TableContext ctx, Map<Column, Object> key) {
        Map<String, String> map = new LinkedHashMap<>();
        for (Column c : ctx.primaryKey()) {
            map.put(c.name(), ValueCodec.format(key.get(c)));
        }
        return map;
    }

    public Map<String, Object> update(long userId, JsonNode body, String path) {
        TableContext ctx = begin(userId, body);
        boolean privileged = ctx.readable().values().stream().anyMatch(Column::full);
        if (!ctx.detailAllowed() || ctx.table().view()) {
            rejectOperation(userId, ctx, Op.UPDATE, privileged, path);
        }
        if (ctx.readable().values().stream().noneMatch(ctx::editableOnUpdate)) {
            throw BusinessErrors.of(ProblemCodes.ACCESS_DENIED);
        }
        if (!ctx.writeConfigured()) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_WRITE_NOT_CONFIGURED);
        }
        List<FieldViolation> violations = new ArrayList<>();
        Map<Column, Object> key = RequestValues.key(ctx, body.get("key"), violations);
        Map<Column, Object> values =
                new WriteValidator(ctx, WriteValidator.Mode.UPDATE).values(body.get("values"), violations);
        if (!violations.isEmpty()) {
            throw BusinessErrors.validation(violations, false);
        }
        String detail = AuditKeyDetail.of(keyText(ctx, key));
        checkReferences(userId, ctx, Op.UPDATE, values, key, Map.of(), detail, path);
        finish(userId, ctx, Op.UPDATE, execute(ctx, Op.UPDATE, values, key), detail, path);
        return response(ctx);
    }

    public Map<String, Object> delete(long userId, JsonNode body, String path) {
        TableContext ctx = begin(userId, body);
        boolean privileged = ctx.tableEffective().delete();
        if (!ctx.detailAllowed() || ctx.table().view()) {
            rejectOperation(userId, ctx, Op.DELETE, privileged, path);
        }
        if (!privileged) {
            throw BusinessErrors.of(ProblemCodes.ACCESS_DENIED);
        }
        if (!ctx.writeConfigured()) {
            throw BusinessErrors.of(ProblemCodes.BUSINESS_WRITE_NOT_CONFIGURED);
        }
        List<FieldViolation> violations = new ArrayList<>();
        Map<Column, Object> key = RequestValues.key(ctx, body.get("key"), violations);
        if (!violations.isEmpty()) {
            throw BusinessErrors.validation(violations, false);
        }
        String detail = AuditKeyDetail.of(keyText(ctx, key));
        finish(userId, ctx, Op.DELETE, execute(ctx, Op.DELETE, Map.of(), key), detail, path);
        return response(ctx);
    }

    // ---- 対象DB への書き込み（BIZ-046〜BIZ-052） ----

    private void warn(String stage, String reason, Throwable e) {
        SQLException s = e == null ? null : TargetDbErrors.sqlException(e);
        log.atWarn()
                .setMessage("対象DB への書き込みに失敗しました")
                .addKeyValue("purpose", "WRITE")
                .addKeyValue("stage", stage)
                .addKeyValue("reason", reason)
                .addKeyValue("sqlState", s == null ? null : s.getSQLState())
                .addKeyValue("vendorCode", s == null ? null : s.getErrorCode())
                .addKeyValue("exceptionClass", e == null ? null : e.getClass().getName())
                .log();
    }

    private static Executed failed(String code) {
        return new Executed(null, BusinessErrors.of(code), AuditResult.FAILURE);
    }

    private static Executed failed(String code, List<FieldViolation> violations) {
        return new Executed(null, BusinessErrors.conflict(code, violations), AuditResult.FAILURE);
    }

    private int timeout() {
        return (int)
                Math.max(1, settings.timeout(TargetDbSettings.Purpose.WRITE).getSeconds());
    }

    /** 主キーの条件（WHERE の後ろ）と、その値を params に足す。 */
    private static String keyCondition(SqlDialect d, Map<Column, Object> key, List<Object[]> params) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Column, Object> e : key.entrySet()) {
            ValueType vt = e.getKey().type().valueType();
            parts.add(d.compareExpr(null, e.getKey().name(), vt) + " = ?");
            params.add(new Object[] {vt, d.compareValue(vt, e.getValue())});
        }
        return String.join(" AND ", parts);
    }

    private PreparedStatement prepare(Connection c, String sql, List<Object[]> params, SqlDialect d)
            throws SQLException {
        PreparedStatement ps = c.prepareStatement(sql);
        try {
            ps.setQueryTimeout(timeout());
            int i = 1;
            for (Object[] p : params) {
                d.bind(ps, i++, (ValueType) p[0], p[1]);
            }
            return ps;
        } catch (SQLException | RuntimeException e) {
            ps.close();
            throw e;
        }
    }

    /** 列ごとに「同じ値の行があるか」を1文で確かめ、当たった列を返す（BIZ-049）。 */
    private List<Column> duplicates(
            Connection c,
            SqlDialect d,
            String table,
            List<Column> columns,
            Map<Column, Object> values,
            Map<Column, Object> self)
            throws SQLException {
        if (columns.isEmpty()) {
            return List.of();
        }
        List<Object[]> params = new ArrayList<>();
        List<String> selects = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
            Column col = columns.get(i);
            ValueType vt = col.type().valueType();
            String sql = "(SELECT 1 FROM " + table + " WHERE " + d.compareExpr(null, col.name(), vt) + " = ?";
            params.add(new Object[] {vt, d.compareValue(vt, values.get(col))});
            if (!self.isEmpty()) {
                sql += " AND NOT (" + keyCondition(d, self, params) + ")";
            }
            selects.add(sql + " LIMIT 1) AS c" + i);
        }
        List<Column> hits = new ArrayList<>();
        try (PreparedStatement ps = prepare(c, "SELECT " + String.join(", ", selects), params, d);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            for (int i = 0; i < columns.size(); i++) {
                if (rs.getObject(i + 1) != null) {
                    hits.add(columns.get(i));
                }
            }
        }
        return hits;
    }

    /** 送った値を含む外部キーのうち、参照先に行が無いものの最初のカラム（BIZ-050）。 */
    private List<String> missingReferences(Connection c, SqlDialect d, TableContext ctx, Map<Column, Object> values)
            throws SQLException {
        Map<String, Column> sent = new LinkedHashMap<>();
        for (Map.Entry<Column, Object> e : values.entrySet()) {
            if (e.getValue() != null) {
                sent.put(e.getKey().name(), e.getKey());
            }
        }
        DslModel.SchemaDef schema = ctx.model().schemas().get(ctx.schemaName());
        List<Object[]> params = new ArrayList<>();
        List<String> selects = new ArrayList<>();
        List<String> firstColumns = new ArrayList<>();
        for (DslModel.ForeignKey fk : ctx.table().foreignKeys()) {
            if (!sent.keySet().containsAll(fk.columns()) || !schema.tables().containsKey(fk.referencedTable())) {
                continue;
            }
            List<String> conds = new ArrayList<>();
            for (int i = 0; i < fk.columns().size(); i++) {
                Column src = sent.get(fk.columns().get(i));
                ValueType vt = src.type().valueType();
                conds.add(d.compareExpr(null, fk.referencedColumns().get(i), vt) + " = ?");
                params.add(new Object[] {vt, d.compareValue(vt, values.get(src))});
            }
            selects.add("(SELECT 1 FROM " + d.table(ctx.schemaName(), fk.referencedTable()) + " WHERE "
                    + String.join(" AND ", conds) + " LIMIT 1) AS c" + selects.size());
            firstColumns.add(fk.columns().get(0));
        }
        List<String> missing = new ArrayList<>();
        if (selects.isEmpty()) {
            return missing;
        }
        try (PreparedStatement ps = prepare(c, "SELECT " + String.join(", ", selects), params, d);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            for (int i = 0; i < selects.size(); i++) {
                if (rs.getObject(i + 1) == null) {
                    missing.add(firstColumns.get(i));
                }
            }
        }
        return missing;
    }

    private static void rollbackQuietly(Connection c) {
        try {
            c.rollback();
        } catch (SQLException | RuntimeException e) {
            // 返すときに捨てる
        }
    }

    private Executed execute(TableContext ctx, Op op, Map<Column, Object> values, Map<Column, Object> key) {
        SqlDialect d = new SqlDialect(settings.product());
        String table = d.table(ctx.schemaName(), ctx.table().name());
        Connection c;
        try {
            c = connections.borrowWrite();
        } catch (SQLException | RuntimeException e) {
            warn("BORROW", TargetDbErrors.classifyWrite(e).name(), e);
            return failed(ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE);
        }
        String stage = "PRECHECK";
        try {
            // 一意の事前の確かめ
            if (op != Op.DELETE) {
                List<Column> unique = new ArrayList<>();
                for (Map.Entry<Column, Object> e : values.entrySet()) {
                    if (e.getKey().rules().unique() && e.getValue() != null) {
                        unique.add(e.getKey());
                    }
                }
                List<Column> hits = duplicates(c, d, table, unique, values, key);
                if (!hits.isEmpty()) {
                    rollbackQuietly(c);
                    return failed(
                            ProblemCodes.BUSINESS_DUPLICATE_VALUE,
                            hits.stream()
                                    .map(h -> FieldViolation.of(h.name(), Reasons.DUPLICATE))
                                    .toList());
                }
            }
            stage = "WRITE";
            Savepoint savepoint = c.setSavepoint();
            Map<String, String> createdKey = null;
            int count;
            try {
                if (op == Op.CREATE) {
                    createdKey = new LinkedHashMap<>();
                    count = insert(c, d, ctx, table, values, createdKey);
                } else {
                    List<Object[]> params = new ArrayList<>();
                    String sql;
                    if (op == Op.UPDATE) {
                        List<String> sets = new ArrayList<>();
                        for (Map.Entry<Column, Object> e : values.entrySet()) {
                            sets.add(d.quote(e.getKey().name()) + " = ?");
                            params.add(new Object[] {e.getKey().type().valueType(), e.getValue()});
                        }
                        sql = "UPDATE " + table + " SET " + String.join(", ", sets) + " WHERE ";
                    } else {
                        sql = "DELETE FROM " + table + " WHERE ";
                    }
                    sql += keyCondition(d, key, params);
                    try (PreparedStatement ps = prepare(c, sql, params, d)) {
                        count = ps.executeUpdate();
                    }
                }
            } catch (SQLException e) {
                return writeFailure(c, d, ctx, op, table, values, key, savepoint, e);
            }
            stage = "READ_RESULT";
            if (op != Op.CREATE && count != 1) {
                stage = "ROLLBACK";
                c.rollback();
                return failed(count == 0 ? ProblemCodes.BUSINESS_ROW_NOT_FOUND : ProblemCodes.BUSINESS_ROW_NOT_UNIQUE);
            }
            stage = "COMMIT";
            try {
                c.commit();
            } catch (SQLException e) {
                if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                    warn(stage, "CONSTRAINT", e);
                    rollbackQuietly(c);
                    return failed(ProblemCodes.BUSINESS_SAVE_REJECTED);
                }
                warn(stage, TargetDbErrors.classifyWrite(e).name(), e);
                connections.evict(c);
                return new Executed(
                        null, BusinessErrors.of(ProblemCodes.BUSINESS_TARGET_DB_TIMEOUT), AuditResult.UNKNOWN);
            }
            return new Executed(
                    createdKey == null || createdKey.isEmpty() ? null : createdKey, null, AuditResult.SUCCESS);
        } catch (SQLException | RuntimeException e) {
            return stageFailure(c, stage, e);
        } finally {
            try {
                c.close();
            } catch (SQLException | RuntimeException e) {
                // 返せなくても応答は変えない
            }
        }
    }

    /** 事前の問い合わせ・巻き戻し・違反の後の確かめの段の失敗。 */
    private Executed stageFailure(Connection c, String stage, Throwable e) {
        TargetDbErrors.Kind kind = TargetDbErrors.classifyWrite(e);
        warn(stage, kind.name(), e);
        rollbackQuietly(c);
        if (kind == TargetDbErrors.Kind.TIMEOUT || kind == TargetDbErrors.Kind.DISCONNECTED) {
            connections.evict(c);
            return failed(ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE);
        }
        if (kind == TargetDbErrors.Kind.CONFLICT) {
            return failed(ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE);
        }
        if (kind == TargetDbErrors.Kind.MISSING_OBJECT) {
            return failed(ProblemCodes.BUSINESS_TARGET_DB_MISMATCH);
        }
        if ("PRECHECK".equals(stage) && kind == TargetDbErrors.Kind.OTHER) {
            throw new TargetDbFailureException();
        }
        return failed(ProblemCodes.BUSINESS_SAVE_REJECTED);
    }

    /** 書き込みの文の失敗（BIZ-051）。 */
    private Executed writeFailure(
            Connection c,
            SqlDialect d,
            TableContext ctx,
            Op op,
            String table,
            Map<Column, Object> values,
            Map<Column, Object> key,
            Savepoint savepoint,
            SQLException e) {
        TargetDbErrors.Kind kind = TargetDbErrors.classifyWrite(e);
        String stage = "ROLLBACK_TO_SAVEPOINT";
        try {
            switch (kind) {
                case UNIQUE -> {
                    c.rollback(savepoint);
                    stage = "INSPECT";
                    // 書く前と同じ1文の確かめ（DSL の unique のカラムで、送った値が NULL でないもの。BIZ-049）
                    List<Column> candidates = new ArrayList<>();
                    for (Map.Entry<Column, Object> v : values.entrySet()) {
                        if (v.getKey().rules().unique() && v.getValue() != null) {
                            candidates.add(v.getKey());
                        }
                    }
                    List<Column> hits = duplicates(c, d, table, candidates, values, key);
                    rollbackQuietly(c);
                    String field = hits.size() == 1 ? hits.get(0).name() : "";
                    return failed(
                            ProblemCodes.BUSINESS_DUPLICATE_VALUE,
                            List.of(FieldViolation.of(field, Reasons.DUPLICATE)));
                }
                case FOREIGN_KEY -> {
                    if (op == Op.DELETE) {
                        rollbackQuietly(c);
                        return failed(ProblemCodes.BUSINESS_SAVE_REJECTED);
                    }
                    c.rollback(savepoint);
                    stage = "INSPECT";
                    List<String> missing = missingReferences(c, d, ctx, values);
                    rollbackQuietly(c);
                    String field = missing.size() == 1 ? missing.get(0) : "";
                    return failed(
                            ProblemCodes.BUSINESS_REFERENCE_NOT_FOUND,
                            List.of(FieldViolation.of(field, Reasons.REFERENCE_NOT_FOUND)));
                }
                case NOT_NULL -> {
                    warn("WRITE", kind.name(), e);
                    rollbackQuietly(c);
                    if (op == Op.CREATE) {
                        return failed(
                                ProblemCodes.BUSINESS_SAVE_REJECTED,
                                List.of(FieldViolation.of("", Reasons.NOT_EDITABLE_NOT_NULL)));
                    }
                    List<String> nulls = values.entrySet().stream()
                            .filter(v -> v.getValue() == null)
                            .map(v -> v.getKey().name())
                            .toList();
                    return failed(
                            ProblemCodes.BUSINESS_SAVE_REJECTED,
                            List.of(FieldViolation.of(nulls.size() == 1 ? nulls.get(0) : "", Reasons.NOT_NULL)));
                }
                case REJECTED -> {
                    warn("WRITE", kind.name(), e);
                    rollbackQuietly(c);
                    return failed(ProblemCodes.BUSINESS_SAVE_REJECTED);
                }
                case MISSING_OBJECT -> {
                    warn("WRITE", kind.name(), e);
                    rollbackQuietly(c);
                    return failed(ProblemCodes.BUSINESS_TARGET_DB_MISMATCH);
                }
                case CONFLICT, TIMEOUT, DISCONNECTED -> {
                    warn("WRITE", kind.name(), e);
                    rollbackQuietly(c);
                    if (kind != TargetDbErrors.Kind.CONFLICT) {
                        connections.evict(c);
                    }
                    return failed(ProblemCodes.BUSINESS_TARGET_DB_UNAVAILABLE);
                }
                default -> {
                    warn("WRITE", kind.name(), e);
                    rollbackQuietly(c);
                    throw new TargetDbFailureException();
                }
            }
        } catch (SQLException | RuntimeException inner) {
            if (inner instanceof TargetDbFailureException t) {
                throw t;
            }
            return stageFailure(c, stage, inner);
        }
    }

    /** INSERT と作った行の主キー（BIZ-046）。分からなければ createdKey を空にする。 */
    private int insert(
            Connection c,
            SqlDialect d,
            TableContext ctx,
            String table,
            Map<Column, Object> values,
            Map<String, String> createdKey)
            throws SQLException {
        List<Object[]> params = new ArrayList<>();
        List<String> cols = new ArrayList<>();
        for (Map.Entry<Column, Object> e : values.entrySet()) {
            cols.add(d.quote(e.getKey().name()));
            params.add(new Object[] {e.getKey().type().valueType(), e.getValue()});
        }
        String sql;
        if (cols.isEmpty()) {
            sql = d.product() == DbProduct.POSTGRESQL
                    ? "INSERT INTO " + table + " DEFAULT VALUES"
                    : "INSERT INTO " + table + " () VALUES ()";
        } else {
            sql = "INSERT INTO " + table + " (" + String.join(", ", cols) + ") VALUES ("
                    + String.join(", ", java.util.Collections.nCopies(cols.size(), "?")) + ")";
        }
        Map<String, Object> sentByName = new LinkedHashMap<>();
        values.forEach((k, v) -> sentByName.put(k.name(), v));
        List<String> pk = ctx.table().primaryKey();
        List<String> unsent =
                pk.stream().filter(p -> !sentByName.containsKey(p)).toList();
        boolean postgres = d.product() == DbProduct.POSTGRESQL;
        PreparedStatement ps;
        if (!unsent.isEmpty() && postgres) {
            ps = c.prepareStatement(sql, unsent.toArray(String[]::new));
        } else if (unsent.size() == 1) {
            ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
        } else {
            ps = c.prepareStatement(sql);
        }
        try (ps) {
            ps.setQueryTimeout(timeout());
            int i = 1;
            for (Object[] p : params) {
                d.bind(ps, i++, (ValueType) p[0], p[1]);
            }
            int count = ps.executeUpdate();
            Map<String, String> generated = new LinkedHashMap<>();
            if (!unsent.isEmpty() && (postgres || unsent.size() == 1)) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        for (int k = 0; k < unsent.size(); k++) {
                            generated.put(unsent.get(k), generatedValue(keys, k + 1, ctx.typeOf(unsent.get(k)), d));
                        }
                    }
                } catch (SQLException | RuntimeException e) {
                    generated.clear();
                }
            }
            if (pk.isEmpty()) {
                return count;
            }
            for (String name : pk) {
                String value =
                        sentByName.containsKey(name) ? ValueCodec.format(sentByName.get(name)) : generated.get(name);
                if (value == null) {
                    createdKey.clear();
                    return count;
                }
                createdKey.put(name, value);
            }
            return count;
        }
    }

    private String generatedValue(ResultSet keys, int index, ColumnType type, SqlDialect d) throws SQLException {
        if (d.product() == DbProduct.POSTGRESQL) {
            return RowValues.read(keys, index, type, d.product());
        }
        BigDecimal v = keys.getBigDecimal(index);
        if (v == null) {
            return null;
        }
        return type.valueType().numeric() ? v.toPlainString() : null;
    }
}
