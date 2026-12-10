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

import { Alert, Button, Dropdown, FormField, Modal, TextInput } from 'make-you-chic-ui'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import {
  ConfirmDialog,
  NoticeBar,
  pages,
  rangeText,
  useSlow,
  type Notice,
} from '../../shared/admin/adminParts'
import { api, type ApiResult, shellHandles } from '../../shared/api/apiClient'
import { AppLink } from '../../shared/ui/AppLink'
import { codePoints, trimWhiteSpace } from '../../shared/validation/userInput'

export type Kind = 'group' | 'role'

/** 名前の画面の確かめ（1〜64 コードポイント・制御文字なし）。 */
export function nameError(value: string): 'required' | 'tooLong' | 'control' | null {
  const trimmed = trimWhiteSpace(value)
  if (trimmed === '') return 'required'
  if (codePoints(trimmed) > 64) return 'tooLong'
  if (/\p{Cc}/u.test(trimmed)) return 'control'
  return null
}

/** 失敗の文（BUSY・知らない失敗）。 */
export function failureText(t: (k: string) => string, r: ApiResult<unknown>): string {
  if (!r.ok && (r.problem.code === 'ROLE_BUSY' || r.problem.code === 'GROUP_BUSY'))
    return t('entity.error.busy')
  return t('entity.error.other')
}

interface NameDialogProps {
  kind: Kind
  title: string
  initial: string
  submitLabel: string
  send: (name: string) => Promise<ApiResult<unknown>>
  onDone: (name: string) => void
  onClose: () => void
}

/** 名前の入力（作る・名前を変える）。 */
export function NameDialog({
  kind,
  title,
  initial,
  submitLabel,
  send,
  onDone,
  onClose,
}: NameDialogProps) {
  const { t } = useI18n()
  const [name, setName] = useState(initial)
  const [touched, setTouched] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const slow = useSlow(busy)
  const inputRef = useRef<HTMLInputElement>(null)
  const err = nameError(name)
  const length = codePoints(trimWhiteSpace(name))
  const help =
    length > 64 ? t('entity.over', { n: length - 64 }) : t('entity.remaining', { n: 64 - length })

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (busy) return
    setTouched(true)
    if (err) {
      inputRef.current?.focus()
      return
    }
    setBusy(true)
    setServerError(null)
    setFailure(null)
    const trimmed = trimWhiteSpace(name)
    const r = await send(trimmed)
    setBusy(false)
    if (r.ok) {
      onDone(trimmed)
      return
    }
    if (r.status === 401) {
      onClose()
      return
    }
    const code = r.problem.code ?? ''
    if (code === 'VALIDATION_FAILED') setServerError(t('entity.error.invalid'))
    else if (code.endsWith('_NAME_DUPLICATE'))
      setServerError(t('entity.error.duplicate', { kind: t(`kind.${kind}`) }))
    else if (code.endsWith('_NO_CHANGE')) setServerError(t('entity.error.noChange'))
    else if (!shellHandles(r.status, r.problem.code)) setFailure(failureText(t, r))
  }

  const shownError = serverError ?? (touched && err ? t(`entity.error.${err}`) : undefined)
  return (
    <Modal
      open
      onClose={() => !busy && onClose()}
      title={title}
      closeOnBackdropClick={false}
      initialFocusRef={inputRef}
      closeLabel={t('common.close')}
    >
      <form noValidate onSubmit={submit} className="ms-form">
        {failure && (
          <div role="alert">
            <Alert variant="danger">{failure}</Alert>
          </div>
        )}
        <FormField
          label={t('entity.name')}
          error={shownError}
          helperText={shownError ? undefined : help}
        >
          <TextInput
            ref={inputRef}
            value={name}
            onChange={(v) => {
              setName(v)
              setTouched(true)
              setServerError(null)
            }}
            autoComplete="off"
            readOnly={busy}
          />
        </FormField>
        {slow && (
          <p role="status" className="ms-help">
            {t('admin.slow')}
          </p>
        )}
        <div className="ms-actions">
          <Button type="button" variant="secondary" onClick={() => !busy && onClose()}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="primary" loading={busy} aria-disabled={busy}>
            {submitLabel}
          </Button>
        </div>
      </form>
    </Modal>
  )
}

interface EntityRow {
  id: number
  name: string
  cells: React.ReactNode[]
}

interface EntityListProps {
  kind: Kind
  /** 文言の頭（groupadmin・roleadmin）。 */
  prefix: string
  basePath: string
  apiPath: string
  columns: string[]
  toRow: (item: Record<string, unknown>) => EntityRow
  inUseText: (name: string, problem: Record<string, unknown>) => string
  inUseLink?: (id: number) => string
}

