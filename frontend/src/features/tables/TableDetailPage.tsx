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

import { Button, useToast } from 'make-you-chic-ui'
import { useEffect, useRef, useState } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { tablesPath } from '../../app/shell/navigation'
import { DeleteDialog, type DeleteOutcome } from './DeleteDialog'
import { ErrorView, failureOf, type Failure } from './ErrorView'
import { rowLabel } from './format'
import { getRowToken, putRowToken } from './memory'
import { ValueText, ZoneNotice } from './parts'
import { call, labelText, type Definition, type DetailResult, type Key } from './tablesApi'
import {
  useDefinition,
  useForbiddenReload,
  useTableName,
  useTableRef,
  useZoneFor,
  type TableRef,
} from './useTablePage'

/** 業務データの詳細（UI-430〜UI-432）。主キーは画面のメモリの印から引く。 */
export function TableDetailPage() {
  const ref = useTableRef()
  const location = useLocation()
  const token = (location.state as { rowToken?: unknown } | null)?.rowToken
  const key = ref ? getRowToken(token, ref.schema, ref.table) : null
  const { state, reload } = useDefinition(ref, 'VIEW')
  if (ref && !key) return <Navigate to={tablesPath('', ref.schema, ref.table, ref.item)} replace />
  if (state.status === 'failed') return <ErrorView failure={state.failure} onRetry={reload} />
  if (state.status === 'loading' || !ref || !key) return <Loading />
  return <DetailView def={state.def} tableRef={ref} rowKey={key} reloadDef={reload} />
}

function Loading() {
  const { t } = useI18n()
  return (
    <section className="ms-page">
      <p role="status">{t('tables.loading')}</p>
    </section>
  )
}

function DetailView({
  def,
  tableRef,
  rowKey,
  reloadDef,
}: {
  def: Definition
  tableRef: TableRef
  rowKey: Key
  reloadDef: () => void
}) {
  const { t, language } = useI18n()
  const navigate = useNavigate()
  const toast = useToast()
  const tableName = useTableName(def)
  const { wait, zone } = useZoneFor(def.detailColumns.some((c) => c.valueType === 'DATETIME_TZ'))
  const [row, setRow] = useState<DetailResult | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)
  const [forbiddenKey, setForbiddenKey] = useState<string | undefined>()
  const [deleting, setDeleting] = useState(false)
  const [counter, setCounter] = useState(0)
  const [announce, setAnnounce] = useState('')
  const onForbidden = useForbiddenReload()
  const heading = useRef<HTMLHeadingElement>(null)
  const ctx = { t, zone }
  const listPath = tablesPath('', def.schema, def.table, tableRef.item)

  useEffect(() => {
    if (wait) return
    let alive = true
    void call<DetailResult>('POST', '/api/tables/rows/get', {
      schema: def.schema,
      table: def.table,
      definitionId: def.definitionId,
      key: rowKey,
    }).then((r) => {
      if (!alive) return
      if (r.ok) {
        setRow(r.data)
        setFailure(null)
        // 定義が変わっていたら読み直して伝える（UI-407）
        if (r.data.definitionChanged) {
          setAnnounce(t('tables.definitionChanged'))
          reloadDef()
        }
      } else {
        onForbidden(r.status)
        setFailure(failureOf(r))
      }
    })
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [wait, def, rowKey, counter])

  // 開いたら見出しへフォーカスを移す（読み直しでは動かさない）
  const opened = row !== null
  useEffect(() => {
    if (opened) heading.current?.focus()
  }, [opened])

  if (failure) {
    return (
      <ErrorView
        failure={failure}
        forbiddenKey={forbiddenKey}
        onRetry={() => setCounter((n) => n + 1)}
        onBackToList={() => navigate(listPath)}
      />
    )
  }
  if (wait || !row) return <Loading />
  const label = rowLabel(
    def.detailColumns.length > 0 ? def.detailColumns : def.listColumns,
    def.rowLabelColumns,
    { ...row.values, ...row.key },
    ctx,
  )

  const onOutcome = (outcome: DeleteOutcome) => {
    setDeleting(false)
    if (outcome === 'deleted') {
      toast.show({ message: t('tables.deleted'), variant: 'success' })
      navigate(listPath, { replace: true })
    } else if (outcome === 'forbidden') {
      setForbiddenKey('tables.error.forbiddenDelete')
      setFailure({ status: 403, code: 'ACCESS_DENIED', networkError: false })
    } else if (outcome === 'checkList') {
      navigate(listPath)
    } else {
      setAnnounce(t('tables.definitionChanged'))
      reloadDef()
    }
  }

  return (
    <section className="ms-page">
      <h1 ref={heading} tabIndex={-1}>
        {t('tables.detail.title', { table: tableName, label })}
      </h1>
      <div className="ms-visually-hidden" aria-live="polite">
        {announce}
      </div>
      {def.detailColumns.some((c) => c.valueType === 'DATETIME_TZ') && <ZoneNotice />}
      <dl className="ms-detail">
        {def.detailColumns.map((c) => (
          <div key={c.column} className="ms-detail-row">
            <dt>{labelText(c.displayName, language, c.column)}</dt>
            <dd>
              <ValueText
                column={c}
                value={c.masked ? null : (row.values[c.column] ?? row.key?.[c.column] ?? null)}
                ctx={ctx}
              />
              {row.truncatedColumns.includes(c.column) && (
                <span className="ms-help"> {t('tables.detail.truncated')}</span>
              )}
            </dd>
          </div>
        ))}
      </dl>
      <div className="ms-actions">
        <Button variant="secondary" onClick={() => navigate(listPath)}>
          {t('tables.backToList')}
        </Button>
        {def.operations.includes('UPDATE') && (
          <Button
            variant="primary"
            onClick={() =>
              navigate(tablesPath('edit', def.schema, def.table, tableRef.item), {
                state: { rowToken: putRowToken(def.schema, def.table, rowKey) },
              })
            }
          >
            {t('tables.action.edit')}
          </Button>
        )}
        {def.operations.includes('DELETE') && (
          <Button variant="danger" onClick={() => setDeleting(true)}>
            {t('tables.action.delete')}
          </Button>
        )}
      </div>
      {deleting && (
        <DeleteDialog
          open
          def={def}
          tableName={tableName}
          label={label}
          rowKey={rowKey}
          onClose={() => setDeleting(false)}
          onOutcome={onOutcome}
        />
      )}
    </section>
  )
}
