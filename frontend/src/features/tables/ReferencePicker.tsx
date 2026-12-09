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
import { readable } from './search'
import { call, labelText, type Definition, type PickerField } from './tablesApi'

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
  onSelect: (value: string, label: string | null) => void
  onClose: () => void
}

/** 参照ピッカー（UI-445）。 */
export function ReferencePicker({
  def,
  column,
  name,
  searchFields,
  listColumns,
  onSelect,
  onClose,
}: Props) {
  const { t, language } = useI18n()
  const [conditions, setConditions] = useState<Record<string, string>>({})
  const [error, setError] = useState<string | null>(null)
  const [status, setStatus] = useState<'initial' | 'searching' | 'done' | 'failed' | 'forbidden'>(
    'initial',
  )
  const [rows, setRows] = useState<PickerRow[]>([])
  const [page, setPage] = useState(1)
  const [hasNext, setHasNext] = useState(false)
  const firstRef = useRef<HTMLInputElement>(null)
  const firstSelectRef = useRef<HTMLSelectElement>(null)

  const search = async (target: number) => {
    const entries = searchFields.map((f) => ({
      column: f.column,
      value: conditions[f.column] ?? '',
    }))
    if (entries.every((e) => e.value === '')) {
      setError(t('tables.picker.emptyCondition'))
      return
    }
    for (const f of searchFields) {
      const v = conditions[f.column] ?? ''
      if (v === '') continue
      if ([...v].length > 1000) {
        setError(t('tables.picker.tooLong'))
        return
      }
      if (f.operator === 'EQUALS' && !readable(f.valueType, v)) {
        setError(t('tables.picker.invalid'))
        return
      }
    }
    setError(null)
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
    void search(1)
  }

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
          const label =
            f.operator === 'CONTAINS'
              ? t('tables.picker.contains', { name: fieldName })
              : t('tables.picker.equals', { name: fieldName })
          if (f.valueType === 'BOOLEAN') {
            return (
              <FormField key={f.column} label={label}>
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
          return (
            <FormField key={f.column} label={label}>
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
        {status === 'failed' && (
          <Alert
            variant="danger"
            action={{ label: t('tables.picker.retry'), onClick: () => void search(page) }}
          >
            {t('tables.picker.failed')}
          </Alert>
        )}
        {status === 'done' && rows.length === 0 && <p>{t('tables.picker.none')}</p>}
      </div>
      {status === 'done' && rows.length > 0 && (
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
                        {t('tables.picker.select', { label: row.label ?? row.value })}
                      </Button>
                    </td>
                    {row.cells.map((cell, j) => (
                      <td key={j}>{cell === null ? <NullValue /> : cell}</td>
                    ))}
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
              onClick={() => void search(page - 1)}
            >
              {t('table.previousPage')}
            </Button>
            <Button
              size="sm"
              variant="secondary"
              disabled={!hasNext}
              onClick={() => void search(page + 1)}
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
