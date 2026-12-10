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
  Dropdown,
  FormField,
  Modal,
  RadioGroup,
  TextInput,
  useToast,
  type MenuItem,
} from 'make-you-chic-ui'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { translate, useI18n } from '../../app/i18n/I18nContext'
import { LANGUAGES, LANGUAGE_NAMES, isLanguage, type Language } from '../../app/i18n/types'
import { useAppState } from '../../app/session/AppStateContext'
import { formatMinute, useDisplayTimeZone } from '../../app/time/DisplayTimeZone'
import {
  ConfirmDialog,
  Mark,
  NoticeBar,
  Pager,
  rangeText,
  type Notice,
} from '../../shared/admin/adminParts'
import { api, shellHandles } from '../../shared/api/apiClient'
import { AppLink } from '../../shared/ui/AppLink'
import { Time } from '../../shared/ui/Time'
import { codePoints, displayNameError, trimWhiteSpace } from '../../shared/validation/userInput'

interface UserRow {
  userId: number
  email: string
  displayName: string
  language: string
  admin: boolean
  suspended: boolean
  locked: boolean
  lockedUntil: string | null
  resettable: boolean
  registeredAt: string
  self: boolean
}

interface UserPage {
  items: UserRow[]
  page: number
  size: number
  total: number
}

type Op = 'grant' | 'revoke' | 'suspend' | 'resume' | 'reset'

const OP_PATH: Record<Op, string> = {
  grant: 'grant-admin',
  revoke: 'revoke-admin',
  suspend: 'suspend',
  resume: 'resume',
  reset: 'reset-login-failures',
}

