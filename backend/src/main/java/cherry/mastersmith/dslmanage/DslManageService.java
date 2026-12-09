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

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.dsl.DslLoadResult;
import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dslmanage.DslRepository.PreviewRow;
import cherry.mastersmith.dslmanage.DslRepository.RevisionRow;
import cherry.mastersmith.dslmanage.DslViews.AppliedRef;
import cherry.mastersmith.dslmanage.DslViews.DslStatus;
import cherry.mastersmith.dslmanage.DslViews.HistoryEntry;
import cherry.mastersmith.dslmanage.DslViews.Preview;
import cherry.mastersmith.dslmanage.DslViews.PreviewRef;
import cherry.mastersmith.dslmanage.DslViews.UserRef;
import cherry.mastersmith.targetdb.SchemaSnapshot;
import cherry.mastersmith.targetdb.TargetDbException;
import cherry.mastersmith.targetdb.TargetSchemaSource;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** DSL の管理（DSL-070〜089）。 */
@Service
public class DslManageService {

    private final DslRepository repository;
    private final DslLoader loader;
    private final AppliedDsl applied;
    private final TargetSchemaSource targetSchema;
    private final AuditRecorder audit;
    private final DslMetrics metrics;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final int historyLimit;
    private final Semaphore heavy = new Semaphore(1);

    public DslManageService(
            DslRepository repository,
            DslLoader loader,
            AppliedDsl applied,
            TargetSchemaSource targetSchema,
            AuditRecorder audit,
            DslMetrics metrics,
            Clock clock,
            PlatformTransactionManager transactionManager,
            DslProperties properties) {
        this.repository = repository;
        this.loader = loader;
        this.applied = applied;
        this.targetSchema = targetSchema;
        this.audit = audit;
        this.metrics = metrics;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.historyLimit = properties.historyLimit();
    }

    /** 重い処理の許可を待たずに取る。取れなければ 503 DSL_BUSY（DSL-073）。 */
    private <T> T heavy(String operation, Supplier<T> action) {
        if (!heavy.tryAcquire()) {
            metrics.record(operation, "busy", System.nanoTime(), null, null);
            throw new ApiException(ProblemCodes.DSL_BUSY);
        }
        try {
            return action.get();
        } finally {
            heavy.release();
        }
    }

    private UserRef user(long userId) {
        return new UserRef(Long.toString(userId), repository.emailOf(userId).orElse(null));
    }

    private PreviewRef previewRef(PreviewRow p) {
        return new PreviewRef(
                p.previewId().toString(),
                p.dslHash(),
                p.source().name(),
                user(p.placedBy()),
                p.placedAt().toString());
    }

    private AppliedRef appliedRef(RevisionRow r) {
        return new AppliedRef(
                r.revisionId().toString(),
                r.dslHash(),
                r.source().name(),
                user(r.appliedBy()),
                r.appliedAt().toString());
    }

    /** 今の状態（DSL-074）。 */
    public DslStatus status() {
        AppliedDsl.State state = applied.state();
        return new DslStatus(
                repository.findCurrent(false).map(this::appliedRef).orElse(null),
                repository.findPreview(false).map(this::previewRef).orElse(null),
                state.unreadable(),
                state.prunedMenuItems());
    }

    /** プレビューの中身（DSL-075）。 */
    public Preview preview(DisplayLanguage language) {
        return heavy("compare", () -> {
            PreviewRow row = repository
                    .findPreview(true)
                    .orElseThrow(() -> new ApiException(ProblemCodes.DSL_PREVIEW_NOT_FOUND));
            DslLoadResult result = loader.load(row.yaml());
            if (!result.ok()) {
                throw new DslInvalidException(result.errors());
            }
            return previewView(row, result.model(), language, true);
        });
    }

    private Preview previewView(PreviewRow row, DslModel model, DisplayLanguage language, boolean recordCompare) {
        long start = System.nanoTime();
        List<DslWarnings.Warning> warnings;
        String outcome = "success";
        try {
            SchemaSnapshot snapshot = targetSchema.read(TargetSchemaSource.Purpose.COMPARE);
            warnings = DslWarnings.compare(model, snapshot, language);
        } catch (TargetDbException e) {
            warnings = DslWarnings.unavailable(e.reason(), language);
            outcome = "failed";
        }
        if (recordCompare) {
            metrics.record("compare", outcome, start, row.dslHash(), row.source());
        }
        return new Preview(
                row.previewId().toString(),
                row.dslHash(),
                row.source().name(),
                user(row.placedBy()),
                row.placedAt().toString(),
                DslSummary.of(model),
                DslDiff.of(model, applied.model().orElse(null)),
                warnings);
    }

