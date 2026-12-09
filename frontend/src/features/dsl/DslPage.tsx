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

import {
  Alert,
  Badge,
  Button,
  Card,
  RadioGroup,
  Switch,
  Tabs,
  Textarea,
  Tooltip,
  useToast,
} from 'make-you-chic-ui'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { ConfirmDialog, Mark, NoticeBar, type Notice } from '../../shared/admin/adminParts'
import { dispositionName, saveBlob } from '../../shared/admin/download'
import { api, apiResponse, type ApiResult } from '../../shared/api/apiClient'
import { Time, useMinuteText } from '../../shared/ui/Time'

interface UserRef {
  userId: string
  email: string | null
}
interface Ref {
  dslHash: string
  source: string
  by: UserRef | null
  at: string
}
interface Status {
  applied: (Ref & { revisionId: string }) | null
  preview: (Ref & { previewId: string }) | null
  appliedUnreadable: boolean
  prunedMenuItems: number
}
interface Label {
  ja: string | null
  en: string | null
}
interface MenuNode {
  label: Label
  table: { schema: string; name: string } | null
  children: MenuNode[]
}
interface Change {
  name: string
  change: string
}
interface ColumnDiff extends Change {
  changedItems: string[]
}
interface TableDiff extends Change {
  columns: ColumnDiff[]
}
interface SchemaDiff extends Change {
  label: Label
  tables: TableDiff[]
}
interface Preview extends Ref {
  previewId: string
  summary: {
    schemaCount: number
    tableCount: number
    viewCount: number
    columnCount: number
    menuTree: MenuNode[]
    missingDisplayNames: { path: string; language: string }[]
    missingDisplayNameTotal: number
  }
  diff: { appliedExists: boolean; schemas: SchemaDiff[] }
  warnings: { kind: string; path: string; message: string }[]
}
interface HistoryEntry extends Ref {
  revisionId: string
  current: boolean
}
interface DslErr {
  kind: string
  line: number | null
  column: number | null
  path: string | null
  message: string
}
interface ErrorList {
  total: number
  errors: DslErr[]
}

type Confirm =
  | { kind: 'replace'; action: 'generate' | 'upload' | 'restore'; run: () => void }
  | { kind: 'apply' }
  | { kind: 'discard' }

const MAX_BYTES = 10_485_760
const MENU_DEPTH = 8

function short(hash: string) {
  return hash.substring(0, 12)
}

function counts(changes: string[]) {
  return {
    added: changes.filter((c) => c === 'ADDED').length,
    removed: changes.filter((c) => c === 'REMOVED').length,
    changed: changes.filter((c) => c === 'CHANGED').length,
  }
}

