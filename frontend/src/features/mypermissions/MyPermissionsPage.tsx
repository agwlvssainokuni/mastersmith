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

import { Alert, Button } from 'make-you-chic-ui'
import { useEffect, useRef, useState } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { useAppState } from '../../app/session/AppStateContext'
import { api } from '../../shared/api/apiClient'
import { TargetTree, type TreeItem } from '../../shared/ui/TargetTree'

interface PermNode {
  schemaName: string
  tableName: string | null
  columnName: string | null
  displayName: string
  effective: { main: string; create: boolean | null; delete: boolean | null }
  inMenu: boolean
  hasChildren: boolean
}

interface PermNodes {
  workRole: { roleId: number; name: string } | null
  items: PermNode[]
}

type Load<T> = { status: 'loading' } | { status: 'failed' } | { status: 'ready'; data: T }

const query = (params: Record<string, string>) => new URLSearchParams(params).toString()

/** 木のテーブルの段（テーブルの節は開閉のボタンを出さない。UI-232）。 */
function treeChildren(
  schema: string,
  list: PermNode[] | null | 'failed' | undefined,
): TreeItem['children'] {
  if (list === undefined || list === null || list === 'failed') return list
  return list.map((tb) => ({
    id: `${schema}\u0000${tb.tableName}`,
    label: tb.displayName,
    expandable: false,
  }))
}

