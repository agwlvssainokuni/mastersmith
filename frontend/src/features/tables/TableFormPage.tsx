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
  RadioGroup,
  Select,
  Switch,
  Textarea,
  TextInput,
  useToast,
} from 'make-you-chic-ui'
import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { tablesPath } from '../../app/shell/navigation'
import { useUnsavedGuard } from '../../app/unsaved/UnsavedGuard'
import { instantToWall } from './datetime'
import { ErrorView, failureMessage, failureOf, type Failure } from './ErrorView'
import { rowLabel } from './format'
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
import { useDefinition, useTableName, useTableRef, useZoneFor, type TableRef } from './useTablePage'
import { fieldReason } from './validateField'

/** 作成・更新（UI-440〜UI-447）。 */
export function TableFormPage({ mode }: { mode: 'create' | 'update' }) {
  const ref = useTableRef()
  const location = useLocation()
  const token = (location.state as { rowToken?: unknown } | null)?.rowToken
  const key = ref && mode === 'update' ? getRowToken(token, ref.schema, ref.table) : null
  const { state, reload } = useDefinition(ref, mode === 'create' ? 'CREATE' : 'UPDATE')
  if (ref && mode === 'update' && !key)
    return <Navigate to={tablesPath('', ref.schema, ref.table, ref.item)} replace />
  if (state.status === 'failed') return <ErrorView failure={state.failure} onRetry={reload} />
  if (state.status === 'loading' || !ref) return <Loading />
  return (
    <FormView
      key={JSON.stringify(state.def.definitionId)}
      def={state.def}
      tableRef={ref}
      rowKey={key}
      mode={mode}
      reloadDef={reload}
    />
  )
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
}

function isBool(c: ColumnDef) {
  return c.formPart === 'checkbox' || c.formPart === 'switch'
}