/** DSL の管理（UI-750〜UI-760）。 */
export function DslPage() {
  const { t } = useI18n()
  const minuteText = useMinuteText()
  const toast = useToast()
  const [tab, setTab] = useState(0)
  const [status, setStatus] = useState<Status | null>(null)
  const [preview, setPreview] = useState<
    | { state: 'loading' }
    | { state: 'none' }
    | { state: 'invalid'; errors: ErrorList }
    | { state: 'ready'; data: Preview }
  >({ state: 'loading' })
  const [history, setHistory] = useState<HistoryEntry[] | null | 'failed'>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [latestAction, setLatestAction] = useState(false)
  const [progress, setProgress] = useState('')
  const [busy, setBusy] = useState(false)
  const [confirm, setConfirm] = useState<Confirm | null>(null)
  const [uploadErrors, setUploadErrors] = useState<ErrorList | null>(null)
  const [historyErrors, setHistoryErrors] = useState<ErrorList | null>(null)
  // 投入のタブの入力（タブを切り替えても残す。UI-755）
  const [upload, setUpload] = useState<UploadInput>({ mode: 'file', file: null, text: '' })
  const seq = useRef(0)
  const historySeq = useRef(0)
  const tabRef = useRef(tab)
  const previewHeading = useRef<HTMLHeadingElement>(null)

  const loadHistory = useCallback(() => {
    const id = ++historySeq.current
    setHistory(null)
    void api<HistoryEntry[]>('GET', '/api/admin/dsl/history').then((r) => {
      // 前の要求より後に出した要求の応答だけを使う（UI-751）
      if (id === historySeq.current) setHistory(r.ok ? r.data : 'failed')
    })
  }, [])
  /** 今の状態とプレビューを読み直す。履歴のタブを開いていれば履歴も読み直す（UI-751）。 */
  const load = useCallback(() => {
    const id = ++seq.current
    void api<Status>('GET', '/api/admin/dsl/status').then((r) => {
      if (id === seq.current && r.ok) setStatus(r.data)
    })
    void api<Preview>('GET', '/api/admin/dsl/preview').then((r) => {
      if (id !== seq.current) return
      if (r.ok) setPreview({ state: 'ready', data: r.data })
      else if (r.problem.code === 'DSL_INVALID')
        setPreview({ state: 'invalid', errors: toErrors(r) })
      else setPreview({ state: 'none' })
    })
    if (tabRef.current === 2) loadHistory()
  }, [loadHistory])

  useEffect(() => {
    tabRef.current = tab
  }, [tab])
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => load(), [])
  useEffect(() => {
    if (tab === 2) loadHistory()
  }, [tab, loadHistory])

  const errorText = (r: ApiResult<unknown>): string => {
    if (r.ok) return ''
    if (r.networkError) return t('dsl.err.network')
    const key = `dsl.err.${r.problem.code}`
    const text = t(key)
    if (text !== key) return text
    return r.status >= 500 ? t('dsl.err.server') : t('dsl.err.client')
  }

  const run = async (
    label: string,
    request: () => Promise<ApiResult<unknown>>,
    done: string,
    onInvalid?: (e: ErrorList) => void,
  ): Promise<boolean> => {
    setBusy(true)
    setProgress(t(label))
    setNotice(null)
    setLatestAction(false)
    const r = await request()
    setBusy(false)
    setProgress('')
    if (r.ok) {
      toast.show({ message: t(done), variant: 'success' })
      load()
      return true
    }
    if (r.status === 403) return false
    if (r.problem.code === 'DSL_INVALID' && onInvalid) {
      onInvalid(toErrors(r))
      load()
      return false
    }
    setNotice({ variant: 'danger', text: errorText(r) })
    if (r.problem.code !== 'DSL_BUSY') load()
    return false
  }

  const withReplace = (action: 'generate' | 'upload' | 'restore', next: () => void) => {
    if (status?.preview) setConfirm({ kind: 'replace', action, run: next })
    else next()
  }

  const generate = () =>
    withReplace('generate', async () => {
      if (
        await run(
          'dsl.progress.generate',
          () => api('POST', '/api/admin/dsl/preview/generate'),
          'dsl.generated',
        )
      ) {
        setTab(0)
        window.setTimeout(() => previewHeading.current?.focus(), 0)
      }
    })

  const apply = async () => {
    if (preview.state !== 'ready') return
    setConfirm(null)
    setBusy(true)
    setProgress(t('dsl.progress.apply'))
    setNotice(null)
    setLatestAction(false)
    const r = await api('POST', '/api/admin/dsl/apply', { previewId: preview.data.previewId })
    setBusy(false)
    setProgress('')
    if (r.ok) {
      toast.show({ message: t('dsl.appliedToast'), variant: 'success' })
      load()
      return
    }
    if (r.status === 409) {
      const s = await api<Status>('GET', '/api/admin/dsl/status')
      if (s.ok && s.data.preview) {
        setNotice({ variant: 'warning', text: t('dsl.err.replaced') })
        setLatestAction(true)
      } else {
        setNotice({ variant: 'warning', text: t('dsl.err.discardedByOther') })
        load()
      }
      return
    }
    if (r.status === 403) return
    if (r.problem.code === 'DSL_INVALID') {
      // 保存したプレビューが今の書式で読めない（UI-754）。誤りの一覧に切り替える
      setPreview({ state: 'invalid', errors: toErrors(r) })
      setTab(0)
      load()
      return
    }
    setNotice({ variant: 'danger', text: errorText(r) })
    if (r.problem.code !== 'DSL_BUSY') load()
  }

  const discard = async () => {
    setConfirm(null)
    await run(
      'dsl.progress.discard',
      () => api('DELETE', '/api/admin/dsl/preview'),
      'dsl.discarded',
    )
  }

  const download = async (path: string) => {
    const response = await apiResponse('GET', path)
    if (!response) {
      setNotice({ variant: 'danger', text: t('dsl.err.network') })
      return
    }
    if (!response.ok) {
      if (response.status === 403 || response.status === 401) return
      const code = await problemCode(response)
      if (code === 'DSL_PREVIEW_NOT_FOUND' || code === 'DSL_APPLIED_NOT_FOUND') {
        // 無い（404）の後は今の状態と開いているタブを読み直す（UI-751）
        setNotice({ variant: 'danger', text: t(`dsl.err.${code}`) })
        load()
        return
      }
      setNotice({
        variant: 'danger',
        text: response.status >= 500 ? t('dsl.err.server') : t('dsl.err.client'),
      })
      return
    }
    const { star, plain } = dispositionName(response.headers.get('Content-Disposition'))
    saveBlob(await response.blob(), star ?? plain ?? 'dsl.yaml')
  }

  return (
    <section className="ms-page">
      <h1>{t('dsl.heading')}</h1>
      <StatusCard status={status} busy={busy} onGenerate={generate} />
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      {latestAction && (
        <div>
          <Button
            variant="secondary"
            onClick={() => {
              setLatestAction(false)
              setNotice(null)
              load()
              setTab(0)
            }}
          >
            {t('dsl.err.showLatest')}
          </Button>
        </div>
      )}
      <div className="ms-visually-hidden" aria-live="polite">
        {progress}
      </div>
      <Tabs
        aria-label={t('dsl.tabs')}
        activeIndex={tab}
        onChange={setTab}
        items={[
          {
            label: t('dsl.tab.preview'),
            content: (
              <PreviewTab
                ref={previewHeading}
                preview={preview}
                busy={busy}
                onGenerate={generate}
                onToUpload={() => setTab(1)}
                onDownload={() => void download('/api/admin/dsl/preview/download')}
                onDiscard={() => setConfirm({ kind: 'discard' })}
                onApply={() => setConfirm({ kind: 'apply' })}
              />
            ),
          },
          {
            label: t('dsl.tab.upload'),
            content: (
              <UploadTab
                busy={busy}
                errors={uploadErrors}
                input={upload}
                onInput={setUpload}
                onSubmit={(text, source) =>
                  withReplace('upload', async () => {
                    setUploadErrors(null)
                    const ok = await run(
                      'dsl.progress.upload',
                      () =>
                        api('POST', `/api/admin/dsl/preview?source=${source}`, text, {
                          'Content-Type': 'application/yaml',
                        }),
                      'dsl.uploaded',
                      setUploadErrors,
                    )
                    if (ok) setTab(0)
                  })
                }
              />
            ),
          },
          {
            label: t('dsl.tab.history'),
            content: (
              <HistoryTab
                history={history}
                busy={busy}
                errors={historyErrors}
                onReload={loadHistory}
                onDownloadApplied={() => void download('/api/admin/dsl/applied/download')}
                onRestore={(entry) =>
                  withReplace('restore', async () => {
                    setHistoryErrors(null)
                    const ok = await run(
                      'dsl.progress.restore',
                      () =>
                        api(
                          'POST',
                          `/api/admin/dsl/history/${encodeURIComponent(entry.revisionId)}/restore`,
                        ),
                      'dsl.restored',
                      setHistoryErrors,
                    )
                    if (ok) setTab(0)
                  })
                }
              />
            ),
          },
        ]}
      />
      {confirm?.kind === 'replace' && status?.preview && (
        <ConfirmDialog
          open
          title={t('dsl.confirm.replaceTitle')}
          confirmLabel={t('dsl.confirm.replace')}
          busy={false}
          onCancel={() => setConfirm(null)}
          onConfirm={() => {
            const next = confirm.run
            setConfirm(null)
            next()
          }}
        >
          <p>
            {t(
              `dsl.confirm.replace${confirm.action[0].toUpperCase()}${confirm.action.substring(1)}`,
            )}
          </p>
          <p>
            {t('dsl.confirm.current', {
              source: t(`dsl.source.${status.preview.source}`),
              by: status.preview.by?.email ?? t('dsl.unknownUser'),
              at: minuteText(status.preview.at),
            })}
          </p>
        </ConfirmDialog>
      )}
      {confirm?.kind === 'apply' && preview.state === 'ready' && (
        <ConfirmDialog
          open
          title={t('dsl.confirm.applyTitle')}
          confirmLabel={t('dsl.apply')}
          busy={busy}
          onCancel={() => setConfirm(null)}
          onConfirm={() => void apply()}
        >
          <p>{t('dsl.confirm.applyBody')}</p>
          <ApplySummary preview={preview.data} />
        </ConfirmDialog>
      )}
      {confirm?.kind === 'discard' && (
        <ConfirmDialog
          open
          title={t('dsl.confirm.discardTitle')}
          confirmLabel={t('dsl.discard')}
          danger
          busy={busy}
          onCancel={() => setConfirm(null)}
          onConfirm={() => void discard()}
        >
          <p>{t('dsl.confirm.discardBody')}</p>
        </ConfirmDialog>
      )}
    </section>
  )
}