/** 利用者の管理（UI-500〜UI-508）。 */
export function UserAdminPage() {
  const { t, language: current } = useI18n()
  const toast = useToast()
  const { updateUser } = useAppState()
  const [page, setPage] = useState(1)
  const [query, setQuery] = useState('')
  const [input, setInput] = useState('')
  const [searchError, setSearchError] = useState<string | null>(null)
  const [data, setData] = useState<UserPage | null>(null)
  const [status, setStatus] = useState<'loading' | 'ready' | 'failed'>('loading')
  const [notice, setNotice] = useState<Notice>(null)
  const [counter, setCounter] = useState(0)
  const [confirm, setConfirm] = useState<{ op: Op; row: UserRow } | null>(null)
  const [busyRow, setBusyRow] = useState<number | null>(null)
  const [dialogError, setDialogError] = useState<string | null>(null)
  const [profile, setProfile] = useState<UserRow | null>(null)
  const [roles, setRoles] = useState<UserRow | null>(null)
  const seq = useRef(0)
  const listHeading = useRef<HTMLHeadingElement>(null)
  const focusAfter = useRef<number | null>(null)
  // 押したページ送りのボタン（読んだ先で押せなくなれば一覧の見出しへフォーカスを移す。UI-050）
  const paged = useRef<'prev' | 'next' | null>(null)

  useEffect(() => {
    const id = ++seq.current
    // 読み直しの間も表は残し、状態を「読み込んでいます…」にする（その間の検索・ページ送りは捨てる）
    setStatus('loading')
    const params = new URLSearchParams({ page: String(page) })
    if (query) params.set('q', query)
    void api<UserPage>('GET', `/api/admin/users?${params}`).then((r) => {
      if (id !== seq.current) return
      if (r.ok) {
        if (r.data.items.length === 0 && r.data.total > 0 && page > 1) {
          setPage(Math.max(1, Math.ceil(r.data.total / r.data.size)))
          return
        }
        setData(r.data)
        setStatus('ready')
        const from = paged.current
        paged.current = null
        if (
          (from === 'prev' && r.data.page <= 1) ||
          (from === 'next' && r.data.page >= Math.max(1, Math.ceil(r.data.total / r.data.size)))
        )
          listHeading.current?.focus()
        const target = focusAfter.current
        focusAfter.current = null
        if (target !== null) {
          window.setTimeout(() => {
            const el = document.querySelector<HTMLElement>(`[data-user-actions="${target}"] button`)
            ;(el ?? listHeading.current)?.focus()
          }, 0)
        }
      } else {
        paged.current = null
        if (r.status === 400 && r.problem.code === 'VALIDATION_FAILED') {
          setSearchError(t('useradmin.searchInvalid'))
          setStatus('ready')
        } else if (!shellHandles(r.status, r.problem.code)) {
          setStatus('failed')
        }
      }
    })
  }, [page, query, counter, t])

  const reload = () => setCounter((n) => n + 1)

  const loading = status === 'loading'

  const search = (e: FormEvent) => {
    e.preventDefault()
    if (loading) return
    const q = trimWhiteSpace(input)
    if (codePoints(q) > 254) {
      setSearchError(t('useradmin.searchTooLong'))
      return
    }
    setSearchError(null)
    setPage(1)
    setQuery(q)
    reload()
  }

  const run = async () => {
    if (!confirm) return
    const { op, row } = confirm
    setBusyRow(row.userId)
    setDialogError(null)
    const r = await api('POST', `/api/admin/users/${encodeURIComponent(row.userId)}/${OP_PATH[op]}`)
    setBusyRow(null)
    setConfirm(null)
    focusAfter.current = row.userId
    if (r.ok) {
      toast.show({
        message: t(`useradmin.${op}.done`, { name: row.displayName }),
        variant: 'success',
      })
    } else if (!shellHandles(r.status, r.problem.code) && r.status !== 401) {
      const code = r.problem.code ?? ''
      const key = `useradmin.error.${code}`
      const text = t(key, { name: row.displayName })
      setNotice({ variant: 'warning', text: text === key ? t('useradmin.error.other') : text })
    }
    reload()
  }

  const actions = (row: UserRow): MenuItem[] => {
    const busy = busyRow === row.userId
    const suffix = busy ? t('tables.action.busy') : ''
    const items: MenuItem[] = []
    const open = (op: Op) => () => {
      setDialogError(null)
      setConfirm({ op, row })
    }
    if (!row.suspended) {
      if (row.admin) {
        items.push({
          label: t('useradmin.action.revoke') + suffix,
          disabled: busy || row.self,
          description: row.self ? t('useradmin.action.revokeSelf') : undefined,
          onClick: open('revoke'),
        })
      } else {
        items.push({
          label: t('useradmin.action.grant') + suffix,
          disabled: busy,
          onClick: open('grant'),
        })
      }
      items.push({
        label: t('useradmin.action.suspend') + suffix,
        disabled: busy || row.self,
        description: row.self ? t('useradmin.action.suspendSelf') : undefined,
        onClick: open('suspend'),
      })
    } else {
      items.push({
        label: t('useradmin.action.resume') + suffix,
        disabled: busy,
        onClick: open('resume'),
      })
    }
    if (row.resettable)
      items.push({
        label: t('useradmin.action.reset') + suffix,
        disabled: busy,
        onClick: open('reset'),
      })
    items.push({
      label: t('useradmin.action.profile'),
      disabled: busy,
      onClick: () => setProfile(row),
    })
    items.push({ label: t('useradmin.action.roles'), onClick: () => setRoles(row) })
    return items
  }

  const rows = data?.items ?? []
  return (
    <section className="ms-page">
      <h1>{t('useradmin.heading')}</h1>
      <form role="search" noValidate onSubmit={search} className="ms-inline-form">
        <FormField
          label={t('useradmin.searchLabel')}
          helperText={t('useradmin.searchHelp')}
          error={searchError ?? undefined}
        >
          <TextInput value={input} onChange={setInput} autoComplete="off" />
        </FormField>
        <div className="ms-actions">
          <Button type="submit" variant="primary" aria-disabled={loading}>
            {t('useradmin.search')}
          </Button>
          <Button
            type="button"
            variant="secondary"
            aria-disabled={loading}
            onClick={() => {
              if (loading) return
              setInput('')
              setQuery('')
              setSearchError(null)
              setPage(1)
              reload()
            }}
          >
            {t('useradmin.searchClear')}
          </Button>
        </div>
      </form>
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      {status === 'failed' && (
        <div role="alert">
          <Alert variant="danger" action={{ label: t('admin.reload'), onClick: reload }}>
            {t('useradmin.loadFailed')}
          </Alert>
        </div>
      )}
      <h2 ref={listHeading} tabIndex={-1}>
        {t('useradmin.listHeading')}
      </h2>
      <p role="status">
        {loading
          ? data
            ? t('admin.loadingAgain')
            : t('useradmin.loading')
          : data
            ? rangeText(t, data.page, data.size, rows.length, data.total)
            : ''}
      </p>
      {data && rows.length === 0 && (
        <p>
          {query && data.total === 0
            ? t('useradmin.searchNoHit', { q: query })
            : t('useradmin.emptyPage')}
        </p>
      )}
      {rows.length > 0 && (
        <div
          className="ms-scroll"
          role="region"
          tabIndex={0}
          aria-label={t('useradmin.listHeading')}
        >
          <table className="ms-simple-table">
            <thead>
              <tr>
                {['email', 'name', 'admin', 'status', 'lock', 'registered'].map((c) => (
                  <th key={c} scope="col">
                    {t(`useradmin.col.${c}`)}
                  </th>
                ))}
                <th scope="col">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.userId}>
                  <td className="ms-wrap">{row.email}</td>
                  <td className="ms-wrap">
                    {row.displayName}{' '}
                    {row.self && <Badge variant="secondary">{t('useradmin.badge.self')}</Badge>}
                  </td>
                  <td>
                    <Mark>
                      {row.admin && <Badge variant="primary">{t('useradmin.badge.admin')}</Badge>}
                    </Mark>
                  </td>
                  <td>
                    {row.suspended ? (
                      <Badge variant="danger">{t('useradmin.badge.suspended')}</Badge>
                    ) : (
                      <Badge variant="success">{t('useradmin.badge.active')}</Badge>
                    )}
                  </td>
                  <td>
                    <Mark>
                      {row.locked && (
                        <>
                          <Badge variant="danger">{t('useradmin.badge.locked')}</Badge>{' '}
                          {row.lockedUntil && <LockedUntil value={row.lockedUntil} />}
                        </>
                      )}
                    </Mark>
                  </td>
                  <td>
                    <Time value={row.registeredAt} />
                  </td>
                  <td data-user-actions={row.userId}>
                    <Dropdown
                      placement="bottom-end"
                      items={actions(row)}
                      trigger={
                        <Button
                          size="sm"
                          variant="ghost"
                          aria-label={t('common.actionsFor', {
                            label: t('common.actions'),
                            row: t('useradmin.actionsFor', {
                              name: row.displayName,
                              email: row.email,
                            }),
                          })}
                        >
                          {t('common.actions')}
                        </Button>
                      }
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {data && data.total > 0 && (
        <Pager
          page={data.page}
          total={data.total}
          size={data.size}
          busy={loading}
          onPage={(p) => {
            paged.current = p < data.page ? 'prev' : 'next'
            setPage(p)
          }}
        />
      )}
      {confirm && (
        <ConfirmDialog
          open
          title={t(`useradmin.${confirm.op}.title`)}
          confirmLabel={t(`useradmin.${confirm.op}.submit`)}
          danger={confirm.op === 'revoke' || confirm.op === 'suspend'}
          busy={busyRow !== null}
          error={dialogError}
          onCancel={() => setConfirm(null)}
          onConfirm={() => void run()}
        >
          <p>
            {t('useradmin.target', { name: confirm.row.displayName, email: confirm.row.email })}
          </p>
          <p>{t(`useradmin.${confirm.op}.body`, { name: confirm.row.displayName })}</p>
        </ConfirmDialog>
      )}
      {profile && (
        <ProfileDialog
          row={profile}
          onClose={() => setProfile(null)}
          onSaved={(name, language) => {
            setProfile(null)
            if (profile.self) updateUser({ displayName: name, language })
            // 自分の行なら送った言語で、ほかの行なら今の言語で知らせる（古い t を使わない）
            const toastLanguage = profile.self ? language : current
            window.setTimeout(
              () =>
                toast.show({
                  message: translate(toastLanguage, 'useradmin.profile.done', { name }),
                  variant: 'success',
                }),
              0,
            )
            focusAfter.current = profile.userId
            reload()
          }}
        />
      )}
      {roles && (
        <RolesDialog
          row={roles}
          onClose={() => {
            const id = roles.userId
            setRoles(null)
            window.setTimeout(
              () =>
                document.querySelector<HTMLElement>(`[data-user-actions="${id}"] button`)?.focus(),
              0,
            )
          }}
        />
      )}
    </section>
  )
}

function LockedUntil({ value }: { value: string }) {
  const { t } = useI18n()
  const { state } = useDisplayTimeZone()
  if (state.status !== 'ready') return <Time value={value} />
  const full = formatMinute(value, state.zone)
  const today = formatMinute(new Date().toISOString(), state.zone).substring(0, 10)
  const text = full.startsWith(today) ? full.substring(11) : full
  return <time dateTime={value}>{t('useradmin.lockedUntil', { time: text })}</time>
}

function ProfileDialog({
  row,
  onClose,
  onSaved,
}: {
  row: UserRow
  onClose: () => void
  onSaved: (name: string, language: Language) => void
}) {
  const { t } = useI18n()
  const [name, setName] = useState(row.displayName)
  const [language, setLanguage] = useState<Language>(isLanguage(row.language) ? row.language : 'ja')
  const [error, setError] = useState<string | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [notFound, setNotFound] = useState(false)
  const [busy, setBusy] = useState(false)
  const nameRef = useRef<HTMLInputElement>(null)

  const save = async (e: FormEvent) => {
    e.preventDefault()
    if (busy || notFound) return
    const err = displayNameError(name)
    if (err) {
      setError(t(`useradmin.profile.error.${err}`))
      nameRef.current?.focus()
      return
    }
    setError(null)
    setFailure(null)
    setBusy(true)
    const trimmed = trimWhiteSpace(name)
    const r = await api('PUT', `/api/admin/users/${encodeURIComponent(row.userId)}/profile`, {
      displayName: trimmed,
      language,
    })
    setBusy(false)
    if (r.ok) {
      onSaved(trimmed, language)
    } else if (r.status === 400 && r.problem.code === 'VALIDATION_FAILED') {
      const fe = r.problem.fieldErrors?.find((f) => f.field === 'displayName')
      if (fe) setError(t('useradmin.profile.validation'))
      else setFailure(t('useradmin.profile.validation'))
    } else if (r.status === 404 && r.problem.code === 'USER_NOT_FOUND') {
      setNotFound(true)
      setFailure(t('useradmin.profile.notFound'))
    } else if (!shellHandles(r.status, r.problem.code)) {
      setFailure(t('useradmin.profile.failed'))
    }
  }

  return (
    <Modal
      open
      onClose={() => !busy && onClose()}
      title={t('useradmin.profile.title')}
      closeOnBackdropClick={false}
      initialFocusRef={nameRef}
      closeLabel={t('common.close')}
    >
      <form noValidate onSubmit={save} className="ms-form">
        <p>{t('useradmin.target', { name: row.displayName, email: row.email })}</p>
        {failure && (
          <div role="alert">
            <Alert variant="danger">{failure}</Alert>
          </div>
        )}
        <FormField label={t('useradmin.profile.name')} error={error ?? undefined}>
          <TextInput
            ref={nameRef}
            value={name}
            onChange={setName}
            autoComplete="off"
            readOnly={busy}
          />
        </FormField>
        <RadioGroup
          name="profile-language"
          legend={t('useradmin.profile.language')}
          value={language}
          disabled={busy}
          options={LANGUAGES.map((l) => ({ value: l, label: LANGUAGE_NAMES[l], lang: l }))}
          onChange={(v) => setLanguage(v as Language)}
        />
        <div className="ms-actions">
          <Button type="button" variant="secondary" onClick={() => !busy && onClose()}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="primary" loading={busy} aria-disabled={busy || notFound}>
            {t('useradmin.profile.save')}
          </Button>
        </div>
      </form>
    </Modal>
  )
}

interface UserRole {
  roleId: number
  name: string
  sources: { type: string; groupId: number | null; name: string | null }[]
}

function RolesDialog({ row, onClose }: { row: UserRow; onClose: () => void }) {
  const { t } = useI18n()
  const [state, setState] = useState<
    | { status: 'loading' }
    | { status: 'ready'; roles: UserRole[] }
    | { status: 'error'; key: string }
  >({ status: 'loading' })
  useEffect(() => {
    void api<UserRole[]>('GET', `/api/admin/users/${encodeURIComponent(row.userId)}/roles`).then(
      (r) => {
        if (r.ok) setState({ status: 'ready', roles: r.data })
        else
          setState({
            status: 'error',
            key:
              r.problem.code === 'USER_NOT_FOUND'
                ? 'useradmin.roles.notFound'
                : 'useradmin.roles.failed',
          })
      },
    )
  }, [row.userId])
  return (
    <Modal
      open
      onClose={onClose}
      title={t('useradmin.roles.title', { name: row.displayName })}
      closeLabel={t('common.close')}
    >
      {state.status === 'loading' && <p role="status">{t('useradmin.roles.loading')}</p>}
      {state.status === 'error' && (
        <div role="alert">
          <Alert variant="danger">{t(state.key)}</Alert>
        </div>
      )}
      {state.status === 'ready' &&
        (state.roles.length === 0 ? (
          <p>{t('useradmin.roles.empty')}</p>
        ) : (
          <ul>
            {state.roles.map((role) => (
              <li key={role.roleId}>
                {role.name}（
                {role.sources
                  .map((s) =>
                    s.type === 'DIRECT'
                      ? t('useradmin.roles.direct')
                      : t('useradmin.roles.group', { name: s.name ?? '' }),
                  )
                  .join('・')}
                ）
              </li>
            ))}
          </ul>
        ))}
      <p>
        <AppLink href="/admin/roles" onClick={onClose}>
          {t('useradmin.roles.link')}
        </AppLink>
      </p>
    </Modal>
  )
}