function referenceLocked(c: ColumnDef) {
  return c.reference !== null && c.reference.status !== 'AVAILABLE'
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
  const tableName = useTableName(def)
  const update = mode === 'update'
  const { wait, zone } = useZoneFor(def.detailColumns.some((c) => c.valueType === 'DATETIME_TZ'))
  const [row, setRow] = useState<DetailResult | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)
  const [forbidden, setForbidden] = useState(false)
  const [fields, setFields] = useState<Record<string, Field> | null>(null)
  const [initial, setInitial] = useState<Record<string, Field>>({})
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [overlaps, setOverlaps] = useState<Record<string, Overlap>>({})
  const [message, setMessage] = useState<string | null>(null)
  const [unknown, setUnknown] = useState(false)
  const [resendOpen, setResendOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [slow, setSlow] = useState(false)
  const [picker, setPicker] = useState<ColumnDef | null>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const summary = useRef<HTMLDivElement>(null)
  const resendCancel = useRef<HTMLButtonElement>(null)
  const mounted = useRef(true)
  const ctx = { t, zone }
  const listPath = tablesPath('', def.schema, def.table, tableRef.item)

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

  // 初めの値
  useEffect(() => {
    if (wait) return
    if (!update) {
      const init: Record<string, Field> = {}
      for (const c of def.detailColumns) {
        if (!c.editableOnCreate) continue
        init[c.column] = { text: isBool(c) ? 'false' : '' }
      }
      setInitial(init)
      setFields(init)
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
        setFailure(failureOf(r))
        return
      }
      setRow(r.data)
      const init: Record<string, Field> = {}
      for (const c of def.detailColumns) {
        if (!editable(c, r.data.truncatedColumns)) continue
        const raw = r.data.values[c.column] ?? null
        let text = raw ?? ''
        if (c.masked) text = ''
        else if (c.valueType === 'DATETIME_TZ' && raw && zone) text = instantToWall(raw, zone)
        else if (c.valueType === 'DATETIME' && raw) text = raw.replace('T', ' ')
        init[c.column] = { text, refLabel: null }
      }
      setInitial(init)
      setFields(init)
      // LOOKUP の保存済みの値のラベルを引く
      for (const c of def.detailColumns) {
        const v = r.data.values[c.column]
        if (c.reference?.kind === 'LOOKUP' && c.reference.status === 'AVAILABLE' && v) {
          void call<{ rows: { label: string | null }[] }>('POST', '/api/tables/reference/rows', {
            schema: def.schema,
            table: def.table,
            column: c.column,
            value: v,
          }).then((lr) => {
            if (!alive || !lr.ok) return
            const label = lr.data.rows[0]?.label ?? null
            setFields(
              (prev) => prev && { ...prev, [c.column]: { ...prev[c.column], refLabel: label } },
            )
            setInitial((prev) => ({ ...prev, [c.column]: { ...prev[c.column], refLabel: label } }))
          })
        }
      }
    })
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [wait])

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
    return <ErrorView failure={failure} onBackToList={() => navigate(listPath)} />
  }
  if (wait || !fields) return <Loading />

  const label = row
    ? rowLabel(def.detailColumns, def.rowLabelColumns, { ...row.values, ...row.key }, ctx)
    : ''
  const setField = (column: string, patch: Partial<Field>) =>
    setFields((prev) => prev && { ...prev, [column]: { ...prev[column], ...patch } })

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
      } else if (f.text === '' && !isBool(c)) {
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
    if (r.ok && r.data && typeof r.data === 'object') {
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
    if (r.ok) {
      setUnknown(true)
      setMessage(t('tables.form.unknown'))
      return
    }
    const code = f.code
    const notSaved = new Set([
      'VALIDATION_FAILED',
      'ACCESS_DENIED',
      'BUSINESS_ROW_NOT_FOUND',
      'BUSINESS_TABLE_NOT_FOUND',
      'BUSINESS_DSL_NOT_APPLIED',
      'BUSINESS_ROW_OPERATION_NOT_ALLOWED',
      'BUSINESS_ROW_NOT_UNIQUE',
      'BUSINESS_TARGET_DB_MISMATCH',
      'BUSINESS_DEFINITION_CHANGED',
      'BUSINESS_WRITE_NOT_CONFIGURED',
      'BUSINESS_DUPLICATE_VALUE',
      'BUSINESS_REFERENCE_NOT_FOUND',
      'BUSINESS_SAVE_REJECTED',
      'PAYLOAD_TOO_LARGE',
      'BUSINESS_TARGET_DB_UNAVAILABLE',
    ])
    if (
      f.networkError ||
      !code ||
      !notSaved.has(code) ||
      (f.status >= 500 && code !== 'BUSINESS_TARGET_DB_UNAVAILABLE')
    ) {
      setUnknown(true)
      setMessage(t('tables.form.unknown'))
      return
    }
    setUnknown(false)
    if (f.status === 403) {
      guard.setDirty(false)
      setForbidden(true)
      return
    }
    const fieldErrors = r.ok ? [] : (r.problem.fieldErrors ?? [])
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
    switch (code) {
      case 'VALIDATION_FAILED':
        if (
          fieldErrors.some(
            (fe) => fe.field && !def.detailColumns.some((c) => c.column === fe.field),
          )
        ) {
          reloadDef()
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
        toast.show({ message: t('tables.form.definitionChanged'), variant: 'warning' })
        reloadDef()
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
      {def.detailColumns.some((c) => c.valueType === 'DATETIME_TZ') && <ZoneNotice />}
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
          return (
            <InputFor
              key={c.column}
              column={c}
              name={name}
              field={fields[c.column]}
              error={errors[c.column]}
              update={update}
              zone={zone}
              busy={busy}
              overlap={overlaps[c.column] ?? null}
              onChange={(patch) => setField(c.column, patch)}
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
            setField(column, { text: value, refLabel })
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
  onPick: () => void
}) {
  const { t, language } = useI18n()
  const label = requiredLabel(name, c.required, t)
  const helps: string[] = []
  if (c.valueType === 'STRING' && !c.reference) {
    helps.push(t('tables.form.maxLength', { n: Math.min(c.maxLength ?? 10_000, 10_000) }))
    if (update && !c.required && !c.masked) helps.push(t('tables.form.emptyString'))
  }
  const ref = c.reference
  if (ref?.kind === 'LOOKUP' && ref.status === 'AVAILABLE') {
    const display =
      field.text === '' ? '' : field.refLabel ? `${field.refLabel} (${field.text})` : field.text
    return (
      <div className="ms-lookup">
        <FormField label={label} helperText={t('tables.reference.help')} error={error}>
          <TextInput value={display} readOnly />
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
              onClick={() => onChange({ text: '', refLabel: null })}
            >
              {t('tables.reference.clear')}
            </Button>
          )}
        </div>
      </div>
    )
  }
  if (ref?.kind === 'REFERENCE' && ref.status === 'AVAILABLE') {
    const options = (ref.options ?? []).map((o) => ({
      value: o.value,
      label: o.label ? `${o.label} (${o.value})` : o.value,
    }))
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
  if (c.valueType === 'DATETIME_TZ' || c.valueType === 'DATETIME' || c.formPart === 'datetime') {
    return (
      <DateTimeField
        name={c.column}
        label={label}
        value={field.text}
        onChange={(v) => onChange({ text: v, choice: undefined })}
        zone={c.valueType === 'DATETIME_TZ' ? zone : null}
        error={error}
        overlap={overlap}
        choice={field.choice}
        onChoose={(choice) => onChange({ choice })}
        readOnly={busy}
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
          />
          {error && (
            <p className="ms-error" role="alert">
              {error}
            </p>
          )}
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
          />
          {error && (
            <p className="ms-error" role="alert">
              {error}
            </p>
          )}
        </div>
      )
    case 'radio':
      return (
        <div>
          <RadioGroup
            name={`field-${c.column}`}
            legend={label}
            value={field.text}
            disabled={busy}
            options={c.choices.map((o) => ({
              value: o.value,
              label: labelText(o.label, language, o.value),
            }))}
            onChange={(v) => onChange({ text: v })}
          />
          {error && (
            <p className="ms-error" role="alert">
              {error}
            </p>
          )}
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