/** 失敗の応答の `code` を読む（読めなければ undefined）。 */
async function problemCode(response: Response): Promise<string | undefined> {
  try {
    const body: unknown = await response.clone().json()
    if (body && typeof body === 'object' && 'code' in body && typeof body.code === 'string')
      return body.code
  } catch {
    // 本文が JSON でない
  }
  return undefined
}

function toErrors(r: ApiResult<unknown>): ErrorList {
  if (r.ok) return { total: 0, errors: [] }
  const errors = Array.isArray(r.problem.errors) ? (r.problem.errors as DslErr[]) : []
  const total = typeof r.problem.total === 'number' ? r.problem.total : errors.length
  return { total, errors }
}

function Hash({ hash }: { hash: string }) {
  return (
    <Tooltip content={hash}>
      <span tabIndex={0}>
        <span aria-hidden="true">{short(hash)}</span>
        <span className="ms-visually-hidden">{hash}</span>
      </span>
    </Tooltip>
  )
}

function StatusCard({
  status,
  busy,
  onGenerate,
}: {
  status: Status | null
  busy: boolean
  onGenerate: () => void
}) {
  const { t } = useI18n()
  const row = (ref: Ref | null, byKey: string, emptyKey: string) =>
    ref ? (
      <dl className="ms-status-dl">
        <dt>{t('dsl.hash')}</dt>
        <dd>
          <Hash hash={ref.dslHash} />
        </dd>
        <dt>{t('dsl.sourceLabel')}</dt>
        <dd>{t(`dsl.source.${ref.source}`)}</dd>
        <dt>{t(byKey)}</dt>
        <dd>{ref.by?.email ?? t('dsl.unknownUser')}</dd>
        <dt>{t('dsl.at')}</dt>
        <dd>
          <Time value={ref.at} />
        </dd>
      </dl>
    ) : (
      <p>{t(emptyKey)}</p>
    )
  return (
    <Card className="ms-status-card">
      <h2>{t('dsl.status')}</h2>
      {status?.appliedUnreadable && (
        <Alert variant="warning" title={t('dsl.unreadableTitle')}>
          {t('dsl.unreadableBody')}
        </Alert>
      )}
      {status && status.prunedMenuItems > 0 && (
        <Alert variant="warning" title={t('dsl.prunedTitle')}>
          {t('dsl.prunedBody', { n: status.prunedMenuItems, depth: MENU_DEPTH })}
        </Alert>
      )}
      <div className="ms-status-grid">
        <div>
          <h3>{t('dsl.applied')}</h3>
          {row(status?.applied ?? null, 'dsl.appliedBy', 'dsl.noApplied')}
        </div>
        <div>
          <h3>{t('dsl.preview')}</h3>
          {row(status?.preview ?? null, 'dsl.placedBy', 'dsl.noPreview')}
        </div>
      </div>
      <div>
        <Button
          variant="secondary"
          loading={busy}
          aria-disabled={busy}
          onClick={() => !busy && onGenerate()}
        >
          {t('dsl.generate')}
        </Button>
      </div>
    </Card>
  )
}

