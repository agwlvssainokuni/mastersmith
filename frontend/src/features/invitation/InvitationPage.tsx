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

import { Alert, Button, FormField, Modal, RadioGroup, TextInput, useToast } from 'make-you-chic-ui'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { LANGUAGES, LANGUAGE_NAMES, type Language } from '../../app/i18n/types'
import { ConfirmDialog, NoticeBar, pages, type Notice } from '../../shared/admin/adminParts'
import { api, type ApiResult, shellHandles } from '../../shared/api/apiClient'
import { Time } from '../../shared/ui/Time'

interface InvitationRow {
  invitationId: number
  email: string
  language: string
  invitedBy: string
  invitedAt: string
  expiresAt: string
  sendResult: string
  expired: boolean
}

interface InvitationPageData {
  items: InvitationRow[]
  page: number
  size: number
  total: number
  invitationEnabled: boolean
  unavailableReasons: string[]
}

function errorText(t: (k: string) => string, r: ApiResult<unknown>): string {
  if (r.ok) return ''
  if (r.networkError) return t('invitation.error.network')
  if (r.problem.code === 'INVITATION_NOT_FOUND') return t('invitation.error.INVITATION_NOT_FOUND')
  return r.status >= 500 ? t('invitation.error.server') : t('invitation.error.client')
}

const isPositiveInt = (v: unknown): v is number =>
  typeof v === 'number' && Number.isInteger(v) && v > 0

/** 招待を使えない理由（UI-522）。 */
function Unavailable({ reasons }: { reasons: string[] }) {
  const { t } = useI18n()
  const known = reasons.filter(
    (r) => r === 'SMTP_NOT_CONFIGURED' || r === 'BASE_URL_NOT_CONFIGURED',
  )
  if (known.length === 1 && reasons.length === 1) {
    return (
      <Alert variant="warning">
        {t('invitation.unavailable.one', { reason: t(`invitation.unavailable.${known[0]}`) })}
      </Alert>
    )
  }
  return (
    <Alert variant="warning" title={t('invitation.unavailable.heading')}>
      {known.length === 0 ? (
        t('invitation.unavailable.unknown')
      ) : (
        <ul>
          {known.map((r) => (
            <li key={r}>{t(`invitation.unavailable.${r}`)}</li>
          ))}
        </ul>
      )}
    </Alert>
  )
}

