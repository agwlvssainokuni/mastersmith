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

import { Alert, Button, FormField, Modal, Select, TextInput } from 'make-you-chic-ui'
import { useRef, useState, type FormEvent } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { NullValue } from '../../shared/ui/Time'
import { formatRefLabel } from './format'
import { checkDateTime, DateTimeField, type Overlap } from './parts'
import { readable } from './search'
import { call, labelText, type Definition, type PickerField, type ValueType } from './tablesApi'
import { useForbiddenReload } from './useTablePage'

interface PickerRow {
  value: string
  label: string | null
  cells: (string | null)[]
}

interface Props {
  def: Definition
  column: string
  name: string
  searchFields: PickerField[]
  listColumns: PickerField[]
  /** ラベルのカラムの型（日時のラベルを書式にする）。 */
  labelValueType?: ValueType
  zone: string | null
  onSelect: (value: string, label: string | null) => void
  onClose: () => void
}

type Entry = { column: string; value: string }

function isDateTime(f: PickerField) {
  return f.valueType === 'DATETIME_TZ' || f.valueType === 'DATETIME'
}

/** 参照ピッカー（UI-445）。 */
export function ReferencePicker({
  def,
  column,
  name,
  searchFields,
  listColumns,
  labelValueType,
  zone,
  onSelect,
  onClose,
}: Props) {
  const { t, language } = useI18n()
  const onForbidden = useForbiddenReload()
  const [conditions, setConditions] = useState<Record<string, string>>({})
  const [choices, setChoices] = useState<Record<string, 'earlier' | 'later'>>({})
  const [overlaps, setOverlaps] = useState<Record<string, Overlap>>({})
  const [error, setError] = useState<string | null>(null)
  const [status, setStatus] = useState<'initial' | 'searching' | 'done' | 'failed' | 'forbidden'>(
    'initial',
  )
  const [rows, setRows] = useState<PickerRow[]>([])
  const [page, setPage] = useState(1)
  const [hasNext, setHasNext] = useState(false)
  // 最後に検索した条件（ページ送り・再度検索は入力の途中の値でなく、これで送る）
  const [searched, setSearched] = useState<Entry[] | null>(null)
  const firstRef = useRef<HTMLInputElement>(null)
  const firstSelectRef = useRef<HTMLSelectElement>(null)
  const ctx = { t, zone }

  /** 入力を確かめて送る条件にする。誤りがあれば null（UI-443・UI-445）。 */
  const buildEntries = (): Entry[] | null => {
    const entries: Entry[] = []
    const overlapNext: Record<string, Overlap> = {}
    let message: string | null = null
    for (const f of searchFields) {
      const v = conditions[f.column] ?? ''
      if (v === '') {
        entries.push({ column: f.column, value: '' })
        continue
      }
      if ([...v].length > 1000) {
        message ??= t('tables.picker.tooLong')
        continue
      }
      if (isDateTime(f)) {
        const tz = f.valueType === 'DATETIME_TZ'
        if (tz && zone === null) {
          message ??= t('displayTime.unavailable')
          continue
        }
        const c = checkDateTime(v, tz ? zone : null, t, choices[f.column])
        if (c.kind === 'error') {
          message ??= c.message
          continue
        }
        if (c.kind === 'overlap') {
          overlapNext[f.column] = c.overlap
          message ??= t('tables.datetime.overlap', { zone: zone ?? '' })
          continue
        }
        entries.push({ column: f.column, value: c.value })
        continue
      }
      if (f.operator === 'EQUALS' && !readable(f.valueType, v)) {
        message ??= t('tables.picker.invalid')
        continue
      }
      entries.push({ column: f.column, value: v })
    }
    setOverlaps(overlapNext)
    if (message) {
      setError(message)
      return null
    }
    if (entries.every((e) => e.value === '')) {
      setError(t('tables.picker.emptyCondition'))
      return null
    }
    setError(null)
    return entries
  }

  const search = async (target: number, entries: Entry[]) => {
    setStatus('searching')
    const r = await call<{ rows: PickerRow[]; page: number; hasNext: boolean }>(
      'POST',
      '/api/tables/reference/rows',
      {
        schema: def.schema,
        table: def.table,
        column,
        conditions: entries,
        page: target,
      },
    )
    if (r.ok) {
      setRows(r.data.rows)
      setPage(target)
      setHasNext(r.data.hasNext)
      setStatus('done')
    } else if (r.status === 403) {
      onForbidden(403)
      setStatus('forbidden')
    } else if (r.status === 400) {
      setError(t('tables.picker.invalid'))
      setStatus('initial')
    } else {
      setStatus('failed')
    }
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const entries = buildEntries()
    if (!entries) return
    setSearched(entries)
    void search(1, entries)
  }

  const label = (row: PickerRow) => formatRefLabel(row.label, labelValueType, ctx) ?? row.value

  return (
    <Modal
      open
      onClose={onClose}
      title={t('tables.picker.title', { name })}
      size="lg"
      closeOnBackdropClick={false}
      initialFocusRef={searchFields[0]?.valueType === 'BOOLEAN' ? firstSelectRef : firstRef}
      closeLabel={t('common.close')}
    >
      <form noValidate onSubmit={submit} className="ms-form">
        {searchFields.map((f, i) => {
          const fieldName = labelText(f.displayName, language, f.column)
          const fieldLabel =
            f.operator === 'CONTAINS'
              ? t('tables.picker.contains', { name: fieldName })
              : t('tables.picker.equals', { name: fieldName })
          if (f.valueType === 'BOOLEAN') {
            return (
              <FormField key={f.column} label={fieldLabel}>
                <Select
                  ref={i === 0 ? firstSelectRef : undefined}
                  value={conditions[f.column] ?? ''}
                  options={[
                    { value: '', label: t('tables.picker.unspecified') },
                    { value: 'true', label: t('tables.value.yes') },
                    { value: 'false', label: t('tables.value.no') },
                  ]}
                  onChange={(v) => setConditions({ ...conditions, [f.column]: v })}
                />
              </FormField>
            )
          }
          if (isDateTime(f)) {
            const tz = f.valueType === 'DATETIME_TZ'
            return (
              <DateTimeField
                key={f.column}
                name={`picker-${f.column}`}
                label={fieldLabel}
                value={conditions[f.column] ?? ''}
                zone={tz ? zone : null}
                unavailable={tz && zone === null}
                inputRef={i === 0 ? firstRef : undefined}
                overlap={overlaps[f.column] ?? null}
                choice={choices[f.column]}
                onChange={(v) => {
                  setConditions({ ...conditions, [f.column]: v })
                  setChoices((prev) => {
                    const next = { ...prev }
                    delete next[f.column]
                    return next
                  })
                }}
                onChoose={(choice) => setChoices({ ...choices, [f.column]: choice })}
              />
            )
          }
          return (
            <FormField key={f.column} label={fieldLabel}>
              <TextInput
                ref={i === 0 ? firstRef : undefined}
                value={conditions[f.column] ?? ''}
                autoComplete="off"
                onChange={(v) => setConditions({ ...conditions, [f.column]: v })}
              />
            </FormField>
          )
        })}
        {error && (
          <p className="ms-error" role="alert">
            {error}
          </p>
        )}
        <div>
          <Button type="submit" variant="primary">
            {t('tables.picker.search')}
          </Button>
        </div>
      </form>
      <div aria-live="polite">
        {status === 'initial' && <p>{t('tables.picker.initial')}</p>}
        {status === 'searching' && <p role="status">{t('tables.picker.searching')}</p>}
        {status === 'forbidden' && <Alert variant="warning">{t('tables.picker.forbidden')}</Alert>}
        {status === 'failed' && searched && (
          <Alert
            variant="danger"
            action={{ label: t('tables.picker.retry'), onClick: () => void search(page, searched) }}
          >
            {t('tables.picker.failed')}
          </Alert>
        )}
        {status === 'done' && rows.length === 0 && <p>{t('tables.picker.none')}</p>}
      </div>
      {status === 'done' && rows.length > 0 && searched && (
        <>
          <div
            className="ms-scroll"
            role="region"
            tabIndex={0}
            aria-label={t('tables.picker.title', { name })}
          >
            <table className="ms-simple-table">
              <thead>
                <tr>
                  <th scope="col">{t('common.actions')}</th>
                  {listColumns.map((c) => (
                    <th key={c.column} scope="col">
                      {labelText(c.displayName, language, c.column)}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.map((row, i) => (
                  <tr key={i}>
                    <td>
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => onSelect(row.value, row.label)}
                      >
                        {t('tables.picker.select', { label: label(row) })}
                      </Button>
                    </td>
                    {row.cells.map((cell, j) => {
                      // 列の値は UI-408 の書式で
                      const text = formatRefLabel(cell, listColumns[j]?.valueType, ctx)
                      return <td key={j}>{text === null ? <NullValue /> : text}</td>
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p>
            {hasNext ? t('tables.picker.pageMore', { page }) : t('tables.picker.pageEnd', { page })}
          </p>
          <div className="ms-actions">
            <Button
              size="sm"
              variant="secondary"
              disabled={page <= 1}
              onClick={() => void search(page - 1, searched)}
            >
              {t('table.previousPage')}
            </Button>
            <Button
              size="sm"
              variant="secondary"
              disabled={!hasNext}
              onClick={() => void search(page + 1, searched)}
            >
              {t('table.nextPage')}
            </Button>
          </div>
        </>
      )}
      <div className="ms-actions">
        <Button variant="secondary" onClick={onClose}>
          {t('common.close')}
        </Button>
      </div>
    </Modal>
  )
}