function ErrorTable({ list }: { list: ErrorList }) {
  const { t } = useI18n()
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => ref.current?.focus(), [list])
  const single =
    list.total === 1 &&
    ['SIZE_LIMIT', 'DEPTH_LIMIT', 'ALIAS_LIMIT', 'FORBIDDEN_TAG', 'UNSUPPORTED_VERSION'].includes(
      list.errors[0]?.kind,
    )
  const kindText = (k: string) => {
    const key = `dsl.kind.${k}`
    const text = t(key)
    return text === key ? k : text
  }
  return (
    <div className="ms-page">
      <div ref={ref} tabIndex={-1} role="alert">
        <Alert variant="warning">
          {single ? t('dsl.errors.single') : t('dsl.errors.count', { n: list.total })}
        </Alert>
      </div>
      <div className="ms-scroll" role="region" tabIndex={0} aria-label={t('dsl.errors.region')}>
        <table className="ms-simple-table">
          <thead>
            <tr>
              {['line', 'column', 'path', 'kind', 'message'].map((c) => (
                <th key={c} scope="col">
                  {t(`dsl.errors.col.${c}`)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {list.errors.map((e, i) => (
              <tr key={i}>
                <td>
                  <Mark>{e.line ?? null}</Mark>
                </td>
                <td>
                  <Mark>{e.column ?? null}</Mark>
                </td>
                <td className="ms-wrap">
                  <Mark>{e.path || null}</Mark>
                </td>
                <td>{kindText(e.kind)}</td>
                <td className="ms-wrap">{e.message}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {list.total > list.errors.length && (
        <p>
          {t('dsl.errors.more', { n: list.errors.length, rest: list.total - list.errors.length })}
        </p>
      )}
    </div>
  )
}

function ApplySummary({ preview }: { preview: Preview }) {
  const { t } = useI18n()
  const schemas = counts(preview.diff.schemas.map((s) => s.change))
  const tables = counts(preview.diff.schemas.flatMap((s) => s.tables.map((x) => x.change)))
  const columns = counts(
    preview.diff.schemas.flatMap((s) => s.tables.flatMap((x) => x.columns.map((c) => c.change))),
  )
  const mismatches = preview.warnings.filter((w) => !w.kind.startsWith('TARGET_')).length
  return (
    <>
      <h3>{t('dsl.confirm.applyDiff')}</h3>
      <ul>
        <li>{t('dsl.confirm.applyDiffSchemas', { counts: t('dsl.diff.counts', schemas) })}</li>
        <li>{t('dsl.confirm.applyDiffTables', { counts: t('dsl.diff.counts', tables) })}</li>
        <li>{t('dsl.confirm.applyDiffColumns', { counts: t('dsl.diff.counts', columns) })}</li>
      </ul>
      <h3>{t('dsl.confirm.applyWarn')}</h3>
      <p>
        {mismatches > 0
          ? t('dsl.confirm.applyWarnCount', { n: mismatches })
          : t('dsl.confirm.applyWarnNone')}
      </p>
    </>
  )
}

interface PreviewTabProps {
  preview:
    | { state: 'loading' }
    | { state: 'none' }
    | { state: 'invalid'; errors: ErrorList }
    | { state: 'ready'; data: Preview }
  busy: boolean
  onGenerate: () => void
  onToUpload: () => void
  onDownload: () => void
  onDiscard: () => void
  onApply: () => void
  ref: React.Ref<HTMLHeadingElement>
}

function PreviewTab({
  preview,
  busy,
  onGenerate,
  onToUpload,
  onDownload,
  onDiscard,
  onApply,
  ref,
}: PreviewTabProps) {
  const { t, language } = useI18n()
  const [showAll, setShowAll] = useState(false)
  const [showMissing, setShowMissing] = useState(false)
  if (preview.state === 'loading') return <p role="status">{t('app.loading')}</p>
  if (preview.state === 'none') {
    return (
      <div className="ms-page">
        <h2 ref={ref} tabIndex={-1}>
          {t('dsl.noPreview')}
        </h2>
        <p>{t('dsl.emptyPreview')}</p>
        <div className="ms-actions">
          <Button variant="primary" aria-disabled={busy} onClick={() => !busy && onGenerate()}>
            {t('dsl.generate')}
          </Button>
          <Button variant="secondary" onClick={onToUpload}>
            {t('dsl.toUpload')}
          </Button>
        </div>
      </div>
    )
  }
  if (preview.state === 'invalid') {
    return (
      <div className="ms-page">
        <h2 ref={ref} tabIndex={-1}>
          {t('dsl.previewInvalidTitle')}
        </h2>
        <p>{t('dsl.previewInvalidBody')}</p>
        <ErrorTable list={preview.errors} />
        <div className="ms-actions">
          <Button variant="secondary" onClick={onDownload}>
            {t('dsl.download')}
          </Button>
          <Button variant="danger" onClick={onDiscard}>
            {t('dsl.discard')}
          </Button>
        </div>
      </div>
    )
  }
  const p = preview.data
  const label = (l: Label | null) => l?.[language] || l?.[language === 'ja' ? 'en' : 'ja'] || ''
  const notCompared = p.warnings.some((w) => w.kind.startsWith('TARGET_'))
  const mismatches = p.warnings.filter((w) => !w.kind.startsWith('TARGET_'))
  const all = counts(p.diff.schemas.flatMap((s) => s.tables.map((x) => x.change)))
  const anyDiff = p.diff.schemas.some(
    (s) => s.change !== 'UNCHANGED' || s.tables.some((x) => x.change !== 'UNCHANGED'),
  )
  const warnKinds = [
    'TARGET_UNCONFIGURED',
    'TARGET_UNAVAILABLE',
    'TABLE_MISSING',
    'COLUMN_MISSING',
    'TYPE_MISMATCH',
    'SCHEMA_MISMATCH',
  ]
  return (
    <div className="ms-page">
      <h2 ref={ref} tabIndex={-1}>
        {t('dsl.preview')}
      </h2>
      <Alert variant="success">
        {t('dsl.valid')}
        {notCompared && <> {t('dsl.notCompared')}</>}
        {mismatches.length > 0 && <> {t('dsl.mismatchCount', { n: mismatches.length })}</>}
      </Alert>
      <h3>{t('dsl.summary')}</h3>
      <ul>
        <li>{t('dsl.summary.schemas', { n: p.summary.schemaCount })}</li>
        <li>{t('dsl.summary.tables', { n: p.summary.tableCount, views: p.summary.viewCount })}</li>
        <li>{t('dsl.summary.columns', { n: p.summary.columnCount })}</li>
        <li>
          {t('dsl.summary.missing', { n: p.summary.missingDisplayNameTotal })}{' '}
          {p.summary.missingDisplayNameTotal > 0 && (
            <Button
              size="sm"
              variant="ghost"
              aria-expanded={showMissing}
              onClick={() => setShowMissing(!showMissing)}
            >
              {t('dsl.summary.showMissing')}
            </Button>
          )}
        </li>
      </ul>
      {showMissing && (
        <div
          className="ms-scroll"
          role="region"
          tabIndex={0}
          aria-label={t('dsl.summary.showMissing')}
        >
          <table className="ms-simple-table">
            <thead>
              <tr>
                <th scope="col">{t('dsl.summary.missingCol.path')}</th>
                <th scope="col">{t('dsl.summary.missingCol.language')}</th>
              </tr>
            </thead>
            <tbody>
              {p.summary.missingDisplayNames.map((m, i) => (
                <tr key={i}>
                  <td className="ms-wrap">{m.path}</td>
                  <td>{m.language}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {p.summary.missingDisplayNameTotal > p.summary.missingDisplayNames.length && (
            <p>
              {t('dsl.errors.more', {
                n: p.summary.missingDisplayNames.length,
                rest: p.summary.missingDisplayNameTotal - p.summary.missingDisplayNames.length,
              })}
            </p>
          )}
        </div>
      )}
      <h3>{t('dsl.diff')}</h3>
      <p>{t('dsl.diff.counts', all)}</p>
      <p className="ms-help">{t('dsl.diff.scope')}</p>
      {!p.diff.appliedExists && <p>{t('dsl.diff.noApplied')}</p>}
      {p.diff.appliedExists && !anyDiff && <p>{t('dsl.diff.none')}</p>}
      <Switch label={t('dsl.diff.showAll')} checked={showAll} onChange={setShowAll} />
      <div className="ms-scroll" role="region" tabIndex={0} aria-label={t('dsl.diff')}>
        <table className="ms-simple-table">
          <tbody>
            {p.diff.schemas.map((s) => (
              <SchemaRows key={s.name} schema={s} showAll={showAll} label={label(s.label)} />
            ))}
          </tbody>
        </table>
      </div>
      <h3>{t('dsl.warnings')}</h3>
      {p.warnings.length === 0 ? (
        <p>{t('dsl.warnings.none')}</p>
      ) : (
        warnKinds.map((kind) => {
          const items = p.warnings.filter((w) => w.kind === kind)
          if (items.length === 0) return null
          return (
            <div key={kind}>
              <h4>⚠ {t(`dsl.warn.${kind}`)}</h4>
              <ul>
                {items.map((w, i) => (
                  <li key={i}>
                    <code>{w.path}</code> {w.message}
                  </li>
                ))}
              </ul>
            </div>
          )
        })
      )}
      <h3>{t('dsl.menu')}</h3>
      {p.summary.menuTree.length === 0 ? (
        <p>{t('dsl.menu.none')}</p>
      ) : (
        <MenuTree nodes={p.summary.menuTree} depth={0} label={label} />
      )}
      <div className="ms-actions">
        <Button variant="secondary" onClick={onDownload}>
          {t('dsl.download')}
        </Button>
        <Button variant="danger" aria-disabled={busy} onClick={() => !busy && onDiscard()}>
          {t('dsl.discard')}
        </Button>
        <Button variant="primary" aria-disabled={busy} onClick={() => !busy && onApply()}>
          {t('dsl.apply')}
        </Button>
      </div>
    </div>
  )
}

function SchemaRows({
  schema,
  showAll,
  label,
}: {
  schema: SchemaDiff
  showAll: boolean
  label: string
}) {
  const { t } = useI18n()
  const [open, setOpen] = useState<Set<string>>(new Set())
  const tables = schema.tables.filter((x) => showAll || x.change !== 'UNCHANGED')
  return (
    <>
      <tr>
        <th scope="rowgroup" colSpan={2}>
          {t('dsl.diff.schema', { name: schema.name, label })}{' '}
          <Badge>{t(`dsl.change.${schema.change}`)}</Badge>
        </th>
      </tr>
      {tables.map((x) => {
        const isOpen = open.has(x.name)
        return (
          <tr key={x.name}>
            <td>
              {x.columns.length > 0 && (
                <button
                  type="button"
                  className="ms-search-toggle"
                  aria-expanded={isOpen}
                  aria-label={
                    isOpen
                      ? t('dsl.diff.close', { name: x.name })
                      : t('dsl.diff.open', { name: x.name })
                  }
                  onClick={() =>
                    setOpen((prev) => {
                      const next = new Set(prev)
                      if (next.has(x.name)) next.delete(x.name)
                      else next.add(x.name)
                      return next
                    })
                  }
                >
                  {isOpen ? '▾' : '▸'}
                </button>
              )}{' '}
              {x.name}
              {isOpen && (
                <ul>
                  {x.columns
                    .filter((c) => showAll || c.change !== 'UNCHANGED')
                    .map((c) => (
                      <li key={c.name}>
                        {c.name}: {t(`dsl.change.${c.change}`)}
                        {c.changedItems.length > 0 && ` (${c.changedItems.join('・')})`}
                      </li>
                    ))}
                </ul>
              )}
            </td>
            <td>
              <Badge
                variant={
                  x.change === 'REMOVED' ? 'danger' : x.change === 'ADDED' ? 'success' : 'secondary'
                }
              >
                {t(`dsl.change.${x.change}`)}
              </Badge>
            </td>
          </tr>
        )
      })}
    </>
  )
}

function MenuTree({
  nodes,
  depth,
  label,
}: {
  nodes: MenuNode[]
  depth: number
  label: (l: Label | null) => string
}) {
  return (
    <ul className="ms-menu-tree">
      {nodes.map((n, i) => (
        <MenuItemNode key={i} node={n} depth={depth} label={label} />
      ))}
    </ul>
  )
}

function MenuItemNode({
  node,
  depth,
  label,
}: {
  node: MenuNode
  depth: number
  label: (l: Label | null) => string
}) {
  const { t } = useI18n()
  const [open, setOpen] = useState(depth === 0)
  const name = label(node.label)
  return (
    <li>
      {node.children.length > 0 && (
        <button
          type="button"
          className="ms-search-toggle"
          aria-expanded={open}
          aria-label={
            open ? t('tree.collapse', { label: name }) : t('tree.expand', { label: name })
          }
          onClick={() => setOpen(!open)}
        >
          {open ? '▾' : '▸'}
        </button>
      )}{' '}
      {name}
      {node.table && `（${node.table.schema}.${node.table.name}）`}
      {open && node.children.length > 0 && (
        <MenuTree nodes={node.children} depth={depth + 1} label={label} />
      )}
    </li>
  )
}

interface UploadInput {
  mode: 'file' | 'paste'
  file: File | null
  text: string
}

function UploadTab({
  busy,
  errors,
  input,
  onInput,
  onSubmit,
}: {
  busy: boolean
  errors: ErrorList | null
  input: UploadInput
  onInput: (next: UploadInput) => void
  onSubmit: (text: string, source: 'UPLOAD' | 'PASTE') => void
}) {
  const { t } = useI18n()
  const { mode, file, text } = input
  const [error, setError] = useState<string | null>(null)
  const submit = async () => {
    if (busy) return
    setError(null)
    if (mode === 'file') {
      if (!file) return setError(t('dsl.upload.empty'))
      if (file.size > MAX_BYTES) return setError(t('dsl.upload.fileTooLarge'))
      try {
        onSubmit(await file.text(), 'UPLOAD')
      } catch {
        setError(t('dsl.upload.unreadable'))
      }
      return
    }
    if (text === '') return setError(t('dsl.upload.empty'))
    if (new TextEncoder().encode(text).length > MAX_BYTES)
      return setError(t('dsl.upload.pasteTooLarge'))
    onSubmit(text, 'PASTE')
  }
  return (
    <div className="ms-page">
      <h2>{t('dsl.upload.heading')}</h2>
      <RadioGroup
        name="dsl-upload-mode"
        legend={t('dsl.upload.mode')}
        value={mode}
        options={[
          { value: 'file', label: t('dsl.upload.file') },
          { value: 'paste', label: t('dsl.upload.paste') },
        ]}
        onChange={(v) => onInput({ ...input, mode: v as 'file' | 'paste' })}
      />
      {mode === 'file' ? (
        <>
          <label className="ms-file">
            <span className="ms-file-label">{t('dsl.upload.fileLabel')}</span>
            <input
              type="file"
              accept=".yaml,.yml"
              onChange={(e) => onInput({ ...input, file: e.target.files?.[0] ?? null })}
            />
          </label>
          <p>
            {file
              ? t('dsl.upload.chosen', { name: file.name, size: file.size })
              : t('dsl.upload.noFile')}
          </p>
        </>
      ) : (
        <label className="ms-file">
          <span className="ms-file-label">{t('dsl.upload.pasteLabel')}</span>
          <Textarea rows={12} value={text} onChange={(v) => onInput({ ...input, text: v })} />
        </label>
      )}
      {error && (
        <p className="ms-error" role="alert">
          {error}
        </p>
      )}
      <div>
        <Button variant="primary" loading={busy} aria-disabled={busy} onClick={() => void submit()}>
          {t('dsl.upload.submit')}
        </Button>
      </div>
      <p>
        <a href="/dsl/dsl-schema-v2.json">{t('dsl.upload.schema')}</a>
      </p>
      {errors && <ErrorTable list={errors} />}
    </div>
  )
}

function HistoryTab({
  history,
  busy,
  errors,
  onReload,
  onRestore,
  onDownloadApplied,
}: {
  history: HistoryEntry[] | null | 'failed'
  busy: boolean
  errors: ErrorList | null
  onReload: () => void
  onRestore: (entry: HistoryEntry) => void
  onDownloadApplied: () => void
}) {
  const { t } = useI18n()
  const minuteText = useMinuteText()
  return (
    <div className="ms-page">
      <h2>{t('dsl.history.heading')}</h2>
      {history === null && <p role="status">{t('dsl.history.loading')}</p>}
      {history === 'failed' && (
        <div role="alert">
          <Alert variant="danger" action={{ label: t('dsl.history.reload'), onClick: onReload }}>
            {t('dsl.history.failed')}
          </Alert>
        </div>
      )}
      {Array.isArray(history) && history.length === 0 && <p>{t('dsl.history.empty')}</p>}
      {Array.isArray(history) && history.length > 0 && (
        <div className="ms-scroll" role="region" tabIndex={0} aria-label={t('dsl.history.table')}>
          <table className="ms-simple-table">
            <caption className="ms-visually-hidden">{t('dsl.history.table')}</caption>
            <thead>
              <tr>
                {['at', 'by', 'hash', 'status'].map((c) => (
                  <th key={c} scope="col">
                    {t(`dsl.history.col.${c}`)}
                  </th>
                ))}
                <th scope="col">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {history.map((h) => (
                <tr key={h.revisionId}>
                  <td>
                    <Time value={h.at} />
                  </td>
                  <td>{h.by?.email ?? t('dsl.unknownUser')}</td>
                  <td>
                    <Hash hash={h.dslHash} />
                  </td>
                  <td>
                    <Mark>
                      {h.current && <Badge variant="primary">{t('dsl.history.current')}</Badge>}
                    </Mark>
                  </td>
                  <td>
                    {h.current ? (
                      <Button size="sm" variant="secondary" onClick={onDownloadApplied}>
                        {t('dsl.history.downloadApplied')}
                      </Button>
                    ) : (
                      <Button
                        size="sm"
                        variant="secondary"
                        aria-disabled={busy}
                        aria-label={t('dsl.history.restoreFor', { at: minuteText(h.at) })}
                        onClick={() => !busy && onRestore(h)}
                      >
                        {t('dsl.history.restore')}
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {errors && <ErrorTable list={errors} />}
    </div>
  )
}