/** 利用者の招待（UI-520〜UI-526）。 */
export function InvitationPage() {
  const { t, language } = useI18n()
  const toast = useToast()
  const [page, setPage] = useState(1)
  const [data, setData] = useState<InvitationPageData | null>(null)
  const [status, setStatus] = useState<'loading' | 'ready' | 'failed'>('loading')
  const [notice, setNotice] = useState<Notice>(null)
  const [counter, setCounter] = useState(0)
  const [inviting, setInviting] = useState(false)
  const [busyRow, setBusyRow] = useState<number | null>(null)
  const [cancelling, setCancelling] = useState<InvitationRow | null>(null)
  const [cancelBusy, setCancelBusy] = useState(false)
  const seq = useRef(0)
  const listHeading = useRef<HTMLHeadingElement>(null)
  const inviteButton = useRef<HTMLButtonElement>(null)
  // 押したページ送りのボタン（読んだ先で押せなくなれば一覧の見出しへフォーカスを移す。UI-050）
  const paged = useRef<'prev' | 'next' | null>(null)
  // 読んだ後にフォーカスを移す招待（「一覧でこの招待を見る」。UI-523）
  const focusRow = useRef<number | null>(null)

  useEffect(() => {
    const id = ++seq.current
    void api<InvitationPageData>('GET', `/api/admin/invitations?page=${page}`).then((r) => {
      if (id !== seq.current) return
      if (r.ok) {
        if (r.data.items.length === 0 && r.data.total > 0 && page > 1) {
          setPage(pages(r.data.total, r.data.size))
          return
        }
        setData(r.data)
        setStatus('ready')
        const from = paged.current
        const row = focusRow.current
        paged.current = null
        focusRow.current = null
        window.setTimeout(() => {
          if (row !== null) {
            const el = document.querySelector<HTMLElement>(`[data-invitation="${row}"]`)
            ;(el ?? listHeading.current)?.focus()
          } else if (
            (from === 'prev' && r.data.page <= 1) ||
            (from === 'next' && r.data.page >= pages(r.data.total, r.data.size))
          ) {
            listHeading.current?.focus()
          }
        }, 0)
      } else {
        paged.current = null
        focusRow.current = null
        if (!shellHandles(r.status, r.problem.code)) setStatus('failed')
      }
    })
  }, [page, counter])
  const reload = () => setCounter((n) => n + 1)

  const resend = async (row: InvitationRow) => {
    if (busyRow !== null) return
    setBusyRow(row.invitationId)
    setNotice(null)
    const r = await api<{ sendResult: string }>(
      'POST',
      `/api/admin/invitations/${encodeURIComponent(row.invitationId)}/resend`,
    )
    setBusyRow(null)
    if (r.ok) {
      if (r.data?.sendResult === 'SENT')
        toast.show({ message: t('invitation.resent'), variant: 'success' })
      else setNotice({ variant: 'warning', text: t('invitation.resentFailed') })
    } else if (!shellHandles(r.status, r.problem.code)) {
      setNotice({ variant: 'danger', text: errorText(t, r) })
    }
    reload()
  }

  const cancel = async () => {
    if (!cancelling) return
    setCancelBusy(true)
    setNotice(null)
    const r = await api(
      'POST',
      `/api/admin/invitations/${encodeURIComponent(cancelling.invitationId)}/cancel`,
    )
    setCancelBusy(false)
    setCancelling(null)
    if (r.ok) toast.show({ message: t('invitation.cancelled'), variant: 'success' })
    else if (!shellHandles(r.status, r.problem.code))
      setNotice({ variant: 'danger', text: errorText(t, r) })
    window.setTimeout(reload, 0)
  }

  const rows = data?.items ?? []
  const from = data ? (data.page - 1) * data.size + 1 : 0
  return (
    <section className="ms-page">
      <div className="ms-page-head">
        <h1>{t('invitation.heading')}</h1>
        <Button ref={inviteButton} variant="primary" onClick={() => setInviting(true)}>
          {t('invitation.invite')}
        </Button>
      </div>
      {data && !data.invitationEnabled && <Unavailable reasons={data.unavailableReasons} />}
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      <h2 ref={listHeading} tabIndex={-1}>
        {t('invitation.listHeading')}
      </h2>
      {status === 'loading' && <p role="status">{t('invitation.loading')}</p>}
      {status === 'failed' && (
        <div role="alert">
          <Alert variant="danger" action={{ label: t('admin.reload'), onClick: reload }}>
            {t('invitation.loadFailed')}
          </Alert>
        </div>
      )}
      {status === 'ready' && data && rows.length === 0 && <p>{t('invitation.empty')}</p>}
      {rows.length > 0 && data && (
        <>
          <p role="status">
            {t('invitation.pageStatus', {
              from,
              to: from + rows.length - 1,
              total: data.total,
              page: data.page,
              pages: pages(data.total, data.size),
            })}
          </p>
          <div
            className="ms-scroll"
            role="region"
            tabIndex={0}
            aria-label={t('invitation.listHeading')}
          >
            <table className="ms-simple-table">
              <thead>
                <tr>
                  {[
                    'email',
                    'language',
                    'invitedBy',
                    'invitedAt',
                    'expiresAt',
                    'sendResult',
                    'status',
                  ].map((c) => (
                    <th key={c} scope="col">
                      {t(`invitation.col.${c}`)}
                    </th>
                  ))}
                  <th scope="col">{t('common.actions')}</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.invitationId} data-invitation={row.invitationId} tabIndex={-1}>
                    <td className="ms-wrap">{row.email}</td>
                    <td lang={row.language}>
                      {LANGUAGE_NAMES[row.language as Language] ?? row.language}
                    </td>
                    <td>{row.invitedBy || t('invitation.unknownInviter')}</td>
                    <td>
                      <Time value={row.invitedAt} />
                    </td>
                    <td>
                      <Time value={row.expiresAt} />
                    </td>
                    <td>
                      {row.sendResult === 'SENT' ? t('invitation.sent') : t('invitation.failed')}
                    </td>
                    <td>{row.expired ? t('invitation.expired') : t('invitation.valid')}</td>
                    <td>
                      <div className="ms-row-actions">
                        <Button
                          size="sm"
                          variant="secondary"
                          loading={busyRow === row.invitationId}
                          aria-disabled={busyRow !== null}
                          aria-label={
                            busyRow === row.invitationId
                              ? t('invitation.resending', { email: row.email })
                              : t('invitation.resendFor', { email: row.email })
                          }
                          onClick={() => void resend(row)}
                        >
                          {t('invitation.resend')}
                        </Button>
                        <Button
                          size="sm"
                          variant="ghost"
                          aria-label={t('invitation.cancelFor', { email: row.email })}
                          onClick={() => setCancelling(row)}
                        >
                          {t('invitation.cancel')}
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="ms-pager">
            <Button
              size="sm"
              variant="secondary"
              aria-disabled={data.page <= 1}
              onClick={() => {
                if (data.page <= 1) return
                paged.current = 'prev'
                setPage(data.page - 1)
              }}
            >
              {t('table.previousPage')}
            </Button>
            <Button
              size="sm"
              variant="secondary"
              aria-disabled={data.page >= pages(data.total, data.size)}
              onClick={() => {
                if (data.page >= pages(data.total, data.size)) return
                paged.current = 'next'
                setPage(data.page + 1)
              }}
            >
              {t('table.nextPage')}
            </Button>
          </div>
        </>
      )}
      {inviting && (
        <InviteDialog
          defaultLanguage={language}
          onClose={() => {
            setInviting(false)
            window.setTimeout(() => inviteButton.current?.focus(), 0)
          }}
          onDone={(sendResult) => {
            setInviting(false)
            // 成功したら前の失敗の知らせを消す（知らせは1つだけ。UI-520）
            if (sendResult === 'SENT') {
              setNotice(null)
              toast.show({ message: t('invitation.done.sent'), variant: 'success' })
            } else setNotice({ variant: 'warning', text: t('invitation.done.failed') })
            window.setTimeout(reload, 0)
          }}
          onShowRow={(invitationId, rowPage) => {
            setInviting(false)
            // Modal が閉じ終わってから、その行のページを読み、行へフォーカスを移す
            window.setTimeout(() => {
              focusRow.current = invitationId
              setPage(rowPage)
              reload()
            }, 0)
          }}
        />
      )}
      {cancelling && (
        <ConfirmDialog
          open
          title={t('invitation.cancelDialog.title')}
          confirmLabel={t('invitation.cancel')}
          danger
          busy={cancelBusy}
          onCancel={() => setCancelling(null)}
          onConfirm={() => void cancel()}
        >
          <p>{t('invitation.cancelDialog.body', { email: cancelling.email })}</p>
        </ConfirmDialog>
      )}
    </section>
  )
}