/** ロール・グループの一覧（UI-600・UI-610・UI-650）。 */
export function EntityListPage(p: EntityListProps) {
  const { t } = useI18n()
  const [page, setPage] = useState(1)
  const [data, setData] = useState<{
    items: Record<string, unknown>[]
    page: number
    size: number
    total: number
  } | null>(null)
  const [status, setStatus] = useState<'loading' | 'ready' | 'failed'>('loading')
  const [notice, setNotice] = useState<Notice>(null)
  const [noticeLink, setNoticeLink] = useState<string | null>(null)
  const [counter, setCounter] = useState(0)
  const [creating, setCreating] = useState(false)
  const [renaming, setRenaming] = useState<EntityRow | null>(null)
  const [deleting, setDeleting] = useState<EntityRow | null>(null)
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState<string | null>(null)
  const retried = useRef(false)
  const seq = useRef(0)
  const listHeading = useRef<HTMLHeadingElement>(null)
  // 押したページ送りのボタン（読んだ先で押せなくなれば一覧の見出しへフォーカスを移す。UI-050）
  const paged = useRef<'prev' | 'next' | null>(null)

  useEffect(() => {
    const id = ++seq.current
    // 読み直しの間も表は残し、状態を「読み込んでいます…」にする（その間の押下は捨てる）
    setStatus('loading')
    void api<{ items: Record<string, unknown>[]; page: number; size: number; total: number }>(
      'GET',
      `${p.apiPath}?page=${page}`,
    ).then((r) => {
      if (id !== seq.current) return
      if (r.ok) {
        if (r.data.items.length === 0 && r.data.total > 0 && page > 1 && !retried.current) {
          retried.current = true
          setPage(pages(r.data.total, r.data.size))
          return
        }
        retried.current = false
        setData(r.data)
        setStatus('ready')
        const from = paged.current
        paged.current = null
        if (
          (from === 'prev' && r.data.page <= 1) ||
          (from === 'next' && r.data.page >= pages(r.data.total, r.data.size))
        )
          listHeading.current?.focus()
      } else {
        paged.current = null
        if (!shellHandles(r.status, r.problem.code)) setStatus('failed')
      }
    })
  }, [page, counter, p.apiPath])
  const reload = () => setCounter((n) => n + 1)
  const loading = status === 'loading'
  /** 読み直しの間の押下を捨てる。 */
  const unlessLoading = (f: () => void) => () => {
    if (!loading) f()
  }
  const goTo = (target: number, from: 'prev' | 'next') => {
    if (loading) return
    paged.current = from
    setPage(target)
  }
  const kindName = t(`kind.${p.kind}`)

  const remove = async () => {
    if (!deleting) return
    setDeleteBusy(true)
    setDeleteError(null)
    const r = await api('DELETE', `${p.apiPath}/${encodeURIComponent(deleting.id)}`)
    setDeleteBusy(false)
    if (r.ok) {
      setNotice({
        variant: 'success',
        text: t('entity.deleted', { kind: kindName, name: deleting.name }),
      })
      setNoticeLink(null)
      setDeleting(null)
      window.setTimeout(reload, 0)
      return
    }
    if (r.status === 401) {
      setDeleting(null)
      return
    }
    if (r.problem.code?.endsWith('_IN_USE')) {
      setDeleting(null)
      setNotice({ variant: 'warning', text: p.inUseText(deleting.name, r.problem) })
      setNoticeLink(p.inUseLink ? p.inUseLink(deleting.id) : null)
      return
    }
    if (r.problem.code?.endsWith('_NOT_FOUND')) {
      setDeleting(null)
      reload()
      return
    }
    if (!shellHandles(r.status, r.problem.code)) setDeleteError(failureText(t, r))
  }

  const rows = (data?.items ?? []).map(p.toRow)
  return (
    <section className="ms-page">
      <div className="ms-page-head">
        <h1>{t(`${p.prefix}.heading`)}</h1>
        <Button variant="primary" onClick={unlessLoading(() => setCreating(true))}>
          {t(`${p.prefix}.create`)}
        </Button>
      </div>
      <NoticeBar
        notice={notice}
        onClose={() => {
          setNotice(null)
          setNoticeLink(null)
        }}
      />
      {noticeLink && (
        <p>
          <AppLink href={noticeLink}>{t('roleadmin.openAssignments')}</AppLink>
        </p>
      )}
      {status === 'failed' && (
        <div role="alert">
          <Alert variant="danger" action={{ label: t('entity.retry'), onClick: reload }}>
            {t('entity.loadFailed')}
          </Alert>
        </div>
      )}
      <h2 ref={listHeading} tabIndex={-1}>
        {t(`${p.prefix}.listHeading`)}
      </h2>
      <p role="status">
        {status === 'loading'
          ? t('admin.loadingAgain')
          : data
            ? rangeText(t, data.page, data.size, rows.length, data.total)
            : ''}
      </p>
      {data && rows.length === 0 && status === 'ready' && <p>{t(`${p.prefix}.empty`)}</p>}
      {rows.length > 0 && (
        <div
          className="ms-scroll"
          role="region"
          tabIndex={0}
          aria-label={t(`${p.prefix}.listHeading`)}
        >
          <table className="ms-simple-table">
            <thead>
              <tr>
                {p.columns.map((c) => (
                  <th key={c} scope="col">
                    {t(`${p.prefix}.col.${c}`)}
                  </th>
                ))}
                <th scope="col">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.id}>
                  <td className="ms-wrap">{row.name}</td>
                  {row.cells.map((cell, i) => (
                    <td key={i}>{cell}</td>
                  ))}
                  <td>
                    <div className="ms-row-actions">
                      <AppLink
                        href={`${p.basePath}/${encodeURIComponent(row.id)}`}
                        aria-label={t('entity.openFor', { name: row.name })}
                      >
                        {t('entity.open')}
                      </AppLink>
                      <Dropdown
                        placement="bottom-end"
                        items={[
                          {
                            label: t('entity.rename'),
                            onClick: unlessLoading(() => setRenaming(row)),
                          },
                          {
                            label: t('entity.delete'),
                            onClick: unlessLoading(() => {
                              setDeleteError(null)
                              setDeleting(row)
                            }),
                          },
                        ]}
                        trigger={
                          <Button
                            size="sm"
                            variant="ghost"
                            aria-label={t('common.actionsFor', {
                              label: t('common.actions'),
                              row: row.name,
                            })}
                          >
                            {t('common.actions')}
                          </Button>
                        }
                      />
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {data && data.total > 0 && (
        <div className="ms-pager">
          <Button
            size="sm"
            variant="secondary"
            aria-disabled={data.page <= 1 || loading}
            onClick={() => data.page > 1 && goTo(data.page - 1, 'prev')}
          >
            {t('table.previousPage')}
          </Button>
          <span>
            {t('admin.pageStatus', {
              page: data.page,
              pages: pages(data.total, data.size),
              total: data.total,
            })}
          </span>
          <Button
            size="sm"
            variant="secondary"
            aria-disabled={data.page >= pages(data.total, data.size) || loading}
            onClick={() => data.page < pages(data.total, data.size) && goTo(data.page + 1, 'next')}
          >
            {t('table.nextPage')}
          </Button>
        </div>
      )}
      {creating && (
        <NameDialog
          kind={p.kind}
          title={t(`${p.prefix}.createTitle`)}
          initial=""
          submitLabel={t('entity.create')}
          send={(name) => api('POST', p.apiPath, { name })}
          onClose={() => setCreating(false)}
          onDone={(name) => {
            setCreating(false)
            setNotice({ variant: 'success', text: t('entity.created', { kind: kindName, name }) })
            window.setTimeout(reload, 0)
          }}
        />
      )}
      {renaming && (
        <NameDialog
          kind={p.kind}
          title={t(`${p.prefix}.renameTitle`)}
          initial={renaming.name}
          submitLabel={t('entity.save')}
          send={(name) => api('PUT', `${p.apiPath}/${encodeURIComponent(renaming.id)}`, { name })}
          onClose={() => setRenaming(null)}
          onDone={(name) => {
            setRenaming(null)
            setNotice({ variant: 'success', text: t('entity.renamed', { kind: kindName, name }) })
            window.setTimeout(reload, 0)
          }}
        />
      )}
      {deleting && (
        <ConfirmDialog
          open
          title={t(`${p.prefix}.deleteTitle`)}
          confirmLabel={t('entity.deleteSubmit')}
          danger
          busy={deleteBusy}
          error={deleteError}
          onCancel={() => setDeleting(null)}
          onConfirm={() => void remove()}
        >
          <p>{t(`${p.prefix}.deleteBody`, { name: deleting.name })}</p>
        </ConfirmDialog>
      )}
    </section>
  )
}

export interface Candidate {
  id: number
  name: string
  sub?: string
  suspended?: boolean
}

interface CandidateDialogProps {
  title: string
  mode: 'users' | 'groups'
  doneLabel: string
  isDone: (id: number) => boolean
  /** 足す。結果の文と、その候補を済みにするか（成功・すでに済み）を返す。 */
  add: (c: Candidate) => Promise<{ text: string; done: boolean }>
  onClose: () => void
}

/** 候補の Modal（メンバー・割り当てを足す。UI-600）。 */
export function CandidateDialog({
  title,
  mode,
  doneLabel,
  isDone,
  add,
  onClose,
}: CandidateDialogProps) {
  const { t } = useI18n()
  const [query, setQuery] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [state, setState] = useState<'idle' | 'searching' | 'ready' | 'failed'>('idle')
  const [items, setItems] = useState<Candidate[]>([])
  const [page, setPage] = useState(1)
  const [total, setTotal] = useState(0)
  const [done, setDone] = useState<Set<number>>(new Set())
  const [result, setResult] = useState('')
  const [busy, setBusy] = useState<number | null>(null)
  const slow = useSlow(busy !== null)
  const inputRef = useRef<HTMLInputElement>(null)

  const load = async (target: number) => {
    setState('searching')
    const path =
      mode === 'users'
        ? `/api/admin/users?${new URLSearchParams({ page: '1', ...(query.trim() ? { q: trimWhiteSpace(query) } : {}) })}`
        : `/api/admin/groups?page=${target}`
    const r = await api<{ items: Record<string, unknown>[]; total: number }>('GET', path)
    if (!r.ok) {
      setState('failed')
      return
    }
    setItems(
      r.data.items.slice(0, 20).map((i) =>
        mode === 'users'
          ? {
              id: Number(i.userId),
              name: String(i.displayName),
              sub: String(i.email),
              suspended: Boolean(i.suspended),
            }
          : { id: Number(i.groupId), name: String(i.name) },
      ),
    )
    setTotal(r.data.total)
    setPage(target)
    setState('ready')
  }

  useEffect(() => {
    if (mode === 'groups') void load(1)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const search = (e: FormEvent) => {
    e.preventDefault()
    if (codePoints(trimWhiteSpace(query)) > 254) {
      setError(t('entity.userSearchTooLong'))
      return
    }
    setError(null)
    void load(1)
  }

  const statusText =
    state === 'searching'
      ? t('entity.searching')
      : state === 'failed'
        ? t('entity.candidateFailed')
        : state === 'ready'
          ? items.length === 0
            ? t('entity.notFoundCandidates')
            : t('entity.found', { n: mode === 'users' ? items.length : total })
          : ''
  return (
    <Modal
      open
      onClose={onClose}
      title={title}
      size="lg"
      initialFocusRef={mode === 'users' ? inputRef : undefined}
      closeLabel={t('common.close')}
    >
      {mode === 'users' && (
        <form role="search" noValidate onSubmit={search} className="ms-inline-form">
          <FormField label={t('entity.userSearch')} error={error ?? undefined}>
            <TextInput ref={inputRef} value={query} onChange={setQuery} autoComplete="off" />
          </FormField>
          <div className="ms-actions">
            <Button type="submit" variant="primary">
              {t('entity.search')}
            </Button>
          </div>
        </form>
      )}
      <p role="status">{statusText}</p>
      <p role="status" className="ms-help">
        {result}
      </p>
      {slow && (
        <p role="status" className="ms-help">
          {t('admin.slow')}
        </p>
      )}
      {items.length > 0 && (
        <ul className="ms-candidates">
          {items.map((c) => {
            const already = done.has(c.id) || isDone(c.id)
            const reasonId = `candidate-done-${c.id}`
            return (
              <li key={c.id}>
                <span>
                  {c.name}
                  {c.sub ? `（${c.sub}）` : ''}
                  {c.suspended ? ` ${t('entity.suspended')}` : ''}
                  {already && (
                    <span id={reasonId} className="ms-help">
                      {' '}
                      {doneLabel}
                    </span>
                  )}
                </span>
                <Button
                  size="sm"
                  variant="secondary"
                  aria-disabled={already || busy !== null}
                  aria-describedby={already ? reasonId : undefined}
                  aria-label={t('entity.addFor', { name: c.name })}
                  loading={busy === c.id}
                  onClick={async () => {
                    if (already || busy !== null) return
                    setBusy(c.id)
                    const { text, done: added } = await add(c)
                    setBusy(null)
                    // 足せなかった候補は済みにしない（もう一度足せる）
                    if (added) setDone((prev) => new Set(prev).add(c.id))
                    setResult(text)
                  }}
                >
                  {t('entity.add')}
                </Button>
              </li>
            )
          })}
        </ul>
      )}
      {mode === 'groups' && total > 20 && (
        <div className="ms-pager">
          <Button
            size="sm"
            variant="secondary"
            aria-disabled={page <= 1}
            onClick={() => page > 1 && void load(page - 1)}
          >
            {t('table.previousPage')}
          </Button>
          <Button
            size="sm"
            variant="secondary"
            aria-disabled={page >= pages(total, 20)}
            onClick={() => page < pages(total, 20) && void load(page + 1)}
          >
            {t('table.nextPage')}
          </Button>
        </div>
      )}
      <div className="ms-actions">
        <Button variant="secondary" onClick={onClose}>
          {t('common.close')}
        </Button>
      </div>
    </Modal>
  )
}