    /** 投入（DSL-076）。 */
    public Preview submit(long actorId, DslSource source, BodyReader reader, DisplayLanguage language) {
        return heavy("submit", () -> {
            long start = System.nanoTime();
            byte[] body = reader.read();
            DslLoadResult result = loader.load(body);
            if (!result.ok()) {
                audit.record(AuditEvent.builder(AuditEventType.DSL_SUBMISSION_REJECTED, AuditResult.FAILURE)
                        .actorUserId(actorId)
                        .dsl(result.hash(), source.name())
                        .rejectionKind(result.firstErrorKind().name()));
                metrics.record("submit", "rejected", start, result.hash(), source);
                throw new DslInvalidException(result.errors());
            }
            PreviewRow row = place(actorId, source, body, result.hash(), AuditEventType.DSL_SUBMITTED);
            metrics.record("submit", "success", start, result.hash(), source);
            return previewView(row, result.model(), language, false);
        });
    }

    /** 要求の本文を読む（許可を取った後に読む）。 */
    @FunctionalInterface
    public interface BodyReader {
        byte[] read();
    }

    /** 大きさで断った投入の監査（DSL-072）。 */
    public void rejectedBySize(Long actorId, String sourceParam) {
        String source = "UPLOAD".equals(sourceParam) || "PASTE".equals(sourceParam) ? sourceParam : null;
        audit.record(AuditEvent.builder(AuditEventType.DSL_SUBMISSION_REJECTED, AuditResult.FAILURE)
                .actorUserId(actorId)
                .dsl(null, source)
                .rejectionKind("SIZE_LIMIT"));
        metrics.record("submit", "rejected", System.nanoTime(), null, null);
    }

    private PreviewRow place(long actorId, DslSource source, byte[] body, String hash, AuditEventType type) {
        UUID previewId = UUID.randomUUID();
        Instant now = clock.instant();
        tx.executeWithoutResult(status -> {
            repository.placePreview(status, previewId, body, hash, source, actorId, now);
            audit.record(AuditEvent.builder(type, AuditResult.SUCCESS)
                    .actorUserId(actorId)
                    .dsl(hash, source.name()));
        });
        return new PreviewRow(previewId, body, hash, source, actorId, now);
    }

    /** 既定の DSL の生成（DSL-079）。 */
    public Preview generate(long actorId, DisplayLanguage language) {
        return heavy("generate", () -> {
            long start = System.nanoTime();
            SchemaSnapshot snapshot;
            try {
                snapshot = targetSchema.read(TargetSchemaSource.Purpose.GENERATE);
            } catch (TargetDbException e) {
                metrics.record("generate", "failed", start, null, DslSource.GENERATED);
                throw new ApiException(
                        e.reason() == TargetDbException.Reason.UNCONFIGURED
                                ? ProblemCodes.TARGET_DB_UNCONFIGURED
                                : ProblemCodes.TARGET_DB_UNAVAILABLE);
            }
            byte[] bytes;
            DslLoadResult result;
            try {
                bytes = DslGenerator.generate(snapshot);
                result = loader.load(bytes);
                if (!result.ok()) {
                    throw new IllegalStateException("generated DSL is invalid");
                }
            } catch (RuntimeException e) {
                metrics.record("generate", "failed", start, null, DslSource.GENERATED);
                throw e;
            }
            PreviewRow row = place(actorId, DslSource.GENERATED, bytes, result.hash(), AuditEventType.DSL_GENERATED);
            metrics.record("generate", "success", start, result.hash(), DslSource.GENERATED);
            return previewView(row, result.model(), language, false);
        });
    }