function InviteDialog({
  defaultLanguage,
  onClose,
  onDone,
  onShowRow,
}: {
  defaultLanguage: Language
  onClose: () => void
  onDone: (sendResult: string) => void
  onShowRow: (invitationId: number, page: number) => void
}) {
  const { t } = useI18n()
  const [email, setEmail] = useState('')
  const [language, setLanguage] = useState<Language>(defaultLanguage)
  const [error, setError] = useState<string | null>(null)
  const [reasons, setReasons] = useState<string[] | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [pending, setPending] = useState<{ invitationId: number; page: number } | null>(null)
  const [busy, setBusy] = useState(false)
  const emailRef = useRef<HTMLInputElement>(null)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (busy) return
    setFailure(null)
    setReasons(null)
    setPending(null)
    if (email.trim() === '') {
      setError(t('invitation.dialog.emailRequired'))
      emailRef.current?.focus()
      return
    }
    setError(null)
    setBusy(true)
    const r = await api<{ sendResult: string }>('POST', '/api/admin/invitations', {
      email,
      language,
    })
    setBusy(false)
    if (r.ok) {
      onDone(r.data?.sendResult ?? 'FAILED')
      return
    }
    const code = r.problem.code
    if (r.status === 400 && code === 'VALIDATION_FAILED')
      setError(t('invitation.dialog.invalidEmail'))
    else if (code === 'INVITATION_EMAIL_REGISTERED') setError(t('invitation.dialog.registered'))
    else if (code === 'INVITATION_ALREADY_PENDING') {
      setError(t('invitation.dialog.pending'))
      // その行の位置（招待の ID と一覧のページ）が分かるときだけ「一覧でこの招待を見る」を出す
      const { invitationId, page } = r.problem
      if (isPositiveInt(invitationId) && isPositiveInt(page)) setPending({ invitationId, page })
    } else if (code === 'INVITATION_NOT_CONFIGURED') {
      const list = Array.isArray(r.problem.unavailableReasons)
        ? (r.problem.unavailableReasons as string[])
        : []
      setReasons(list)
    } else if (!shellHandles(r.status, r.problem.code)) setFailure(errorText(t, r))
    emailRef.current?.focus()
  }

  return (
    <Modal
      open
      onClose={() => !busy && onClose()}
      title={t('invitation.dialog.title')}
      closeOnBackdropClick={false}
      initialFocusRef={emailRef}
      closeLabel={t('common.close')}
    >
      <form noValidate onSubmit={submit} className="ms-form">
        {failure && (
          <div role="alert">
            <Alert variant="danger">{failure}</Alert>
          </div>
        )}
        {reasons && <Unavailable reasons={reasons} />}
        <FormField label={t('invitation.dialog.email')} error={error ?? undefined}>
          <TextInput
            ref={emailRef}
            type="email"
            value={email}
            onChange={setEmail}
            autoComplete="off"
            readOnly={busy}
          />
        </FormField>
        {pending && (
          <p>
            <Button
              type="button"
              size="sm"
              variant="secondary"
              onClick={() => onShowRow(pending.invitationId, pending.page)}
            >
              {t('invitation.dialog.showRow')}
            </Button>
          </p>
        )}
        <RadioGroup
          name="invite-language"
          legend={t('invitation.dialog.language')}
          value={language}
          disabled={busy}
          options={LANGUAGES.map((l) => ({ value: l, label: LANGUAGE_NAMES[l], lang: l }))}
          onChange={(v) => setLanguage(v as Language)}
        />
        <p className="ms-help">{t('invitation.dialog.languageHelp')}</p>
        <div className="ms-actions">
          <Button type="button" variant="secondary" onClick={() => !busy && onClose()}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" variant="primary" loading={busy} aria-disabled={busy}>
            {busy ? t('invitation.dialog.sending') : t('invitation.invite')}
          </Button>
        </div>
      </form>
    </Modal>
  )
}
