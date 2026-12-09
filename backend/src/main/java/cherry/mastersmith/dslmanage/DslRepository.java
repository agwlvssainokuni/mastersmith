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

import cherry.mastersmith.common.persistence.DbFailures;
import cherry.mastersmith.common.persistence.JdbcTimes;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.TransactionStatus;

/** DSL のプレビュー（最大1行）と適用の履歴（IDB-013・IDB-014）。 */
@Repository
public class DslRepository {

    /** プレビュー。 */
    public record PreviewRow(
            UUID previewId, byte[] yaml, String dslHash, DslSource source, long placedBy, Instant placedAt) {
        @Override
        public String toString() {
            return "PreviewRow[previewId=" + previewId + "]";
        }
    }

    /** 適用の履歴の版。 */
    public record RevisionRow(
            long sequenceNo,
            UUID revisionId,
            byte[] yaml,
            String dslHash,
            DslSource source,
            long appliedBy,
            Instant appliedAt) {
        @Override
        public String toString() {
            return "RevisionRow[revisionId=" + revisionId + "]";
        }
    }

    private final JdbcClient jdbc;

    public DslRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static UUID uuid(ResultSet rs, String column) throws SQLException {
        Object value = rs.getObject(column);
        return value instanceof UUID u ? u : UUID.fromString(value.toString());
    }

    private static PreviewRow preview(ResultSet rs, boolean withBody) throws SQLException {
        return new PreviewRow(
                uuid(rs, "preview_id"),
                withBody ? rs.getBytes("yaml_bytes") : null,
                rs.getString("dsl_hash"),
                DslSource.valueOf(rs.getString("source")),
                rs.getLong("placed_by_user_id"),
                JdbcTimes.fromDb(rs, "placed_at"));
    }

    private static RevisionRow revision(ResultSet rs, boolean withBody) throws SQLException {
        return new RevisionRow(
                rs.getLong("sequence_no"),
                uuid(rs, "revision_id"),
                withBody ? rs.getBytes("yaml_bytes") : null,
                rs.getString("dsl_hash"),
                DslSource.valueOf(rs.getString("source")),
                rs.getLong("applied_by_user_id"),
                JdbcTimes.fromDb(rs, "applied_at"));
    }

    public Optional<PreviewRow> findPreview(boolean withBody) {
        String columns = withBody ? "*" : "preview_id, dsl_hash, source, placed_by_user_id, placed_at";
        return jdbc.sql("SELECT " + columns + " FROM dsl_previews WHERE preview_slot = 1")
                .query((rs, n) -> preview(rs, withBody))
                .optional();
    }

    /** プレビューを置き換える（あれば更新・無ければ挿入。重なりは更新でやり直す。IDB-013）。 */
    public void placePreview(
            TransactionStatus status,
            UUID previewId,
            byte[] yaml,
            String hash,
            DslSource source,
            long placedBy,
            Instant placedAt) {
        Object[] params = {previewId.toString(), yaml, hash, source.name(), placedBy, JdbcTimes.toDb(placedAt)};
        String update = "UPDATE dsl_previews SET preview_id = CAST(? AS UUID), yaml_bytes = ?, dsl_hash = ?,"
                + " source = ?, placed_by_user_id = ?, placed_at = ? WHERE preview_slot = 1";
        if (jdbc.sql(update).params(params).update() > 0) {
            return;
        }
        Object savepoint = status.createSavepoint();
        try {
            jdbc.sql("INSERT INTO dsl_previews (preview_slot, preview_id, yaml_bytes, dsl_hash, source,"
                            + " placed_by_user_id, placed_at) VALUES (1, CAST(? AS UUID), ?, ?, ?, ?, ?)")
                    .params(params)
                    .update();
            status.releaseSavepoint(savepoint);
        } catch (RuntimeException e) {
            if (!DbFailures.isUniqueViolation(e)) {
                throw e;
            }
            status.rollbackToSavepoint(savepoint);
            jdbc.sql(update).params(params).update();
        }
    }

    /** そのプレビューを消す。消せたら true。 */
    public boolean deletePreview(UUID previewId) {
        return jdbc.sql("DELETE FROM dsl_previews WHERE preview_slot = 1 AND preview_id = CAST(? AS UUID)")
                        .param(previewId.toString())
                        .update()
                > 0;
    }

    /** 排他つきでプレビューを読む（適用）。 */
    public Optional<PreviewRow> lockPreview(UUID previewId) {
        return jdbc.sql("SELECT preview_id, dsl_hash, source, placed_by_user_id, placed_at FROM dsl_previews"
                        + " WHERE preview_slot = 1 AND preview_id = CAST(? AS UUID) FOR UPDATE")
                .param(previewId.toString())
                .query((rs, n) -> preview(rs, false))
                .optional();
    }

    /** プレビューの行を履歴に写す（本文を読み直さない）。 */
    public void copyPreviewToHistory(UUID previewId, UUID revisionId, long appliedBy, Instant appliedAt) {
        jdbc.sql("INSERT INTO dsl_applied_revisions (revision_id, yaml_bytes, dsl_hash, source, applied_by_user_id,"
                        + " applied_at) SELECT CAST(? AS UUID), yaml_bytes, dsl_hash, source, ?, ? FROM dsl_previews"
                        + " WHERE preview_id = CAST(? AS UUID)")
                .params(revisionId.toString(), appliedBy, JdbcTimes.toDb(appliedAt), previewId.toString())
                .update();
    }

    /** 足した順の新しい方から limit 件を残して古い版を消す。 */
    public void trimHistory(int limit) {
        jdbc.sql("DELETE FROM dsl_applied_revisions WHERE sequence_no NOT IN (SELECT sequence_no FROM"
                        + " dsl_applied_revisions ORDER BY sequence_no DESC FETCH FIRST " + limit + " ROWS ONLY)")
                .update();
    }

    /** 適用中の版（適用した日時が最も新しく、同じなら後に足した版）。 */
    public Optional<RevisionRow> findCurrent(boolean withBody) {
        String columns = withBody ? "*" : "sequence_no, revision_id, dsl_hash, source, applied_by_user_id, applied_at";
        return jdbc.sql("SELECT " + columns + " FROM dsl_applied_revisions ORDER BY applied_at DESC, sequence_no DESC"
                        + " FETCH FIRST 1 ROWS ONLY")
                .query((rs, n) -> revision(rs, withBody))
                .optional();
    }

    /** 履歴（足した順の新しい順）。 */
    public List<RevisionRow> history(int limit) {
        return jdbc.sql("SELECT sequence_no, revision_id, dsl_hash, source, applied_by_user_id, applied_at"
                        + " FROM dsl_applied_revisions ORDER BY sequence_no DESC FETCH FIRST " + limit + " ROWS ONLY")
                .query((rs, n) -> revision(rs, false))
                .list();
    }

    public Optional<RevisionRow> findRevision(UUID revisionId) {
        return jdbc.sql("SELECT * FROM dsl_applied_revisions WHERE revision_id = CAST(? AS UUID)")
                .param(revisionId.toString())
                .query((rs, n) -> revision(rs, true))
                .optional();
    }

    /** 利用者のメールアドレス（いなければ空）。 */
    public Optional<String> emailOf(long userId) {
        return jdbc.sql("SELECT email FROM users WHERE user_id = ?")
                .param(userId)
                .query(String.class)
                .optional();
    }
}