/** 自分の権限（UI-230〜UI-234）。 */
export function MyPermissionsPage() {
  const { t, language } = useI18n()
  const { workRoleEpoch } = useAppState()
  const [schemas, setSchemas] = useState<Load<PermNodes>>({ status: 'loading' })
  const [tables, setTables] = useState<Record<string, PermNode[] | null | 'failed'>>({})
  const [expanded, setExpanded] = useState<Set<string>>(new Set())
  const [selected, setSelected] = useState<{ schema: string; table: string | null } | null>(null)
  const [columns, setColumns] = useState<Load<PermNodes> | null>(null)
  const [attempt, setAttempt] = useState(0)
  const heading = useRef<HTMLHeadingElement>(null)
  // 読み直し（作業ロール・言語の切り替え）の世代。古い世代の応答は捨てる
  const generation = useRef(0)
  // スキーマごと・カラムの最後に出した要求の番号。後に出した要求の応答だけを使う
  const tableSeq = useRef<Record<string, number>>({})
  const columnSeq = useRef(0)

  useEffect(() => {
    let alive = true
    generation.current += 1
    tableSeq.current = {}
    columnSeq.current += 1
    setSchemas({ status: 'loading' })
    setTables({})
    setExpanded(new Set())
    setSelected(null)
    setColumns(null)
    void api<PermNodes>('GET', '/api/me/permissions/schemas').then((r) => {
      if (alive) setSchemas(r.ok ? { status: 'ready', data: r.data } : { status: 'failed' })
    })
    return () => {
      alive = false
    }
  }, [workRoleEpoch, language, attempt])

  const loadTables = (schema: string) => {
    const gen = generation.current
    const id = (tableSeq.current[schema] ?? 0) + 1
    tableSeq.current[schema] = id
    setTables((prev) => ({ ...prev, [schema]: null }))
    void api<PermNodes>('GET', `/api/me/permissions/tables?${query({ schema })}`).then((r) => {
      if (gen !== generation.current || tableSeq.current[schema] !== id) return
      setTables((prev) => ({ ...prev, [schema]: r.ok ? r.data.items : 'failed' }))
    })
  }

  const toggle = (schema: string) => {
    const next = new Set(expanded)
    if (next.has(schema)) {
      next.delete(schema)
    } else {
      next.add(schema)
      // まだ読んでいないか、前に読めなかったときは読む
      if (tables[schema] === undefined || tables[schema] === 'failed') loadTables(schema)
    }
    setExpanded(next)
  }

  const select = (id: string) => {
    const [schema, table] = id.split('\u0000')
    setSelected({ schema, table: table ?? null })
    const seq = ++columnSeq.current
    if (table !== undefined) {
      setColumns({ status: 'loading' })
      void api<PermNodes>('GET', `/api/me/permissions/columns?${query({ schema, table })}`).then(
        (r) => {
          if (seq !== columnSeq.current) return
          setColumns(r.ok ? { status: 'ready', data: r.data } : { status: 'failed' })
        },
      )
    } else {
      setColumns(null)
    }
    if (window.matchMedia?.('(max-width: 767.98px)').matches)
      window.setTimeout(() => heading.current?.focus(), 0)
  }

  const mainText = (main: string) => t(`mypermissions.main.${main}`)
  const yesNo = (v: boolean | null) =>
    v === null ? '' : v ? t('mypermissions.yes') : t('mypermissions.no')

  if (schemas.status === 'loading') {
    return (
      <section className="ms-page">
        <h1>{t('mypermissions.heading')}</h1>
        <p role="status">{t('mypermissions.loading')}</p>
      </section>
    )
  }
  if (schemas.status === 'failed') {
    return (
      <section className="ms-page">
        <h1>{t('mypermissions.heading')}</h1>
        <div role="alert">
          <Alert
            variant="danger"
            action={{ label: t('mypermissions.retry'), onClick: () => setAttempt((n) => n + 1) }}
          >
            {t('mypermissions.failed')}
          </Alert>
        </div>
      </section>
    )
  }
  const data = schemas.data
  const items: TreeItem[] = data.items.map((s) => ({
    id: s.schemaName,
    label: s.displayName,
    expandable: true,
    expanded: expanded.has(s.schemaName),
    children: treeChildren(s.schemaName, tables[s.schemaName]),
  }))
  const selectedNode = selected
    ? selected.table === null
      ? data.items.find((s) => s.schemaName === selected.schema)
      : (() => {
          const list = tables[selected.schema]
          return Array.isArray(list)
            ? list.find((tb) => tb.tableName === selected.table)
            : undefined
        })()
    : undefined
  return (
    <section className="ms-page">
      <h1>{t('mypermissions.heading')}</h1>
      <p>{t('mypermissions.workRole', { name: data.workRole?.name ?? t('workRole.noneName') })}</p>
      {!data.workRole && <Alert variant="info">{t('mypermissions.noWorkRole')}</Alert>}
      {data.items.length === 0 ? (
        <p>{t('mypermissions.empty')}</p>
      ) : (
        <div className="ms-split">
          <TargetTree
            label={t('mypermissions.tree')}
            items={items}
            selectedId={
              selected
                ? selected.table === null
                  ? selected.schema
                  : `${selected.schema}\u0000${selected.table}`
                : null
            }
            onSelect={select}
            onToggle={toggle}
            loadingText={t('mypermissions.loading')}
            failedText={t('mypermissions.failed')}
            retryText={t('mypermissions.retry')}
            onRetry={loadTables}
          />
          <div className="ms-split-main">
            <h2 ref={heading} tabIndex={-1}>
              {t('mypermissions.selected')}
            </h2>
            {!selectedNode ? (
              <p>{t('mypermissions.choose')}</p>
            ) : (
              <div
                className="ms-scroll"
                role="region"
                tabIndex={0}
                aria-label={t('mypermissions.selected')}
              >
                <table className="ms-simple-table">
                  <thead>
                    <tr>
                      <th scope="col">{t('mypermissions.col.target')}</th>
                      <th scope="col">{t('mypermissions.col.main')}</th>
                      <th scope="col">{t('mypermissions.col.create')}</th>
                      <th scope="col">{t('mypermissions.col.delete')}</th>
                      <th scope="col">{t('mypermissions.col.menu')}</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr>
                      <td>{selectedNode.displayName}</td>
                      <td>{mainText(selectedNode.effective.main)}</td>
                      <td>{yesNo(selectedNode.effective.create)}</td>
                      <td>{yesNo(selectedNode.effective.delete)}</td>
                      <td>
                        {selected?.table
                          ? selectedNode.inMenu
                            ? t('mypermissions.menuShown')
                            : t('mypermissions.menuHidden')
                          : ''}
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            )}
            {selected?.table && columns && (
              <>
                <h3>{t('mypermissions.columns')}</h3>
                {columns.status === 'loading' && <p role="status">{t('mypermissions.loading')}</p>}
                {columns.status === 'failed' && (
                  <div role="alert">
                    <Alert variant="danger">
                      {t('mypermissions.failed')}{' '}
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => select(`${selected.schema}\u0000${selected.table}`)}
                      >
                        {t('mypermissions.retry')}
                      </Button>
                    </Alert>
                  </div>
                )}
                {columns.status === 'ready' &&
                  (columns.data.items.length === 0 ? (
                    <p>{t('mypermissions.noColumns')}</p>
                  ) : (
                    <div
                      className="ms-scroll"
                      role="region"
                      tabIndex={0}
                      aria-label={t('mypermissions.columns')}
                    >
                      <table className="ms-simple-table">
                        <thead>
                          <tr>
                            <th scope="col">{t('mypermissions.col.column')}</th>
                            <th scope="col">{t('mypermissions.col.main')}</th>
                          </tr>
                        </thead>
                        <tbody>
                          {columns.data.items.map((c) => (
                            <tr key={c.columnName}>
                              <td>{c.displayName}</td>
                              <td>{mainText(c.effective.main)}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  ))}
              </>
            )}
          </div>
        </div>
      )}
    </section>
  )
}
