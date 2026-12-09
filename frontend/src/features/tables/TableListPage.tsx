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
  Button,
  Checkbox,
  Dropdown,
  FormField,
  Select,
  Table,
  TextInput,
  Tooltip,
  useToast,
  type MenuItem,
  type TableColumn,
} from 'make-you-chic-ui'
import { useEffect, useId, useMemo, useRef, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { useI18n, type Translate } from '../../app/i18n/I18nContext'
import { tablesPath } from '../../app/shell/navigation'
import { isPlainClick } from '../../shared/ui/AppLink'
import { DeleteDialog, type DeleteOutcome } from './DeleteDialog'
import { ErrorView, failureOf, type Failure } from './ErrorView'
import { formatValue, rowLabel } from './format'
import { getListState, putRowToken, setListState, type ListState } from './memory'
import { checkDateTime, DateTimeField, ValueText, ZoneNotice, type Overlap } from './parts'
import { compareValues, defaultDrafts, hasCondition, readable, type Draft } from './search'
import {
  call,
  labelText,
  type Definition,
  type Row,
  type SearchFieldDef,
  type SearchResult,
} from './tablesApi'
import {
  useDefinition,
  useForbiddenReload,
  useTableName,
  useTableRef,
  useZoneFor,
} from './useTablePage'

type RowWithIndex = Row & { index: number }

/** 検索の項目の誤り（end が無ければ項目の全体。範囲の両端に当たる誤りを含む）。 */
interface SearchError {
  message: string
  end?: 'from' | 'to'
}

function isDateTime(f: SearchFieldDef) {
  return f.valueType === 'DATETIME_TZ' || f.valueType === 'DATETIME'
}

/** 時点の型で表示のタイムゾーンを読めないとき（入力させず、送らない。BIZ-077）。 */
function zoneUnavailable(f: SearchFieldDef, zone: string | null) {
  return f.valueType === 'DATETIME_TZ' && zone === null
}

/** 検索の項目を確かめる（UI-423・UI-443）。 */
function checkSearchField(
  f: SearchFieldDef,
  d: Draft | undefined,
  zone: string | null,
  t: Translate,
): { error?: SearchError; overlap?: Overlap } {
  if (!d || zoneUnavailable(f, zone)) return {}
  let overlap: Overlap | undefined
  const check = (v: string | undefined, end?: 'from' | 'to'): string | null => {
    if (!v) return null
    if ([...v].length > 1000) return t('tables.error.TOO_LONG')
    if (isDateTime(f)) {
      const c = checkDateTime(
        v,
        f.valueType === 'DATETIME_TZ' ? zone : null,
        t,
        end === 'from' ? 'earlier' : end === 'to' ? 'later' : d.choice,
      )
      if (c.kind === 'error') return c.message
      if (c.kind === 'overlap') {
        overlap = c.overlap
        return t('tables.datetime.overlap', { zone: zone ?? '' })
      }
      return null
    }
    return f.operator === 'CONTAINS' || readable(f.valueType, v)
      ? null
      : t('tables.error.INVALID_VALUE')
  }
  if (f.operator === 'CHOICE') return {}
  if (f.operator !== 'RANGE') {
    const message = check(d.value)
    return message ? { error: { message }, overlap } : {}
  }
  const fromError = check(d.from, 'from')
  if (fromError) return { error: { message: fromError, end: 'from' } }
  const toError = check(d.to, 'to')
  if (toError) return { error: { message: toError, end: 'to' } }
  if (d.from && d.to) {
    const conv = (v: string, end: 'from' | 'to') => {
      if (!isDateTime(f)) return v
      const c = checkDateTime(
        v,
        f.valueType === 'DATETIME_TZ' ? zone : null,
        t,
        end === 'from' ? 'earlier' : 'later',
      )
      return c.kind === 'ok' ? c.value : v
    }
    if (compareValues(f.valueType, conv(d.from, 'from'), conv(d.to, 'to')) > 0) {
      return { error: { message: t('tables.search.reversed') } }
    }
  }
  return {}
}

/** 今の定義に無い検索の入力と、使えなくなった並べ替えを外す（UI-407）。 */
function keepAllowed<T>(
  conditions: Record<string, T>,
  def: Definition,
  previous: Definition | null,
): Record<string, T> {
  const next: Record<string, T> = {}
  for (const [column, d] of Object.entries(conditions)) {
    const f = def.searchFields.find((x) => x.column === column)
    if (!f) continue
    const old = previous?.searchFields.find((x) => x.column === column)
    if (old && (old.operator !== f.operator || old.valueType !== f.valueType)) continue
    next[column] = d
  }
  return next
}

function sanitizeState(s: ListState, def: Definition, previous: Definition | null): ListState {
  return {
    ...s,
    conditions: keepAllowed(s.conditions, def, previous),
    sort: s.sort && def.sortableColumns.includes(s.sort.column) ? s.sort : null,
    page: previous ? 1 : s.page,
  }
}

/** 業務データの一覧（UI-420〜UI-428）。 */
export function TableListPage() {
  const ref = useTableRef()
  const { state: defState, reload } = useDefinition(ref, 'VIEW')
  if (defState.status === 'failed') return <ErrorView failure={defState.failure} onRetry={reload} />
  if (defState.status === 'loading' || !ref) return <Loading />
  return (
    <ListView
      key={`${ref.schema}\u0000${ref.table}`}
      def={defState.def}
      item={ref.item}
      reloadDef={reload}
    />
  )
}

function Loading() {
  const { t } = useI18n()
  return (
    <section className="ms-page">
      <p role="status">{t('tables.loading')}</p>
    </section>
  )
}

function initialState(def: Definition): ListState {
  const stored = getListState(def.schema, def.table)
  if (stored) return sanitizeState(stored, def, null)
  return {
    conditions: defaultDrafts(def.searchFields),
    sort: null,
    page: 1,
    size: 20,
    searchOpen: null,
    focusRow: null,
    focusKind: null,
  }
}

function ListView({
  def,
  item,
  reloadDef,
}: {
  def: Definition
  item: string | null
  reloadDef: () => void
}) {
  const { t, language } = useI18n()
  const navigate = useNavigate()
  const toast = useToast()
  const onForbidden = useForbiddenReload()
  const tableName = useTableName(def)
  const needsZone =
    def.listColumns.some((c) => c.valueType === 'DATETIME_TZ') ||
    def.searchFields.some((f) => f.valueType === 'DATETIME_TZ')
  const { wait, zone } = useZoneFor(needsZone)
  const [state, setState] = useState<ListState>(() => initialState(def))
  const [drafts, setDrafts] = useState<Record<string, Draft>>(state.conditions)
  const [errors, setErrors] = useState<Record<string, SearchError>>({})
  const [overlaps, setOverlaps] = useState<Record<string, Overlap>>({})
  const [result, setResult] = useState<SearchResult | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)
  const [busy, setBusy] = useState(false)
  const [warning, setWarning] = useState<string | null>(null)
  const [announce, setAnnounce] = useState('')
  const [deleting, setDeleting] = useState<RowWithIndex | null>(null)
  const [busyRow, setBusyRow] = useState<number | null>(null)
  const [counter, setCounter] = useState(0)
  const [seenDef, setSeenDef] = useState(def)
  const seq = useRef(0)
  const firstErrorRef = useRef<HTMLDivElement>(null)
  const ctx = { t, zone }

  // 定義を読み直したら、使えなくなった条件・並べ替えを外して1ページ目から（UI-407）。
  // 描く途中で直し、一覧の API は直した状態で1本だけ送る。
  if (seenDef !== def) {
    setSeenDef(def)
    setState((s) => sanitizeState(s, def, seenDef))
    setDrafts((d) => keepAllowed(d, def, seenDef))
    setErrors({})
    setOverlaps({})
  }

  useEffect(() => setListState(def.schema, def.table, state), [def.schema, def.table, state])

  const searchOpen =
    state.searchOpen ?? !(def.searchFields.length > 0 && def.searchFields.every((f) => f.collapsed))
  const fieldByColumn = useMemo(
    () => new Map(def.searchFields.map((f) => [f.column, f])),
    [def.searchFields],
  )

  const definitionChanged = () => {
    setAnnounce(t('tables.definitionChanged'))
    reloadDef()
  }

  // 送る条件（表示のタイムゾーンで時点に直す）
  const requestConditions = (source: Record<string, Draft>) => {
    const list: Record<string, unknown>[] = []
    for (const [column, d] of Object.entries(source)) {
      const f = fieldByColumn.get(column)
      if (!f || !hasCondition(d) || zoneUnavailable(f, zone)) continue
      const conv = (v: string | undefined, end?: 'from' | 'to') => {
        if (!v) return v
        if (!isDateTime(f)) return v
        const c = checkDateTime(
          v,
          f.valueType === 'DATETIME_TZ' ? zone : null,
          t,
          end === 'from' ? 'earlier' : end === 'to' ? 'later' : d.choice,
        )
        return c.kind === 'ok' ? c.value : v
      }
      if (f.operator === 'CHOICE') list.push({ column, values: d.values ?? [] })
      else if (f.operator === 'RANGE')
        list.push({
          column,
          from: conv(d.from, 'from') || undefined,
          to: conv(d.to, 'to') || undefined,
        })
      else list.push({ column, value: conv(d.value) })
    }
    return list
  }

  useEffect(() => {
    if (wait) return
    const id = ++seq.current
    setBusy(true)
    const body: Record<string, unknown> = {
      schema: def.schema,
      table: def.table,
      definitionId: def.definitionId,
      conditions: requestConditions(state.conditions),
      page: state.page,
      size: state.size,
    }
    if (state.sort) body.sort = state.sort
    void call<SearchResult>('POST', '/api/tables/rows/search', body).then((r) => {
      if (id !== seq.current) return
      setBusy(false)
      if (r.ok) {
        setFailure(null)
        setResult(r.data)
        if (r.data.definitionChanged) definitionChanged()
        return
      }
      if (
        r.status === 400 &&
        r.problem.code === 'VALIDATION_FAILED' &&
        r.problem.fieldErrors?.length
      ) {
        const next: Record<string, SearchError> = {}
        let unknownField = false
        for (const fe of r.problem.fieldErrors) {
          if (fe.field && fieldByColumn.has(fe.field))
            next[fe.field] = { message: t(`tables.error.${fe.reason}`) }
          else unknownField = true
        }
        setErrors(next)
        if (unknownField) definitionChanged()
        return
      }
      if (r.status === 409 && r.problem.code === 'BUSINESS_DEFINITION_CHANGED') {
        definitionChanged()
        return
      }
      if (r.status === 400) {
        setWarning(t('tables.error.badRequest'))
        return
      }
      onForbidden(r.status)
      setFailure(failureOf(r))
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state.conditions, state.sort, state.page, state.size, wait, counter, def])

  // 詳細から戻ったら押した行へフォーカスを戻す（UI-427）
  useEffect(() => {
    if (!result || state.focusRow === null) return
    const selector =
      state.focusKind === 'actions'
        ? `[data-row-actions="${state.focusRow}"] button`
        : `[data-row-link="${state.focusRow}"]`
    document.querySelector<HTMLElement>(selector)?.focus()
    setState((s) => ({ ...s, focusRow: null, focusKind: null }))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [result])

  if (failure) {
    return (
      <ErrorView
        failure={failure}
        onRetry={() => {
          setFailure(null)
          setCounter((n) => n + 1)
        }}
      />
    )
  }
  if (wait) return <Loading />

  const detailAllowed = def.operations.includes('DETAIL')
  const canUpdate = def.operations.includes('UPDATE')
  const canDelete = def.operations.includes('DELETE')
  const label = (row: Row) =>
    rowLabel(def.listColumns, def.rowLabelColumns, { ...row.values, ...row.key }, ctx)

  const openRow = (row: RowWithIndex, kind: 'row' | 'edit', focusKind: 'link' | 'actions') => {
    if (!row.key) return
    setState((s) => {
      const next = { ...s, focusRow: row.index, focusKind }
      setListState(def.schema, def.table, next)
      return next
    })
    const token = putRowToken(def.schema, def.table, row.key)
    navigate(tablesPath(kind, def.schema, def.table, item), { state: { rowToken: token } })
  }

  const validate = (): boolean => {
    const next: Record<string, SearchError> = {}
    const overlapNext: Record<string, Overlap> = {}
    for (const f of def.searchFields) {
      const r = checkSearchField(f, drafts[f.column], zone, t)
      if (r.error) next[f.column] = r.error
      if (r.overlap) overlapNext[f.column] = r.overlap
    }
    setErrors(next)
    setOverlaps(overlapNext)
    if (Object.keys(next).length > 0) {
      window.setTimeout(
        () => firstErrorRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus(),
        0,
      )
      return false
    }
    return true
  }

  /** 日時の欄を離れたとき・2択を選んだときの確かめ（UI-443）。 */
  const checkOne = (f: SearchFieldDef, d: Draft | undefined) => {
    const r = checkSearchField(f, d, zone, t)
    setErrors((prev) => {
      const next = { ...prev }
      if (r.error) next[f.column] = r.error
      else delete next[f.column]
      return next
    })
    setOverlaps((prev) => {
      const next = { ...prev }
      if (r.overlap) next[f.column] = r.overlap
      else delete next[f.column]
      return next
    })
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!validate()) return
    setWarning(null)
    setState((s) => ({ ...s, conditions: { ...drafts }, page: 1 }))
    setCounter((n) => n + 1)
  }

  const clear = () => {
    setDrafts({})
    setErrors({})
    setOverlaps({})
    setState((s) => ({ ...s, conditions: {}, page: 1 }))
  }

  const setDraft = (column: string, patch: Partial<Draft>) =>
    setDrafts((prev) => ({ ...prev, [column]: { ...prev[column], ...patch } }))

  const columns: TableColumn<RowWithIndex>[] = def.listColumns.map((c) => ({
    key: c.column,
    header: labelText(c.displayName, language, c.column),
    sortable: def.sortableColumns.includes(c.column),
    width: c.width ?? undefined,
    render: (row) => {
      const value = c.masked ? null : (row.values[c.column] ?? null)
      const truncated = row.truncatedColumns.includes(c.column)
      const cell = (
        <span className="ms-cell">
          <ValueText column={c} value={value} ctx={ctx} />
          {truncated && <span className="ms-help"> {t('tables.truncated')}</span>}
        </span>
      )
      // 1行に収まらない分は CSS で省略し、全体（書式を当てた値）は Tooltip で読める（UI-425）
      const text = c.masked ? null : formatValue(c, value, ctx)
      const withTooltip = (element: React.ReactElement) =>
        text ? <Tooltip content={text}>{element}</Tooltip> : element
      const isLink = detailAllowed && row.key && c.column === def.rowLabelColumns[0]
      if (isLink) {
        return withTooltip(
          <a
            href={tablesPath('row', def.schema, def.table, item)}
            data-row-link={row.index}
            aria-label={t('tables.detailLink', { table: tableName, label: label(row) })}
            onClick={(e) => {
              if (!isPlainClick(e)) return
              e.preventDefault()
              openRow(row, 'row', 'link')
            }}
          >
            {cell}
          </a>,
        )
      }
      return withTooltip(cell)
    },
  }))
  if (detailAllowed) {
    columns.push({
      key: '__actions',
      header: t('common.actions'),
      render: (row) => {
        if (!row.key) return null
        const name = t('common.actionsFor', { label: t('common.actions'), row: label(row) })
        // 処理中は「（処理中）」を足して押せなくする（UI-425）
        if (busyRow === row.index) {
          return (
            <span data-row-actions={row.index}>
              <Button
                size="sm"
                variant="ghost"
                aria-disabled
                aria-label={`${name}${t('tables.action.busy')}`}
              >
                {t('common.actions')}
                {t('tables.action.busy')}
              </Button>
            </span>
          )
        }
        const items: MenuItem[] = [
          { label: t('tables.action.detail'), onClick: () => openRow(row, 'row', 'actions') },
        ]
        if (canUpdate)
          items.push({
            label: t('tables.action.edit'),
            onClick: () => openRow(row, 'edit', 'actions'),
          })
        if (canDelete)
          items.push({ label: t('tables.action.delete'), onClick: () => setDeleting(row) })
        return (
          <span data-row-actions={row.index}>
            <Dropdown
              placement="bottom-end"
              items={items}
              trigger={
                <Button size="sm" variant="ghost" aria-label={name}>
                  {t('common.actions')}
                </Button>
              }
            />
          </span>
        )
      },
    })
  }

  const rows: RowWithIndex[] = (result?.items ?? []).map((r, index) => ({ ...r, index }))
  const total = result?.total ?? 0
  const from = rows.length > 0 ? (state.page - 1) * state.size + 1 : 0
  const to = from + rows.length - 1
  const conditionCount = Object.values(state.conditions).filter(hasCondition).length
  const canWriteSomething =
    !def.view && def.detailColumns.some((c) => c.editableOnCreate || c.editableOnUpdate)

  const onDeleteOutcome = (outcome: DeleteOutcome) => {
    setDeleting(null)
    setBusyRow(null)
    if (outcome === 'deleted') {
      toast.show({ message: t('tables.deleted'), variant: 'success' })
      setCounter((n) => n + 1)
    } else if (outcome === 'forbidden') {
      setFailure({ status: 403, code: 'ACCESS_DENIED', networkError: false })
    } else if (outcome === 'definitionChanged') {
      definitionChanged()
    } else {
      setCounter((n) => n + 1)
    }
  }

  return (
    <section className="ms-page">
      <div className="ms-page-head">
        <h1>{tableName}</h1>
        {def.operations.includes('CREATE') && (
          <Button
            variant="primary"
            onClick={() => navigate(tablesPath('new', def.schema, def.table, item))}
          >
            {t('tables.create')}
          </Button>
        )}
      </div>
      <div className="ms-visually-hidden" aria-live="polite">
        {announce}
      </div>
      {needsZone && (
        <ZoneNotice guidance={def.listColumns.some((c) => c.valueType === 'DATETIME_TZ')} />
      )}
      {def.restrictionReason === 'VIEW' && (
        <Alert variant="info">{t('tables.restriction.view')}</Alert>
      )}
      {(def.restrictionReason === 'NO_PRIMARY_KEY' ||
        def.restrictionReason === 'PRIMARY_KEY_HIDDEN') && (
        <Alert variant="info">{t('tables.restriction.noKey')}</Alert>
      )}
      {!def.writeConfigured && canWriteSomething && (
        <Alert variant="info">{t('tables.restriction.noWrite')}</Alert>
      )}
      {warning && <Alert variant="warning">{warning}</Alert>}
      {def.searchFields.length > 0 && (
        <div className="ms-search">
          <button
            type="button"
            className="ms-search-toggle"
            aria-expanded={searchOpen}
            aria-controls="ms-search-panel"
            onClick={() => setState((s) => ({ ...s, searchOpen: !searchOpen }))}
          >
            {searchOpen ? '▾' : '▸'} {t('tables.search.heading')}
            {conditionCount > 0 && ` ${t('tables.search.count', { n: conditionCount })}`}
          </button>
          <div id="ms-search-panel" hidden={!searchOpen} ref={firstErrorRef}>
            <form noValidate onSubmit={submit} className="ms-search-form">
              {def.searchFields.map((f) => (
                <SearchInput
                  key={f.column}
                  field={f}
                  draft={drafts[f.column] ?? {}}
                  error={errors[f.column]}
                  zone={zone}
                  overlap={overlaps[f.column] ?? null}
                  onChange={(patch) => setDraft(f.column, patch)}
                  onCheck={(patch) => checkOne(f, { ...drafts[f.column], ...patch })}
                />
              ))}
              <div className="ms-actions">
                <Button type="submit" variant="primary">
                  {t('tables.search.submit')}
                </Button>
                <Button type="button" variant="secondary" onClick={clear}>
                  {t('tables.search.clear')}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
      <div className="ms-list-meta">
        <p aria-live="polite">
          {rows.length > 0
            ? t('tables.count', { total, from, to })
            : t('tables.countEmpty', { total })}
        </p>
        <FormField label={t('tables.pageSize')}>
          <Select
            options={['20', '50', '100'].map((v) => ({ value: v, label: v }))}
            value={String(state.size)}
            disabled={busy}
            onChange={(v) => setState((s) => ({ ...s, size: Number(v), page: 1 }))}
          />
        </FormField>
      </div>
      {result && rows.length === 0 ? (
        <div>
          {total > 0 ? (
            <p>
              {t('tables.empty.page')}{' '}
              <Button
                size="sm"
                variant="secondary"
                onClick={() => setState((s) => ({ ...s, page: Math.max(1, s.page - 1) }))}
              >
                {t('tables.empty.previous')}
              </Button>
            </p>
          ) : conditionCount > 0 ? (
            <p>
              {t('tables.empty.filtered')}{' '}
              <Button size="sm" variant="secondary" onClick={clear}>
                {t('tables.search.clear')}
              </Button>
            </p>
          ) : (
            <p>
              {t('tables.empty.none')}{' '}
              {def.operations.includes('CREATE') && (
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() => navigate(tablesPath('new', def.schema, def.table, item))}
                >
                  {t('tables.create')}
                </Button>
              )}
            </p>
          )}
        </div>
      ) : (
        <div
          className="ms-scroll"
          role="region"
          tabIndex={0}
          aria-label={t('tables.listRegion', { name: tableName })}
          aria-busy={busy}
        >
          <Table<RowWithIndex>
            aria-label={tableName}
            columns={columns}
            data={rows}
            totalCount={total}
            getRowId={(row) => String(row.index)}
            sortState={
              state.sort
                ? {
                    key: state.sort.column,
                    direction: state.sort.direction === 'ASC' ? 'asc' : 'desc',
                  }
                : null
            }
            onSortChange={(s) => {
              if (busy) return
              setState((prev) => ({
                ...prev,
                page: 1,
                sort: s
                  ? { column: s.key, direction: s.direction === 'asc' ? 'ASC' : 'DESC' }
                  : null,
              }))
            }}
            page={state.page}
            pageSize={state.size}
            onPageChange={(p) => {
              if (!busy) setState((s) => ({ ...s, page: p }))
            }}
            labels={{
              previousPage: t('table.previousPage'),
              nextPage: t('table.nextPage'),
              selectAllRows: t('table.selectAllRows'),
              selectRow: t('table.selectRow'),
              emptyStatus: t('table.empty'),
              toggleRowDetail: t('table.toggleRowDetail'),
              pageStatus: (page, pages, count) =>
                count === 0
                  ? t('tables.pageStatusEmpty')
                  : t('tables.pageStatus', { page, pages, total: count }),
            }}
          />
        </div>
      )}
      {deleting?.key && (
        <DeleteDialog
          open
          def={def}
          tableName={tableName}
          label={label(deleting)}
          rowKey={deleting.key}
          onClose={() => {
            setDeleting(null)
            setBusyRow(null)
          }}
          onBusyChange={(b) => setBusyRow(b ? deleting.index : null)}
          onOutcome={onDeleteOutcome}
        />
      )}
    </section>
  )
}

/** 誤りに結ぶ属性（UI-906）。 */
function invalidProps(invalid: boolean, describedBy: string | undefined) {
  return invalid ? { 'aria-invalid': true as const, 'aria-describedby': describedBy } : {}
}

function SearchInput({
  field,
  draft,
  error,
  zone,
  overlap,
  onChange,
  onCheck,
}: {
  field: SearchFieldDef
  draft: Draft
  error?: SearchError
  zone: string | null
  overlap: Overlap | null
  onChange: (patch: Partial<Draft>) => void
  /** 日時の欄を離れたとき・2択を選んだときの確かめ（入力の変更を含めて渡す）。 */
  onCheck: (patch: Partial<Draft>) => void
}) {
  const { t, language } = useI18n()
  const errorId = useId()
  const name = labelText(field.displayName, language, field.column)
  const label = t('tables.search.label', { name, op: t(`tables.search.op.${field.operator}`) })
  const errorText = error && (
    <p className="ms-error" role="alert" id={errorId}>
      {error.message}
    </p>
  )
  if (field.operator === 'CHOICE') {
    const values = new Set(draft.values ?? [])
    return (
      <fieldset className="ms-fieldset">
        <legend>{label}</legend>
        {field.options.map((o) => (
          <Checkbox
            key={o.value}
            label={
              field.valueType === 'BOOLEAN'
                ? t(o.value === 'true' ? 'tables.value.yes' : 'tables.value.no')
                : labelText(o.label, language, o.value)
            }
            checked={values.has(o.value)}
            onChange={(checked) => {
              const next = new Set(values)
              if (checked) next.add(o.value)
              else next.delete(o.value)
              onChange({ values: [...next] })
            }}
            {...invalidProps(Boolean(error), errorId)}
          />
        ))}
        {errorText}
      </fieldset>
    )
  }
  const datetime = isDateTime(field)
  const tz = field.valueType === 'DATETIME_TZ'
  if (field.operator === 'RANGE') {
    // 端に当たる誤りはその欄の下、範囲の向きの誤りは両方の欄に結ぶ（UI-423・UI-906）
    const whole = error !== undefined && error.end === undefined
    const end = (which: 'from' | 'to') => {
      const endLabel = t(which === 'from' ? 'tables.search.from' : 'tables.search.to', { name })
      const endError = error?.end === which ? error.message : undefined
      const value = draft[which] ?? ''
      if (datetime) {
        return (
          <DateTimeField
            name={`${field.column}-${which}`}
            label={endLabel}
            value={value}
            zone={tz ? zone : null}
            unavailable={zoneUnavailable(field, zone)}
            error={endError}
            invalid={whole}
            describedBy={whole ? errorId : undefined}
            onChange={(v) => onChange({ [which]: v })}
            onBlur={() => onCheck({})}
          />
        )
      }
      return (
        <FormField label={endLabel} error={endError}>
          <TextInput
            value={value}
            onChange={(v) => onChange({ [which]: v })}
            autoComplete="off"
            {...invalidProps(whole, errorId)}
          />
        </FormField>
      )
    }
    return (
      <fieldset className="ms-fieldset">
        <legend>{label}</legend>
        {end('from')}
        {end('to')}
        {whole && errorText}
      </fieldset>
    )
  }
  if (datetime) {
    return (
      <DateTimeField
        name={field.column}
        label={label}
        value={draft.value ?? ''}
        zone={tz ? zone : null}
        unavailable={zoneUnavailable(field, zone)}
        error={error?.message}
        overlap={overlap}
        choice={draft.choice}
        onChange={(v) => onChange({ value: v, choice: undefined })}
        onBlur={() => onCheck({})}
        onChoose={(choice) => {
          onChange({ choice })
          onCheck({ choice })
        }}
      />
    )
  }
  return (
    <FormField label={label} error={error?.message}>
      <TextInput
        value={draft.value ?? ''}
        onChange={(v) => onChange({ value: v })}
        autoComplete="off"
      />
    </FormField>
  )
}
