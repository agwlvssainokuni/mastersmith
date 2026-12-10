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

import { Alert, Button, Select, Tabs } from 'make-you-chic-ui'
import { useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { useUnsavedGuard } from '../../app/unsaved/UnsavedGuard'
import { ConfirmDialog, NoticeBar, useSlow, type Notice } from '../../shared/admin/adminParts'
import { api, shellHandles } from '../../shared/api/apiClient'
import { AppLink } from '../../shared/ui/AppLink'
import { TargetTree, type TreeItem } from '../../shared/ui/TargetTree'
import { CandidateDialog, failureText } from './entityParts'
import { positiveId } from './GroupPages'

interface PermNode {
  schemaName: string
  tableName: string | null
  columnName: string | null
  displayName: string
  explicit: { main: string | null; create: boolean | null; delete: boolean | null }
  effective: { main: string; create: boolean; delete: boolean }
  inheritedFrom: string
  inMenu: boolean
  inCurrentDsl: boolean
  hasChildren: boolean
}

type Explicit = PermNode['explicit']

const keyOf = (n: { schemaName: string; tableName: string | null; columnName: string | null }) =>
  JSON.stringify([n.schemaName, n.tableName ?? '', n.columnName ?? ''])

/** ロールの詳細（UI-651）。タブは道で決める。 */
export function RoleDetailPage({ params }: { params: Record<string, string | undefined> }) {
  const { t } = useI18n()
  const location = useLocation()
  const navigate = useNavigate()
  const id = positiveId(params.roleId)
  const [role, setRole] = useState<
    | { status: 'loading' }
    | { status: 'notFound' }
    | { status: 'failed' }
    | { status: 'ready'; name: string }
  >({ status: 'loading' })
  const assignments = /\/assignments\/?$/i.test(location.pathname)

  useEffect(() => {
    if (id === null) return
    void api<{ name: string }>('GET', `/api/admin/roles/${id}`).then((r) => {
      if (r.ok) setRole({ status: 'ready', name: r.data.name })
      else if (r.status === 404) setRole({ status: 'notFound' })
      else if (!shellHandles(r.status, r.problem.code)) setRole({ status: 'failed' })
    })
  }, [id])

  if (id === null || role.status === 'notFound') {
    return (
      <section className="ms-page">
        <h1>{t('roleadmin.roleNotFound')}</h1>
        <p>
          <AppLink href="/admin/roles">{t('roleadmin.toList')}</AppLink>
        </p>
      </section>
    )
  }
  if (role.status === 'loading')
    return (
      <section className="ms-page">
        <p role="status">{t('roleadmin.loading')}</p>
      </section>
    )
  if (role.status === 'failed') {
    return (
      <section className="ms-page">
        <div role="alert">
          <Alert variant="danger">{t('entity.loadFailed')}</Alert>
        </div>
      </section>
    )
  }
  const base = `/admin/roles/${encodeURIComponent(id)}`
  return (
    <section className="ms-page">
      <p>
        <AppLink href="/admin/roles">{t('roleadmin.back')}</AppLink>
      </p>
      <h1>{t('roleadmin.detailTitle', { name: role.name })}</h1>
      <Tabs
        aria-label={t('roleadmin.tabs')}
        activeIndex={assignments ? 1 : 0}
        onChange={(i) => navigate(i === 0 ? base : `${base}/assignments`)}
        items={[
          {
            label: t('roleadmin.tab.permissions'),
            content: assignments ? null : <PermissionsTab roleId={id} />,
          },
          {
            label: t('roleadmin.tab.assignments'),
            content: assignments ? <AssignmentsTab roleId={id} roleName={role.name} /> : null,
          },
        ]}
      />
    </section>
  )
}

function PermissionsTab({ roleId }: { roleId: number }) {
  const { t } = useI18n()
  const guard = useUnsavedGuard()
  const [schemas, setSchemas] = useState<
    | { status: 'loading' }
    | { status: 'failed' }
    | { status: 'dslNotApplied' }
    | { status: 'ready'; items: PermNode[] }
  >({ status: 'loading' })
  const [tables, setTables] = useState<Record<string, PermNode[] | null | 'failed'>>({})
  const [expanded, setExpanded] = useState<Set<string>>(new Set())
  const [selected, setSelected] = useState<{ schema: string; table: string | null } | null>(null)
  const [columns, setColumns] = useState<PermNode[] | null | 'failed'>(null)
  const [drafts, setDrafts] = useState<Record<string, { node: PermNode; value: Explicit }>>({})
  const [notice, setNotice] = useState<Notice>(null)
  const [busy, setBusy] = useState(false)
  const [counter, setCounter] = useState(0)
  const slow = useSlow(busy)
  const saveRef = useRef<HTMLButtonElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const base = `/api/admin/roles/${roleId}/permissions`

  // 最後に出した要求の番号（スキーマの段・スキーマごとのテーブルの段・カラム）。後に出した要求の応答だけを使う
  const schemaSeq = useRef(0)
  const tableSeq = useRef<Record<string, number>>({})
  const columnSeq = useRef(0)

  /** スキーマの段を読む。読めたら項目を、読めなければ null を返す。 */
  const loadSchemas = async (): Promise<PermNode[] | null> => {
    const seq = ++schemaSeq.current
    const r = await api<{ items: PermNode[] }>('GET', `${base}/schemas`)
    if (seq !== schemaSeq.current) return null
    if (r.ok) {
      setSchemas({ status: 'ready', items: r.data.items })
      return r.data.items
    }
    if (r.problem.code === 'DSL_NOT_APPLIED') setSchemas({ status: 'dslNotApplied' })
    else if (!shellHandles(r.status, r.problem.code)) setSchemas({ status: 'failed' })
    return null
  }

  useEffect(() => {
    void loadSchemas().then((items) => {
      if (items && items.length === 1 && selected === null) {
        const only = items[0].schemaName
        setSelected({ schema: only, table: null })
        openSchema(only, true)
      }
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [roleId, counter])

  const count = Object.keys(drafts).length
  useEffect(() => {
    guard.setDirty(count > 0, {
      title: t('roleadmin.unsavedTitle'),
      message: t('roleadmin.unsavedBody'),
      leave: t('common.leave'),
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [count])
  // 画面を離れるときだけ未保存の印を消す（guard は dirty が変わるたびに作り直されるため、依存に入れない）
  const guardRef = useRef(guard)
  useEffect(() => {
    guardRef.current = guard
  })
  useEffect(() => () => guardRef.current.setDirty(false), [])

  /** テーブルの段を読む。読めたら項目を、読めなければ null を返す。 */
  const loadTables = async (schema: string): Promise<PermNode[] | null> => {
    const seq = (tableSeq.current[schema] ?? 0) + 1
    tableSeq.current[schema] = seq
    setTables((prev) => ({ ...prev, [schema]: null }))
    const r = await api<{ items: PermNode[] }>(
      'GET',
      `${base}/tables?${new URLSearchParams({ schema })}`,
    )
    if (tableSeq.current[schema] !== seq) return null
    setTables((prev) => ({ ...prev, [schema]: r.ok ? r.data.items : 'failed' }))
    return r.ok ? r.data.items : null
  }

  function openSchema(schema: string, force = false) {
    setExpanded((prev) => {
      const next = new Set(prev)
      if (next.has(schema) && !force) next.delete(schema)
      else next.add(schema)
      return next
    })
    // まだ読んでいないか、前に読めなかったときは開くときに読む
    const opening = force || !expanded.has(schema)
    if (force || (opening && (tables[schema] === undefined || tables[schema] === 'failed')))
      void loadTables(schema)
  }

  /** カラムを読む。読めたら項目を、読めなければ null を返す。 */
  const loadColumns = async (schema: string, table: string): Promise<PermNode[] | null> => {
    const seq = ++columnSeq.current
    setColumns(null)
    const r = await api<{ items: PermNode[] }>(
      'GET',
      `${base}/columns?${new URLSearchParams({ schema, table })}`,
    )
    if (seq !== columnSeq.current) return null
    setColumns(r.ok ? r.data.items : 'failed')
    return r.ok ? r.data.items : null
  }

  const select = async (treeId: string) => {
    if (!(await guard.confirmLeave())) return
    if (count > 0) setDrafts({})
    const [schema, table] = treeId.split('\u0000')
    setSelected({ schema, table: table ?? null })
    if (table !== undefined) void loadColumns(schema, table)
    else {
      columnSeq.current += 1
      setColumns(null)
    }
    if (window.matchMedia?.('(max-width: 767.98px)').matches)
      window.setTimeout(() => heading.current?.focus(), 0)
  }

  if (schemas.status === 'loading') return <p role="status">{t('roleadmin.loading')}</p>
  if (schemas.status === 'dslNotApplied') {
    return (
      <p>
        {t('roleadmin.dslNotApplied')} <AppLink href="/admin/dsl">{t('roleadmin.toDsl')}</AppLink>
      </p>
    )
  }
  if (schemas.status === 'failed') {
    return (
      <div role="alert">
        <Alert
          variant="danger"
          action={{ label: t('entity.retry'), onClick: () => setCounter((n) => n + 1) }}
        >
          {t('entity.loadFailed')}
        </Alert>
      </div>
    )
  }

  const items: TreeItem[] = schemas.items.map((s) => {
    const children = tables[s.schemaName]
    return {
      id: s.schemaName,
      label: s.displayName,
      expandable: true,
      expanded: expanded.has(s.schemaName),
      suffix: !s.inCurrentDsl ? (
        <span className="ms-help"> {t('roleadmin.stale')}</span>
      ) : undefined,
      children:
        children === undefined || children === null || children === 'failed'
          ? children
          : children.map((tb) => ({
              id: `${s.schemaName}\u0000${tb.tableName}`,
              label: tb.displayName,
              expandable: false,
              suffix: !tb.inCurrentDsl ? (
                <span className="ms-help"> {t('roleadmin.stale')}</span>
              ) : undefined,
            })),
    }
  })
  const schemaNode = selected
    ? schemas.items.find((s) => s.schemaName === selected.schema)
    : undefined
  const tableList = selected ? tables[selected.schema] : undefined
  const tableNode =
    selected?.table && Array.isArray(tableList)
      ? tableList.find((x) => x.tableName === selected.table)
      : undefined
  const node = selected?.table ? tableNode : schemaNode

  const setDraft = (n: PermNode, patch: Partial<Explicit>) => {
    setDrafts((prev) => {
      const k = keyOf(n)
      const current = prev[k]?.value ?? n.explicit
      const value = { ...current, ...patch }
      const next = { ...prev }
      if (
        value.main === n.explicit.main &&
        value.create === n.explicit.create &&
        value.delete === n.explicit.delete
      )
        delete next[k]
      else next[k] = { node: n, value }
      return next
    })
  }

  const save = async () => {
    if (busy || count === 0 || !selected) return
    const inScope = Object.values(drafts).filter(
      (d) =>
        d.node.schemaName === selected.schema &&
        (selected.table === null ? d.node.tableName === null : d.node.tableName === selected.table),
    )
    setBusy(true)
    const scope: Record<string, string> = { schemaName: selected.schema }
    if (selected.table) scope.tableName = selected.table
    const r = await api('PUT', base, {
      scope,
      entries: inScope.map((d) => ({
        schemaName: d.node.schemaName,
        ...(d.node.tableName ? { tableName: d.node.tableName } : {}),
        ...(d.node.columnName ? { columnName: d.node.columnName } : {}),
        main: d.value.main,
        ...(d.node.columnName ? {} : { create: d.value.create, delete: d.value.delete }),
      })),
    })
    setBusy(false)
    /** 開いている節を読み直す。読み直した対象（どれかが読めなければ null）を返す。 */
    const reloadNode = async (): Promise<PermNode[] | null> => {
      const lists = await Promise.all([
        loadSchemas(),
        ...(selected.table
          ? [loadTables(selected.schema), loadColumns(selected.schema, selected.table)]
          : []),
      ])
      return lists.some((l) => l === null) ? null : lists.flatMap((l) => l ?? [])
    }
    if (r.ok) {
      setDrafts({})
      setNotice({ variant: 'success', text: t('roleadmin.saved') })
      void reloadNode()
    } else {
      const code = r.problem.code
      if (code === 'ROLE_NO_CHANGE') {
        setDrafts({})
        setNotice({ variant: 'info', text: t('roleadmin.noChange') })
        void reloadNode()
      } else if (code === 'PERMISSION_TARGET_NOT_IN_DSL') {
        setNotice({ variant: 'warning', text: t('roleadmin.notInDsl') })
        // 読み直して、今の DSL に残る対象の写しだけを残す（読み直せなければ写しはそのまま）
        void reloadNode().then((fresh) => {
          if (!fresh) return
          const alive = new Set(fresh.filter((n) => n.inCurrentDsl).map(keyOf))
          setDrafts((prev) =>
            Object.fromEntries(Object.entries(prev).filter(([k]) => alive.has(k))),
          )
        })
      } else if (code === 'DSL_NOT_APPLIED') {
        setSchemas({ status: 'dslNotApplied' })
      } else if (code === 'ROLE_NOT_FOUND') {
        setNotice({ variant: 'danger', text: t('roleadmin.roleNotFound') })
      } else if (code === 'ROLE_BUSY') {
        setNotice({ variant: 'warning', text: t('entity.error.busy') })
      } else if (!shellHandles(r.status, r.problem.code)) {
        setNotice({ variant: 'danger', text: t('entity.error.other') })
      }
    }
    saveRef.current?.focus()
  }

  const clear = async (n: PermNode) => {
    const r = await api('POST', `${base}/clear`, {
      targets: [
        {
          schemaName: n.schemaName,
          ...(n.tableName ? { tableName: n.tableName } : {}),
          ...(n.columnName ? { columnName: n.columnName } : {}),
        },
      ],
    })
    if (r.ok) setNotice({ variant: 'success', text: t('roleadmin.cleared') })
    else if (r.problem.code === 'ROLE_NO_CHANGE')
      setNotice({ variant: 'info', text: t('roleadmin.nothingToClear') })
    else if (!shellHandles(r.status, r.problem.code))
      setNotice({ variant: 'danger', text: t('entity.error.other') })
    setCounter((x) => x + 1)
    if (selected?.table) void loadColumns(selected.schema, selected.table)
  }

  const inheritName = (n: PermNode) => {
    if (n.inheritedFrom === 'SCHEMA') return schemaNode?.displayName || n.schemaName
    if (n.inheritedFrom === 'TABLE') return tableNode?.displayName || n.tableName || ''
    return ''
  }
  const effectiveText = (n: PermNode) =>
    t(`roleadmin.eff.${n.inheritedFrom}`, { main: n.effective.main, name: inheritName(n) })
  const auxText = (value: boolean, explicit: boolean | null) =>
    (value ? t('roleadmin.allow') : t('roleadmin.deny')) +
    (explicit !== null ? t('roleadmin.explicit') : '')

  const mainOptions = [
    { value: '', label: t('roleadmin.unset') },
    ...['NONE', 'READ', 'FULL'].map((v) => ({ value: v, label: v })),
  ]
  const auxOptions = [
    { value: '', label: t('roleadmin.unset') },
    { value: 'true', label: t('roleadmin.allow') },
    { value: 'false', label: t('roleadmin.deny') },
  ]
  const row = (n: PermNode, column: boolean) => {
    const draft = drafts[keyOf(n)]
    const value = draft?.value ?? n.explicit
    if (!n.inCurrentDsl) {
      return (
        <tr key={keyOf(n)}>
          <td>
            {n.displayName} <span className="ms-help">{t('roleadmin.stale')}</span>
          </td>
          <td colSpan={column ? 2 : 4}>
            {t('roleadmin.staleBody')}{' '}
            <Button size="sm" variant="secondary" onClick={() => void clear(n)}>
              {t('roleadmin.clear')}
            </Button>
          </td>
        </tr>
      )
    }
    return (
      <tr key={keyOf(n)}>
        <td>
          {n.displayName}
          {draft && <span className="ms-help">{t('roleadmin.unsaved')}</span>}
        </td>
        <td>
          <Select
            aria-label={t('roleadmin.mainFor', { name: n.displayName })}
            options={mainOptions}
            value={value.main ?? ''}
            onChange={(v) => setDraft(n, { main: v === '' ? null : v })}
          />
        </td>
        {!column && (
          <>
            <td>
              <Select
                aria-label={t('roleadmin.createFor', { name: n.displayName })}
                options={auxOptions}
                value={value.create === null ? '' : String(value.create)}
                onChange={(v) => setDraft(n, { create: v === '' ? null : v === 'true' })}
              />
            </td>
            <td>
              <Select
                aria-label={t('roleadmin.deleteFor', { name: n.displayName })}
                options={auxOptions}
                value={value.delete === null ? '' : String(value.delete)}
                onChange={(v) => setDraft(n, { delete: v === '' ? null : v === 'true' })}
              />
            </td>
          </>
        )}
        <td>
          {effectiveText(n)}
          {!column && (
            <>
              {' '}
              / CREATE {auxText(n.effective.create, n.explicit.create)} / DELETE{' '}
              {auxText(n.effective.delete, n.explicit.delete)}
            </>
          )}
        </td>
      </tr>
    )
  }

  return (
    <div className="ms-page">
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      {schemas.items.length === 0 ? (
        <p>{t('roleadmin.empty2')}</p>
      ) : (
        <div className="ms-split">
          <TargetTree
            label={t('roleadmin.tree')}
            items={items}
            selectedId={
              selected
                ? selected.table
                  ? `${selected.schema}\u0000${selected.table}`
                  : selected.schema
                : null
            }
            onSelect={(x) => void select(x)}
            onToggle={(s) => openSchema(s)}
            loadingText={t('roleadmin.loading')}
            emptyText={t('roleadmin.treeEmpty')}
            failedText={t('entity.loadFailed')}
            retryText={t('entity.retry')}
            onRetry={(s) => void loadTables(s)}
          />
          <div className="ms-split-main">
            {!node ? (
              <p>{t('roleadmin.choose')}</p>
            ) : (
              <>
                <h2 ref={heading} tabIndex={-1}>
                  {selected?.table
                    ? t('roleadmin.tableSettings', { name: node.displayName })
                    : t('roleadmin.schemaSettings', { name: node.displayName })}
                </h2>
                {count > 0 && (
                  <p>
                    {t('roleadmin.pending', { n: count })}{' '}
                    <Button size="sm" variant="secondary" onClick={() => setDrafts({})}>
                      {t('roleadmin.discard')}
                    </Button>
                  </p>
                )}
                <div className="ms-scroll" role="region" tabIndex={0} aria-label={node.displayName}>
                  <table className="ms-simple-table">
                    <thead>
                      <tr>
                        {['target', 'main', 'create', 'delete', 'effective'].map((c) => (
                          <th key={c} scope="col">
                            {t(`roleadmin.col.${c}`)}
                          </th>
                        ))}
                      </tr>
                    </thead>
                    <tbody>{row(node, false)}</tbody>
                  </table>
                </div>
                {selected?.table && (
                  <p>{node.inMenu ? t('roleadmin.menuShown') : t('roleadmin.menuHidden')}</p>
                )}
                {selected?.table && (
                  <>
                    <h3>{t('roleadmin.columns')}</h3>
                    {columns === null && <p role="status">{t('roleadmin.columnsLoading')}</p>}
                    {columns === 'failed' && <p>{t('roleadmin.columnsFailed')}</p>}
                    {Array.isArray(columns) &&
                      (columns.length === 0 ? (
                        <p>{t('roleadmin.noColumns')}</p>
                      ) : (
                        <div
                          className="ms-scroll"
                          role="region"
                          tabIndex={0}
                          aria-label={t('roleadmin.columns')}
                        >
                          <table className="ms-simple-table">
                            <thead>
                              <tr>
                                {['target', 'main', 'effective'].map((c) => (
                                  <th key={c} scope="col">
                                    {t(`roleadmin.col.${c}`)}
                                  </th>
                                ))}
                              </tr>
                            </thead>
                            <tbody>{columns.map((c) => row(c, true))}</tbody>
                          </table>
                        </div>
                      ))}
                  </>
                )}
                <div className="ms-actions">
                  <Button
                    ref={saveRef}
                    variant="primary"
                    loading={busy}
                    aria-disabled={busy || count === 0}
                    aria-describedby={count === 0 ? 'ms-no-changes' : undefined}
                    onClick={() => void save()}
                  >
                    {t('roleadmin.save')}
                  </Button>
                  {count === 0 && (
                    <span id="ms-no-changes" className="ms-help">
                      {t('roleadmin.noChanges')}
                    </span>
                  )}
                </div>
                {slow && (
                  <p role="status" className="ms-help">
                    {t('admin.slow')}
                  </p>
                )}
              </>
            )}
          </div>
        </div>
      )}
    </div>
  )
}

interface Assignments {
  users: {
    userId: number
    displayName: string
    email: string
    suspended: boolean
    sources: { type: string; groupId: number | null; name: string | null }[]
  }[]
  groups: { groupId: number; name: string }[]
}

function AssignmentsTab({ roleId, roleName }: { roleId: number; roleName: string }) {
  const { t } = useI18n()
  const [data, setData] = useState<Assignments | null | 'failed'>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [counter, setCounter] = useState(0)
  const [adding, setAdding] = useState<'users' | 'groups' | null>(null)
  const [confirm, setConfirm] = useState<{
    user: Assignments['users'][number]
    text: string
  } | null>(null)
  const [busy, setBusy] = useState(false)
  // 確かめなしで外している最中（UI-048。確かめの中の待ちは ConfirmDialog が出す）
  const slow = useSlow(busy && confirm === null)
  const base = `/api/admin/roles/${roleId}/assignments`
  const reload = () => setCounter((n) => n + 1)

  useEffect(() => {
    void api<Assignments>('GET', base).then((r) => {
      if (r.ok) setData(r.data)
      else if (!shellHandles(r.status, r.problem.code)) setData('failed')
    })
  }, [base, counter])

  const sourceText = (s: { type: string; name: string | null }) =>
    s.type === 'DIRECT'
      ? t('useradmin.roles.direct')
      : t('useradmin.roles.group', { name: s.name ?? '' })

  const doRemoveUser = async (u: Assignments['users'][number]) => {
    if (busy) return
    setBusy(true)
    const r = await api('DELETE', `${base}/users/${encodeURIComponent(u.userId)}`)
    setBusy(false)
    setConfirm(null)
    if (r.ok)
      setNotice({
        variant: 'success',
        text: t('roleadmin.unassignedUser', { name: u.displayName, role: roleName }),
      })
    else if (r.problem.code === 'ROLE_NO_CHANGE')
      setNotice({ variant: 'info', text: t('roleadmin.alreadyUnassigned') })
    else if (!shellHandles(r.status, r.problem.code))
      setNotice({ variant: 'danger', text: failureText(t, r) })
    window.setTimeout(reload, 0)
  }

  const removeUser = async (u: Assignments['users'][number]) => {
    if (busy) return
    const r = await api<{ roleId: number; name: string; sources: { type: string }[] }[]>(
      'GET',
      `/api/admin/users/${encodeURIComponent(u.userId)}/roles`,
    )
    if (r.ok) {
      const mine = r.data.find((x) => x.roleId === roleId)
      const onlyDirect = mine ? mine.sources.every((s) => s.type === 'DIRECT') : true
      if (!onlyDirect) {
        void doRemoveUser(u)
        return
      }
      const others = r.data.filter((x) => x.roleId !== roleId).sort((a, b) => a.roleId - b.roleId)
      setConfirm({
        user: u,
        text:
          others.length > 0
            ? t('roleadmin.unassignNext', { name: u.displayName, role: others[0].name })
            : t('roleadmin.unassignNone', { name: u.displayName }),
      })
    } else {
      setConfirm({ user: u, text: t('roleadmin.unassignUnknown', { name: u.displayName }) })
    }
  }

  const removeGroup = async (g: Assignments['groups'][number]) => {
    if (busy) return
    setBusy(true)
    const r = await api('DELETE', `${base}/groups/${encodeURIComponent(g.groupId)}`)
    setBusy(false)
    if (r.ok)
      setNotice({
        variant: 'success',
        text: t('roleadmin.unassignedGroup', { name: g.name, role: roleName }),
      })
    else if (r.problem.code === 'ROLE_NO_CHANGE')
      setNotice({ variant: 'info', text: t('roleadmin.alreadyUnassigned') })
    else if (!shellHandles(r.status, r.problem.code))
      setNotice({ variant: 'danger', text: failureText(t, r) })
    reload()
  }

  if (data === null) return <p role="status">{t('roleadmin.assignLoading')}</p>
  if (data === 'failed')
    return (
      <div role="alert">
        <Alert variant="danger">{t('roleadmin.assignFailed')}</Alert>
      </div>
    )
  const userIds = new Set(
    data.users.filter((u) => u.sources.some((s) => s.type === 'DIRECT')).map((u) => u.userId),
  )
  const groupIds = new Set(data.groups.map((g) => g.groupId))
  return (
    <div className="ms-page">
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      {slow && (
        <p role="status" className="ms-help">
          {t('admin.slow')}
        </p>
      )}
      <div className="ms-page-head">
        <h2>{t('roleadmin.users')}</h2>
        <Button variant="secondary" onClick={() => setAdding('users')}>
          {t('roleadmin.addUser')}
        </Button>
      </div>
      {data.users.length === 0 ? (
        <p>{t('roleadmin.noUsers')}</p>
      ) : (
        <div className="ms-scroll" role="region" tabIndex={0} aria-label={t('roleadmin.users')}>
          <table className="ms-simple-table">
            <thead>
              <tr>
                <th scope="col">{t('groupadmin.col.displayName')}</th>
                <th scope="col">{t('groupadmin.col.email')}</th>
                <th scope="col">{t('roleadmin.col.source')}</th>
                <th scope="col">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {data.users.map((u) => (
                <tr key={u.userId}>
                  <td className="ms-wrap">
                    {u.displayName}
                    {u.suspended && ` ${t('entity.suspended')}`}
                  </td>
                  <td className="ms-wrap">{u.email}</td>
                  <td>{u.sources.map(sourceText).join('・')}</td>
                  <td>
                    {u.sources.some((s) => s.type === 'DIRECT') && (
                      <Button
                        size="sm"
                        variant="ghost"
                        aria-label={t('entity.removeFor', { name: u.displayName })}
                        aria-disabled={busy}
                        onClick={() => void removeUser(u)}
                      >
                        {t('entity.remove')}
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <div className="ms-page-head">
        <h2>{t('roleadmin.groups')}</h2>
        <Button variant="secondary" onClick={() => setAdding('groups')}>
          {t('roleadmin.addGroup')}
        </Button>
      </div>
      {data.groups.length === 0 ? (
        <p>{t('roleadmin.noGroups')}</p>
      ) : (
        <div className="ms-scroll" role="region" tabIndex={0} aria-label={t('roleadmin.groups')}>
          <table className="ms-simple-table">
            <thead>
              <tr>
                <th scope="col">{t('groupadmin.col.name')}</th>
                <th scope="col">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {data.groups.map((g) => (
                <tr key={g.groupId}>
                  <td className="ms-wrap">{g.name}</td>
                  <td>
                    <Button
                      size="sm"
                      variant="ghost"
                      aria-label={t('entity.removeFor', { name: g.name })}
                      aria-disabled={busy}
                      onClick={() => void removeGroup(g)}
                    >
                      {t('entity.remove')}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {adding && (
        <CandidateDialog
          title={adding === 'users' ? t('roleadmin.addUser') : t('roleadmin.addGroup')}
          mode={adding}
          doneLabel={t('roleadmin.assignDone')}
          isDone={(cid) => (adding === 'users' ? userIds : groupIds).has(cid)}
          add={async (c) => {
            const r = await api(
              'POST',
              base,
              adding === 'users' ? { userId: c.id } : { groupId: c.id },
            )
            if (r.ok)
              return {
                text:
                  adding === 'users'
                    ? t('roleadmin.assignedUser', { name: c.name })
                    : t('roleadmin.assignedGroup', { name: c.name }),
                done: true,
              }
            if (r.problem.code === 'ROLE_NO_CHANGE')
              return { text: t('roleadmin.alreadyAssigned'), done: true }
            return { text: failureText(t, r), done: false }
          }}
          onClose={() => {
            setAdding(null)
            window.setTimeout(reload, 0)
          }}
        />
      )}
      {confirm && (
        <ConfirmDialog
          open
          title={t('roleadmin.unassignTitle')}
          confirmLabel={t('entity.remove')}
          danger
          busy={busy}
          onCancel={() => setConfirm(null)}
          onConfirm={() => void doRemoveUser(confirm.user)}
        >
          <p>{confirm.text}</p>
        </ConfirmDialog>
      )}
    </div>
  )
}
