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
  FormField,
  Modal,
  Radio,
  Select,
  Switch,
  Textarea,
  TextInput,
  useToast,
} from 'make-you-chic-ui'
import { useEffect, useId, useMemo, useRef, useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { useShell } from '../../app/shell/ShellContext'
import { tablesPath } from '../../app/shell/navigation'
import { useUnsavedGuard } from '../../app/unsaved/UnsavedGuard'
import { instantToWall } from './datetime'
import { ErrorView, failureMessage, failureOf, isNotSaved, type Failure } from './ErrorView'
import { formatRefLabel, rowLabel } from './format'
import { getRowToken, putRowToken } from './memory'
import {
  checkDateTime,
  DateTimeField,
  requiredLabel,
  SlowNotice,
  ValueText,
  ZoneNotice,
  type Overlap,
} from './parts'
import { ReferencePicker } from './ReferencePicker'
import {
  call,
  labelText,
  type ColumnDef,
  type Definition,
  type DetailResult,
  type Key,
} from './tablesApi'
import {
  useDefinition,
  useForbiddenReload,
  useTableName,
  useTableRef,
  useZoneFor,
  type TableRef,
} from './useTablePage'
import { fieldReason } from './validateField'

/** 作成・更新（UI-440〜UI-447）。 */
export function TableFormPage({ mode }: { mode: 'create' | 'update' }) {
  const ref = useTableRef()
  const location = useLocation()
  const navigate = useNavigate()
  const guard = useUnsavedGuard()
  const { switchedCount } = useShell()
  const [startCount] = useState(switchedCount)
  // 作業ロールを切り替えたら（拒否・失敗では移らない）、同じテーブルの一覧へ置き換えで移る（UI-447）
  const switched = switchedCount !== startCount
  const token = (location.state as { rowToken?: unknown } | null)?.rowToken
  const key = ref && mode === 'update' ? getRowToken(token, ref.schema, ref.table) : null
  const { state, reload } = useDefinition(ref, mode === 'create' ? 'CREATE' : 'UPDATE')
  useEffect(() => {
    if (!switched || !ref) return
    // 切り替えの前に未保存の確かめを済ませている（UI-124）ため、この移動は止めない
    guard.setDirty(false)
    guard.skipNext()
    navigate(tablesPath('', ref.schema, ref.table, ref.item), { replace: true })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [switched])
  if (switched) return <Loading />
  if (ref && mode === 'update' && !key)
    return <Navigate to={tablesPath('', ref.schema, ref.table, ref.item)} replace />
  if (state.status === 'failed') return <ErrorView failure={state.failure} onRetry={reload} />
  if (state.status === 'loading' || !ref) return <Loading />
  // 定義を読み直しても入力を捨てないよう、FormView は作り直さない（UI-446）
  return <FormView def={state.def} tableRef={ref} rowKey={key} mode={mode} reloadDef={reload} />
}

export function TableCreatePage() {
  return <TableFormPage mode="create" />
}

export function TableEditPage() {
  return <TableFormPage mode="update" />
}

function Loading() {
  const { t } = useI18n()
  return (
    <section className="ms-page">
      <p role="status">{t('tables.loading')}</p>
    </section>
  )
}

interface Field {
  text: string
  choice?: 'earlier' | 'later'
  refLabel?: string | null
  /** 保存済みの値のラベルを読んでいる間（UI-445）。 */
  refLoading?: boolean
}

function isBool(c: ColumnDef) {
  return c.formPart === 'checkbox' || c.formPart === 'switch'
}

function referenceLocked(c: ColumnDef) {
  return c.reference !== null && c.reference.status !== 'AVAILABLE'
}

function isDateTimeColumn(c: ColumnDef) {
  return c.valueType === 'DATETIME_TZ' || c.valueType === 'DATETIME' || c.formPart === 'datetime'
}

/** 時点の型で表示のタイムゾーンを読めないとき（入力させず、送らない。BIZ-077）。 */
function zoneUnavailable(c: ColumnDef, zone: string | null) {
  return c.valueType === 'DATETIME_TZ' && zone === null
}

/** 時点の値（カラム・参照のラベル・ピッカーの列と条件）を持つか（UI-410・BIZ-077）。 */
function needsZoneFor(def: Definition): boolean {
  return def.detailColumns.some((c) => {
    if (c.valueType === 'DATETIME_TZ') return true
    const ref = c.reference
    if (!ref || ref.status !== 'AVAILABLE') return false
    return (
      ref.labelValueType === 'DATETIME_TZ' ||
      (ref.picker?.searchFields ?? []).some((f) => f.valueType === 'DATETIME_TZ') ||
      (ref.picker?.listColumns ?? []).some((f) => f.valueType === 'DATETIME_TZ')
    )
  })
}

function FormView({
  def,
  tableRef,
  rowKey,
  mode,
  reloadDef,
}: {
  def: Definition
  tableRef: TableRef
  rowKey: Key | null
  mode: 'create' | 'update'
  reloadDef: () => void
}) {
  const { t, language } = useI18n()
  const navigate = useNavigate()
  const toast = useToast()
  const guard = useUnsavedGuard()
  const onForbidden = useForbiddenReload()
  const tableName = useTableName(def)
  const update = mode === 'update'
  const { wait, zone } = useZoneFor(needsZoneFor(def))
  const [row, setRow] = useState<DetailResult | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)
  const [loadCounter, setLoadCounter] = useState(0)
  const [forbidden, setForbidden] = useState(false)
  const [fields, setFields] = useState<Record<string, Field> | null>(null)
  const [initial, setInitial] = useState<Record<string, Field>>({})
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [overlaps, setOverlaps] = useState<Record<string, Overlap>>({})
  const [message, setMessage] = useState<string | null>(null)
  const [announce, setAnnounce] = useState('')
  const [unknown, setUnknown] = useState(false)
  const [resendOpen, setResendOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [slow, setSlow] = useState(false)
  const [picker, setPicker] = useState<ColumnDef | null>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const summary = useRef<HTMLDivElement>(null)
  const resendCancel = useRef<HTMLButtonElement>(null)
  const mounted = useRef(true)
  // 定義を読み直したときに、前の入力を引き継ぐための写し
  const latest = useRef<{ fields: Record<string, Field> | null; initial: Record<string, Field> }>({
    fields: null,
    initial: {},
  })
  const ctx = { t, zone }
  const listPath = tablesPath('', def.schema, def.table, tableRef.item)

  useEffect(() => {
    latest.current = { fields, initial }
  }, [fields, initial])

  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
      guard.setDirty(false)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const editable = (c: ColumnDef, truncated: string[] = []) =>
    (update ? c.editableOnUpdate : c.editableOnCreate) &&
    !truncated.includes(c.column) &&
    !referenceLocked(c)

  // 初めの値。定義を読み直したとき（UI-407）は、今も入力できるカラムの変更だけを残す（UI-446）
  useEffect(() => {
    if (wait) return
    const previous = latest.current
    const merge = (init: Record<string, Field>): Record<string, Field> => {
      if (!previous.fields) return init
      const next = { ...init }
      for (const column of Object.keys(next)) {
        const before = previous.fields[column]
        if (before && before.text !== previous.initial[column]?.text)
          next[column] = { ...before, refLoading: false }
      }
      return next
    }
    const apply = (init: Record<string, Field>) => {
      if (previous.fields) {
        setErrors({})
        setOverlaps({})
      }
      setInitial(init)
      setFields(merge(init))
    }
    if (!update) {
      const init: Record<string, Field> = {}
      for (const c of def.detailColumns) {
        if (!c.editableOnCreate) continue
        // 必須の真偽値だけ false で始める。ほかは空（送らない。UI-444）
        init[c.column] = { text: isBool(c) && c.required ? 'false' : '' }
      }
      apply(init)
      return
    }
    let alive = true
    void call<DetailResult>('POST', '/api/tables/rows/get', {
      schema: def.schema,
      table: def.table,
      definitionId: def.definitionId,
      key: rowKey,
    }).then((r) => {
      if (!alive) return
      if (!r.ok) {
        onForbidden(r.status)
        setFailure(failureOf(r))
        return
      }
      if (r.data.definitionChanged) {
        setAnnounce(t('tables.definitionChanged'))
        reloadDef()
      }
      setRow(r.data)
      const init: Record<string, Field> = {}
      const lookups: { column: string; value: string }[] = []
      for (const c of def.detailColumns) {
        if (!editable(c, r.data.truncatedColumns)) continue
        const raw = r.data.values[c.column] ?? null
        let text = raw ?? ''
        if (c.masked) text = ''
        else if (c.valueType === 'DATETIME_TZ') text = raw && zone ? instantToWall(raw, zone) : ''
        else if (c.valueType === 'DATETIME' && raw) text = raw.replace('T', ' ')
        const lookup = c.reference?.kind === 'LOOKUP' && c.reference.status === 'AVAILABLE'
        if (lookup && raw) lookups.push({ column: c.column, value: raw })
        init[c.column] = { text, refLabel: null, refLoading: lookup && Boolean(raw) }
      }
      apply(init)
      // LOOKUP の保存済みの値のラベルを引く（読み込みの間は欄に aria-busy）
      for (const { column, value } of lookups) {
        void call<{ rows: { label: string | null }[] }>('POST', '/api/tables/reference/rows', {
          schema: def.schema,
          table: def.table,
          column,
          value,
        }).then((lr) => {
          if (!alive) return
          const label = lr.ok ? (lr.data.rows[0]?.label ?? null) : null
          const patch = (prev: Record<string, Field> | null) => {
            const f = prev?.[column]
            if (!prev || !f) return prev
            // 読み込みの間に選び直した値にはラベルを当てない
            return {
              ...prev,
              [column]: f.text === value ? { ...f, refLabel: label, refLoading: false } : f,
            }
          }
          setFields(patch)
          setInitial((prev) => patch(prev) ?? prev)
        })
      }
    })
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [wait, def, loadCounter])

  useEffect(() => {
    if (fields) heading.current?.focus()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [fields !== null])

  const changed = useMemo(() => {
    if (!fields) return [] as string[]
    return Object.keys(fields).filter((k) => fields[k].text !== initial[k]?.text)
  }, [fields, initial])

  useEffect(() => {
    guard.setDirty(changed.length > 0, {
      title: t('tables.unsaved.title'),
      message: t('tables.unsaved.message'),
      leave: t('tables.unsaved.leave'),
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [changed.length])

  if (forbidden) {
    return (
      <ErrorView
        failure={{ status: 403, code: 'ACCESS_DENIED', networkError: false }}
        forbiddenKey="tables.error.forbiddenWrite"
      />
    )
  }
  if (failure) {
    return (
      <ErrorView
        failure={failure}
        onRetry={() => {
          setFailure(null)
          setLoadCounter((n) => n + 1)
        }}
        onBackToList={() => navigate(listPath)}
      />
    )
  }
  if (wait || !fields) return <Loading />

  const label = row
    ? rowLabel(def.detailColumns, def.rowLabelColumns, { ...row.values, ...row.key }, ctx)
    : ''
  const setField = (column: string, patch: Partial<Field>) =>
    setFields((prev) => prev && { ...prev, [column]: { ...prev[column], ...patch } })

  /** 日時の欄の確かめ（欄を離れたとき・2択の選択のとき。UI-443）。空の欄は確かめない。 */
  const checkDateField = (c: ColumnDef, f: Field) => {
    if (f.text === '' || zoneUnavailable(c, zone)) return
    const r = checkDateTime(f.text, c.valueType === 'DATETIME_TZ' ? zone : null, t, f.choice)
    setErrors((prev) => {
      const next = { ...prev }
      if (r.kind === 'error') next[c.column] = r.message
      else if (r.kind === 'overlap')
        next[c.column] = t('tables.datetime.overlap', { zone: zone ?? '' })
      else delete next[c.column]
      return next
    })
    setOverlaps((prev) => {
      const next = { ...prev }
      if (r.kind === 'overlap') next[c.column] = r.overlap
      else delete next[c.column]
      return next
    })
  }

  /** 確かめて送る値を作る。誤りがあれば null。 */
  const buildValues = (): Record<string, string | null> | null => {
    const found: Record<string, string> = {}
    const overlapNext: Record<string, Overlap> = {}
    const values: Record<string, string | null> = {}
    for (const c of def.detailColumns) {
      if (!(c.column in fields)) {
        if (!update && c.required && referenceLocked(c))
          found[c.column] = t('tables.form.requiredReference')
        continue
      }
      const f = fields[c.column]
      // 表示のタイムゾーンを読めない時点の欄は送らない（必須の作成は保存できない）
      if (zoneUnavailable(c, zone)) {
        if (!update && c.required) found[c.column] = t('displayTime.unavailable')
        continue
      }
      const reason = fieldReason(c, f.text, update)
      if (reason) {
        found[c.column] = t(`tables.error.${reason}`)
        continue
      }
      let value: string | null = f.text
      if ((c.valueType === 'DATETIME_TZ' || c.valueType === 'DATETIME') && f.text !== '') {
        const r = checkDateTime(f.text, c.valueType === 'DATETIME_TZ' ? zone : null, t, f.choice)
        if (r.kind === 'error') {
          found[c.column] = r.message
          continue
        }
        if (r.kind === 'overlap') {
          overlapNext[c.column] = r.overlap
          found[c.column] = t('tables.datetime.overlap', { zone: zone ?? '' })
          continue
        }
        value = r.value
      }
      if (update) {
        if (f.text === initial[c.column]?.text) continue
        if (c.masked && f.text === '') continue
        if (f.text === '') value = c.valueType === 'STRING' ? '' : null
      } else if (f.text === '') {
        continue
      }
      values[c.column] = value
    }
    setOverlaps(overlapNext)
    setErrors(found)
    if (Object.keys(found).length > 0) {
      setMessage(null)
      window.setTimeout(() => summary.current?.focus(), 0)
      return null
    }
    return values
  }

  /** 定義が変わった（409・知らない項目の 400）: 定義を読み直し、残した入力を確かめてもらう（UI-446）。 */
  const definitionChanged = () => {
    setErrors({})
    setOverlaps({})
    setMessage(t('tables.form.definitionChanged'))
    reloadDef()
  }

  const send = async (values: Record<string, string | null>) => {
    setBusy(true)
    setMessage(null)
    const timer = window.setTimeout(() => setSlow(true), 5000)
    const body: Record<string, unknown> = {
      schema: def.schema,
      table: def.table,
      definitionId: def.definitionId,
      values,
    }
    if (update) body.key = rowKey
    const r = await call<{ key?: Key }>(update ? 'PATCH' : 'POST', '/api/tables/rows', body, true)
    window.clearTimeout(timer)
    setSlow(false)
    setBusy(false)
    if (!mounted.current) return
    // 保存した: 作成 201・更新 200 で JSON の本文（UI-446）
    if (
      r.ok &&
      r.status === (update ? 200 : 201) &&
      r.data !== null &&
      typeof r.data === 'object'
    ) {
      guard.setDirty(false)
      guard.skipNext()
      toast.show({ message: t(update ? 'tables.updated' : 'tables.created'), variant: 'success' })
      const key = update ? rowKey : r.data.key
      if (key && def.operations.includes('DETAIL')) {
        navigate(tablesPath('row', def.schema, def.table, tableRef.item), {
          state: { rowToken: putRowToken(def.schema, def.table, key) },
        })
      } else {
        navigate(listPath)
      }
      return
    }
    const f = failureOf(r)
    // 保存されたか分からない（期待と違う 2xx・通信の失敗・表に無い組）
    if (r.ok || !isNotSaved(f)) {
      setUnknown(true)
      setMessage(t('tables.form.unknown'))
      return
    }
    setUnknown(false)
    if (f.status === 403) {
      onForbidden(403)
      guard.setDirty(false)
      setForbidden(true)
      return
    }
    const fieldErrors = r.problem.fieldErrors ?? []
    const mapped: Record<string, string> = {}
    for (const fe of fieldErrors) {
      if (!fe.field) continue
      const msg =
        fe.reason === 'PATTERN_MISMATCH' && fe.message
          ? fe.message[language]
          : t(`tables.error.${fe.reason}`)
      mapped[fe.field] = msg
    }
    setErrors(mapped)
    switch (f.code) {
      case 'VALIDATION_FAILED':
        // 今の定義に無い項目の誤りは、定義が変わったと見なす（UI-407）
        if (
          fieldErrors.some(
            (fe) => fe.field && !def.detailColumns.some((c) => c.column === fe.field),
          )
        ) {
          definitionChanged()
          return
        }
        window.setTimeout(() => summary.current?.focus(), 0)
        if (Object.keys(mapped).length === 0) setMessage(t('tables.error.fallback'))
        return
      case 'BUSINESS_DUPLICATE_VALUE':
        setMessage(t('tables.form.duplicate'))
        return
      case 'BUSINESS_REFERENCE_NOT_FOUND':
        setMessage(t('tables.form.referenceNotFound'))
        return
      case 'BUSINESS_SAVE_REJECTED':
        setMessage(t('tables.form.saveRejected'))
        return
      case 'BUSINESS_TARGET_DB_UNAVAILABLE':
        setMessage(t('tables.form.unavailable'))
        return
      case 'BUSINESS_WRITE_NOT_CONFIGURED':
        setMessage(t('tables.form.writeNotConfigured'))
        return
      case 'BUSINESS_DEFINITION_CHANGED':
        definitionChanged()
        return
      default:
        setMessage(t(failureMessage(f)))
    }
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (busy) return
    const values = buildValues()
    if (!values) return
    if (update && Object.keys(values).length === 0) {
      setMessage(t('tables.form.noChange'))
      return
    }
    if (unknown) {
      setResendOpen(true)
      return
    }
    void send(values)
  }

  const errorCount = Object.keys(errors).length
  return (
    <section className="ms-page">
      <h1 ref={heading} tabIndex={-1}>
        {update
          ? t('tables.form.editTitle', { table: tableName, label })
          : t('tables.form.createTitle', { table: tableName })}
      </h1>
      <div className="ms-visually-hidden" aria-live="polite">
        {announce}
      </div>
      {needsZoneFor(def) && <ZoneNotice />}
      {errorCount > 0 && (
        <div ref={summary} tabIndex={-1} role="alert">
          <Alert variant="danger">{t('tables.form.summary', { n: errorCount })}</Alert>
        </div>
      )}
      {message && (
        <div role="alert">
          <Alert variant={unknown ? 'warning' : 'danger'}>
            {message}
            {unknown && (
              <>
                {' '}
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() => {
                    guard.setDirty(false)
                    if (update && rowKey) {
                      navigate(tablesPath('row', def.schema, def.table, tableRef.item), {
                        state: { rowToken: putRowToken(def.schema, def.table, rowKey) },
                      })
                    } else {
                      navigate(listPath)
                    }
                  }}
                >
                  {update ? t('tables.form.checkRow') : t('tables.form.checkList')}
                </Button>
              </>
            )}
          </Alert>
        </div>
      )}
      <form noValidate onSubmit={submit} className="ms-form ms-narrow-form">
        {def.detailColumns.map((c) => {
          const name = labelText(c.displayName, language, c.column)
          if (!(c.column in fields)) {
            if (!update && !referenceLocked(c)) return null
            const raw = row?.values[c.column] ?? row?.key?.[c.column] ?? null
            return (
              <div key={c.column} className="ms-readonly-field">
                <div className="ms-field-label">
                  {name} {!referenceLocked(c) && t('tables.form.readOnly')}
                </div>
                {(update || referenceLocked(c)) && (
                  <ValueText column={c} value={c.masked ? null : raw} ctx={ctx} />
                )}
                {c.reference?.status === 'NO_PERMISSION' && (
                  <p className="ms-help">{t('tables.reference.noPermission')}</p>
                )}
                {c.reference?.status === 'TOO_MANY' && (
                  <p className="ms-help">{t('tables.reference.tooMany')}</p>
                )}
              </div>
            )
          }
          const field = fields[c.column]
          return (
            <InputFor
              key={c.column}
              column={c}
              name={name}
              field={field}
              error={errors[c.column]}
              update={update}
              zone={zone}
              busy={busy}
              overlap={overlaps[c.column] ?? null}
              onChange={(patch) => setField(c.column, patch)}
              onDateCheck={(patch) => checkDateField(c, { ...field, ...patch })}
              onPick={() => setPicker(c)}
            />
          )
        })}
        <SlowNotice show={slow} />
        <div className="ms-actions">
          <Button
            type="submit"
            variant="primary"
            loading={busy}
            aria-disabled={busy}
            aria-busy={busy}
          >
            {busy ? t('tables.form.saving') : t('tables.form.save')}
          </Button>
          <Button
            type="button"
            variant="secondary"
            disabled={busy}
            onClick={() => {
              if (update && rowKey) {
                navigate(tablesPath('row', def.schema, def.table, tableRef.item), {
                  state: { rowToken: putRowToken(def.schema, def.table, rowKey) },
                })
              } else {
                navigate(listPath)
              }
            }}
          >
            {t('tables.form.cancel')}
          </Button>
        </div>
      </form>
      {picker && picker.reference?.picker && (
        <ReferencePicker
          def={def}
          column={picker.column}
          name={labelText(picker.displayName, language, picker.column)}
          searchFields={picker.reference.picker.searchFields}
          listColumns={picker.reference.picker.listColumns}
          labelValueType={picker.reference.labelValueType}
          zone={zone}
          onClose={() => {
            const column = picker.column
            setPicker(null)
            window.setTimeout(
              () =>
                document.querySelector<HTMLElement>(`[data-pick="${CSS.escape(column)}"]`)?.focus(),
              0,
            )
          }}
          onSelect={(value, refLabel) => {
            const column = picker.column
            setField(column, { text: value, refLabel, refLoading: false })
            setPicker(null)
            window.setTimeout(
              () =>
                document.querySelector<HTMLElement>(`[data-pick="${CSS.escape(column)}"]`)?.focus(),
              0,
            )
          }}
        />
      )}
      <Modal
        open={resendOpen}
        onClose={() => setResendOpen(false)}
        title={t('tables.form.resendTitle')}
        role="alertdialog"
        closeOnBackdropClick={false}
        initialFocusRef={resendCancel}
        closeLabel={t('common.close')}
      >
        <p>{update ? t('tables.form.resendUpdate') : t('tables.form.resendCreate')}</p>
        <div className="ms-actions">
          <Button
            variant="primary"
            onClick={() => {
              setResendOpen(false)
              const values = buildValues()
              if (values) void send(values)
            }}
          >
            {t('tables.form.resend')}
          </Button>
          <Button ref={resendCancel} variant="secondary" onClick={() => setResendOpen(false)}>
            {t('common.cancel')}
          </Button>
        </div>
      </Modal>
    </section>
  )
}

/** 真偽値の部品の誤り（項目の下に出し、aria-invalid・aria-describedby で結ぶ。UI-442）。 */
function BoolError({ id, error }: { id: string; error?: string }) {
  return error ? (
    <p className="ms-error" role="alert" id={id}>
      {error}
    </p>
  ) : null
}

function InputFor({
  column: c,
  name,
  field,
  error,
  update,
  zone,
  busy,
  overlap,
  onChange,
  onDateCheck,
  onPick,
}: {
  column: ColumnDef
  name: string
  field: Field
  error?: string
  update: boolean
  zone: string | null
  busy: boolean
  overlap: Overlap | null
  onChange: (patch: Partial<Field>) => void
  onDateCheck: (patch: Partial<Field>) => void
  onPick: () => void
}) {
  const { t, language } = useI18n()
  const errorId = useId()
  const lookupRef = useRef<HTMLInputElement>(null)
  const label = requiredLabel(name, c.required, t)
  const invalid = error ? { 'aria-invalid': true as const, 'aria-describedby': errorId } : {}
  const helps: string[] = []
  if (c.valueType === 'STRING' && !c.reference) {
    helps.push(t('tables.form.maxLength', { n: Math.min(c.maxLength ?? 10_000, 10_000) }))
    if (update && !c.required && !c.masked) helps.push(t('tables.form.emptyString'))
  }
  const ref = c.reference
  if (ref?.kind === 'LOOKUP' && ref.status === 'AVAILABLE') {
    const refLabel = formatRefLabel(field.refLabel ?? null, ref.labelValueType, { t, zone })
    const display = field.text === '' ? '' : refLabel ? `${refLabel} (${field.text})` : field.text
    return (
      <div className="ms-lookup">
        <FormField label={label} helperText={t('tables.reference.help')} error={error}>
          <TextInput
            ref={lookupRef}
            value={display}
            readOnly
            aria-busy={field.refLoading || undefined}
            aria-required={c.required || undefined}
          />
        </FormField>
        <div className="ms-actions">
          <Button
            type="button"
            size="sm"
            variant="secondary"
            data-pick={c.column}
            disabled={busy}
            aria-label={t('tables.reference.chooseFor', { name })}
            onClick={onPick}
          >
            {t('tables.reference.choose')}
          </Button>
          {c.nullable && !c.required && (
            <Button
              type="button"
              size="sm"
              variant="ghost"
              disabled={busy}
              aria-label={t('tables.reference.clearFor', { name })}
              onClick={() => {
                // 値とラベルを消して欄へフォーカスを移す（UI-445）
                onChange({ text: '', refLabel: null, refLoading: false })
                lookupRef.current?.focus()
              }}
            >
              {t('tables.reference.clear')}
            </Button>
          )}
        </div>
      </div>
    )
  }
  if (ref?.kind === 'REFERENCE' && ref.status === 'AVAILABLE') {
    const options = (ref.options ?? []).map((o) => {
      const optionLabel = formatRefLabel(o.label, ref.labelValueType, { t, zone })
      return { value: o.value, label: optionLabel ? `${optionLabel} (${o.value})` : o.value }
    })
    if (field.text !== '' && !options.some((o) => o.value === field.text))
      options.unshift({ value: field.text, label: field.text })
    if (options.length === 0) {
      return (
        <FormField
          label={label}
          error={error}
          helperText={
            c.required
              ? t('tables.reference.requiredNoCandidates')
              : t('tables.reference.noCandidates')
          }
        >
          <TextInput value="" readOnly />
        </FormField>
      )
    }
    const withBlank =
      c.required && field.text !== ''
        ? options
        : [{ value: '', label: t('tables.form.notSelected') }, ...options]
    return (
      <FormField label={label} error={error}>
        <Select
          options={withBlank}
          value={field.text}
          disabled={busy}
          onChange={(v) => onChange({ text: v })}
          aria-required={c.required}
        />
      </FormField>
    )
  }
  if (isDateTimeColumn(c)) {
    return (
      <DateTimeField
        name={c.column}
        label={label}
        value={field.text}
        onChange={(v) => onChange({ text: v, choice: undefined })}
        onBlur={() => onDateCheck({})}
        zone={c.valueType === 'DATETIME_TZ' ? zone : null}
        unavailable={zoneUnavailable(c, zone)}
        error={error}
        overlap={overlap}
        choice={field.choice}
        onChoose={(choice) => {
          onChange({ choice })
          onDateCheck({ choice })
        }}
        readOnly={busy}
        required={c.required}
      />
    )
  }
  switch (c.formPart) {
    case 'checkbox':
      return (
        <div>
          <Checkbox
            label={label}
            checked={field.text === 'true'}
            disabled={busy}
            onChange={(v) => onChange({ text: v ? 'true' : 'false' })}
            {...invalid}
          />
          <BoolError id={errorId} error={error} />
        </div>
      )
    case 'switch':
      return (
        <div>
          <Switch
            label={label}
            checked={field.text === 'true'}
            disabled={busy}
            onChange={(v) => onChange({ text: v ? 'true' : 'false' })}
            {...invalid}
          />
          <BoolError id={errorId} error={error} />
        </div>
      )
    case 'radio':
      // 誤り・必須を選択肢の組に結ぶため、RadioGroup ではなく radiogroup を組む（UI-441・UI-442）
      return (
        <div>
          <fieldset
            className="mycui-radio-group"
            role="radiogroup"
            aria-required={c.required || undefined}
            {...invalid}
          >
            <legend className="mycui-radio-group-legend">{label}</legend>
            {c.choices.map((o) => (
              <Radio
                key={o.value}
                name={`field-${c.column}`}
                value={o.value}
                label={labelText(o.label, language, o.value)}
                checked={field.text === o.value}
                disabled={busy}
                onChange={(checked) => {
                  if (checked) onChange({ text: o.value })
                }}
              />
            ))}
          </fieldset>
          <BoolError id={errorId} error={error} />
        </div>
      )
    case 'select': {
      const options = c.choices.map((o) => ({
        value: o.value,
        label: labelText(o.label, language, o.value),
      }))
      const withBlank =
        c.required && field.text !== ''
          ? options
          : [{ value: '', label: t('tables.form.notSelected') }, ...options]
      return (
        <FormField label={label} error={error}>
          <Select
            options={withBlank}
            value={field.text}
            disabled={busy}
            onChange={(v) => onChange({ text: v })}
            aria-required={c.required}
          />
        </FormField>
      )
    }
    case 'textarea':
      return (
        <FormField label={label} error={error} helperText={helps.join(' ') || undefined}>
          <Textarea
            rows={4}
            value={field.text}
            readOnly={busy}
            onChange={(v) => onChange({ text: v })}
            autoComplete="off"
            aria-required={c.required}
          />
        </FormField>
      )
    case 'password':
      return (
        <FormField
          label={label}
          error={error}
          helperText={update ? t('tables.form.passwordHelp') : helps.join(' ') || undefined}
        >
          <TextInput
            type="password"
            autoComplete="new-password"
            value={field.text}
            readOnly={busy}
            onChange={(v) => onChange({ text: v })}
            aria-required={c.required}
          />
        </FormField>
      )
    case 'date':
      return (
        <FormField label={label} error={error} helperText={t('tables.form.dateHelp')}>
          <TextInput
            type="date"
            value={field.text}
            readOnly={busy}
            onChange={(v) => onChange({ text: v })}
            autoComplete="off"
            aria-required={c.required}
          />
        </FormField>
      )
    case 'number': {
      const textual = c.valueType === 'BIG_INTEGER' || c.valueType === 'DECIMAL'
      return (
        <FormField
          label={label}
          error={error}
          helperText={textual ? t('tables.form.decimalHelp') : undefined}
        >
          <TextInput
            type={textual ? 'text' : 'number'}
            inputMode={textual ? 'decimal' : undefined}
            value={field.text}
            readOnly={busy}
            onChange={(v) => onChange({ text: v })}
            autoComplete="off"
            aria-required={c.required}
          />
        </FormField>
      )
    }
    default:
      return (
        <FormField label={label} error={error} helperText={helps.join(' ') || undefined}>
          <TextInput
            type="text"
            value={field.text}
            readOnly={busy}
            onChange={(v) => onChange({ text: v })}
            autoComplete="off"
            aria-required={c.required}
          />
        </FormField>
      )
  }
}