    /** プレビューの破棄（DSL-078）。 */
    public void discard(long actorId) {
        long start = System.nanoTime();
        Optional<PreviewRow> discarded = tx.execute(status -> {
            Optional<PreviewRow> row = repository.findPreview(false);
            if (row.isEmpty() || !repository.deletePreview(row.get().previewId())) {
                return Optional.<PreviewRow>empty();
            }
            audit.record(AuditEvent.builder(AuditEventType.DSL_PREVIEW_DISCARDED, AuditResult.SUCCESS)
                    .actorUserId(actorId)
                    .dsl(row.get().dslHash(), row.get().source().name()));
            return row;
        });
        if (discarded.isEmpty()) {
            metrics.record("discard", "rejected", start, null, null);
            throw new ApiException(ProblemCodes.DSL_PREVIEW_NOT_FOUND);
        }
        metrics.record(
                "discard",
                "success",
                start,
                discarded.get().dslHash(),
                discarded.get().source());
    }

    /** プレビューの本文（ダウンロード）。 */
    public PreviewRow previewBody() {
        return repository.findPreview(true).orElseThrow(() -> new ApiException(ProblemCodes.DSL_PREVIEW_NOT_FOUND));
    }

    /** 適用中の版の本文（ダウンロード）。 */
    public RevisionRow appliedBody() {
        return repository.findCurrent(true).orElseThrow(() -> new ApiException(ProblemCodes.DSL_APPLIED_NOT_FOUND));
    }

    /** 適用（DSL-081）。 */
    public DslStatus apply(long actorId, UUID previewId) {
        long start = System.nanoTime();
        Optional<PreviewRow> current = repository.findPreview(true);
        if (current.isEmpty() || !current.get().previewId().equals(previewId)) {
            metrics.record("apply", "rejected", start, null, null);
            throw new ApiException(ProblemCodes.DSL_PREVIEW_CHANGED);
        }
        DslLoadResult result = loader.load(current.get().yaml());
        if (!result.ok()) {
            metrics.record(
                    "apply",
                    "rejected",
                    start,
                    current.get().dslHash(),
                    current.get().source());
            throw new DslInvalidException(result.errors());
        }
        Instant now = clock.instant();
        UUID revisionId = UUID.randomUUID();
        PreviewRow appliedRow = tx.execute(status -> {
            Optional<PreviewRow> locked = repository.lockPreview(previewId);
            if (locked.isEmpty() || !locked.get().dslHash().equals(result.hash())) {
                return null;
            }
            repository.copyPreviewToHistory(previewId, revisionId, actorId, now);
            repository.deletePreview(previewId);
            repository.trimHistory(historyLimit);
            audit.record(AuditEvent.builder(AuditEventType.DSL_APPLIED, AuditResult.SUCCESS)
                    .actorUserId(actorId)
                    .dsl(locked.get().dslHash(), locked.get().source().name()));
            return locked.get();
        });
        if (appliedRow == null) {
            metrics.record("apply", "rejected", start, null, null);
            throw new ApiException(ProblemCodes.DSL_PREVIEW_CHANGED);
        }
        applied.replace(new AppliedDsl.State(result.model(), result.hash(), false, 0, revisionId.toString()));
        metrics.record("apply", "success", start, result.hash(), appliedRow.source());
        return status();
    }

    /** 履歴（DSL-082）。 */
    public List<HistoryEntry> history() {
        Optional<RevisionRow> current = repository.findCurrent(false);
        return repository.history(historyLimit).stream()
                .map(r -> new HistoryEntry(
                        r.revisionId().toString(),
                        r.dslHash(),
                        r.source().name(),
                        user(r.appliedBy()),
                        r.appliedAt().toString(),
                        current.isPresent() && current.get().revisionId().equals(r.revisionId())))
                .toList();
    }

    /** 履歴からの戻し（DSL-083）。 */
    public Preview restore(long actorId, UUID revisionId, DisplayLanguage language) {
        return heavy("restore", () -> {
            long start = System.nanoTime();
            RevisionRow revision = repository.findRevision(revisionId).orElseThrow(() -> {
                metrics.record("restore", "rejected", start, null, DslSource.RESTORE);
                return new ApiException(ProblemCodes.DSL_REVISION_NOT_FOUND);
            });
            DslLoadResult result = loader.load(revision.yaml());
            if (!result.ok()) {
                metrics.record("restore", "rejected", start, revision.dslHash(), DslSource.RESTORE);
                throw new DslInvalidException(result.errors());
            }
            PreviewRow row =
                    place(actorId, DslSource.RESTORE, revision.yaml(), result.hash(), AuditEventType.DSL_SUBMITTED);
            metrics.record("restore", "success", start, result.hash(), DslSource.RESTORE);
            return previewView(row, result.model(), language, false);
        });
    }
}
