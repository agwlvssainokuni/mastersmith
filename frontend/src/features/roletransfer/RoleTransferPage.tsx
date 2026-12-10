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
import { ConfirmDialog, Mark, NoticeBar, useSlow, type Notice } from '../../shared/admin/adminParts'
import { dispositionName, saveBlob } from '../../shared/admin/download'
import { api, apiResponse, problemCode, shellHandles } from '../../shared/api/apiClient'

const LIMIT = 5_242_880

interface Values {
  main: string | null
  create: boolean | null
  delete: boolean | null
}

interface Change {
  target: { schemaName: string; tableName: string | null; columnName: string | null }
  before: Values | null
  after: Values | null
  reason: string
  inCurrentDsl: boolean
}

interface TransferRole {
  name: string
  roleId: number | null
  action: string
  added: number
  changed: number
  cleared: number
  notInDsl: number
  changes: Change[]
}

interface Check {
  fingerprint: string
  roles: TransferRole[]
  untouchedRoles: string[]
}

interface TransferError {
  reason: string
  line: number | null
  column: number | null
  path: string | null
}

/** 権限の受け渡し（UI-700〜UI-706）。読んだ本文と指紋は画面のメモリだけに持つ。 */
export function RoleTransferPage() {
  const { t } = useI18n()
  const [notice, setNotice] = useState<Notice>(null)
  const [exporting, setExporting] = useState(false)
  const [file, setFile] = useState<File | null>(null)
  const [fileError, setFileError] = useState<string | null>(null)
  const [body, setBody] = useState<string | null>(null)
  const [check, setCheck] = useState<Check | null>(null)
  const [errors, setErrors] = useState<TransferError[] | null>(null)
  const [checking, setChecking] = useState(false)
  const [applying, setApplying] = useState(false)
  const [confirm, setConfirm] = useState(false)
  const checkSlow = useSlow(checking)
  const applySlow = useSlow(applying)
  const fileRef = useRef<HTMLInputElement>(null)
  const errorsRef = useRef<HTMLDivElement>(null)
  const applyRef = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (errors) errorsRef.current?.focus()
  }, [errors])

  const exportFile = async () => {
    if (exporting) return
    setExporting(true)
    const response = await apiResponse('GET', '/api/admin/role-transfer/export')
    setExporting(false)
    if (!response || !response.ok) {
      const code = response ? await problemCode(response) : undefined
      if (!response || !shellHandles(response.status, code))
        setNotice({ variant: 'danger', text: t('roletransfer.failed') })
      return
    }
    const { plain } = dispositionName(response.headers.get('Content-Disposition'))
    const name = plain && /^[A-Za-z0-9._-]+\.(yaml|yml)$/.test(plain) ? plain : 'roles.yaml'
    saveBlob(await response.blob(), name)
    if (response.headers.get('X-Role-Transfer-Exceeds-Import-Limit') === 'true') {
      setNotice({ variant: 'warning', text: t('roletransfer.exportTooLarge') })
    }
  }

  const choose = (f: File | null) => {
    setFile(f)
    setBody(null)
    setCheck(null)
    setErrors(null)
    setFileError(f && f.size > LIMIT ? t('roletransfer.tooLarge') : null)
  }

  const handleFailure = (
    status: number,
    code: string | undefined,
    problem: Record<string, unknown>,
  ) => {
    if (status === 400 && code === 'ROLE_TRANSFER_INVALID') {
      setCheck(null)
      setErrors(Array.isArray(problem.errors) ? (problem.errors as TransferError[]) : [])
      return
    }
    if (status === 413) {
      setNotice({ variant: 'danger', text: t('roletransfer.tooLarge') })
      return
    }
    const key =
      code === 'ROLE_TRANSFER_STALE'
        ? 'roletransfer.stale409'
        : code === 'DSL_NOT_APPLIED'
          ? 'roletransfer.dslNotApplied'
          : code === 'ROLE_NO_CHANGE'
            ? 'roletransfer.noChange'
            : code === 'ROLE_BUSY'
              ? 'roletransfer.busy'
              : 'roletransfer.failed'
    if (code === 'ROLE_TRANSFER_STALE') setCheck(null)
    if (!shellHandles(status, code))
      setNotice({ variant: code === 'ROLE_NO_CHANGE' ? 'info' : 'warning', text: t(key) })
  }

  const doCheck = async () => {
    if (!file || fileError || checking) return
    setChecking(true)
    setNotice(null)
    setErrors(null)
    const text = await file.text()
    const r = await api<Check>('POST', '/api/admin/role-transfer/check', text, {
      'Content-Type': 'application/yaml',
    })
    setChecking(false)
    if (r.ok) {
      setBody(text)
      setCheck(r.data)
    } else {
      handleFailure(r.status, r.problem.code, r.problem)
    }
  }

  const apply = async () => {
    if (!check || body === null) return
    setApplying(true)
    const r = await api<{ created: number; replaced: number }>(
      'POST',
      '/api/admin/role-transfer/apply',
      body,
      { 'Content-Type': 'application/yaml', 'X-Role-Transfer-Fingerprint': check.fingerprint },
    )
    setApplying(false)
    setConfirm(false)
    if (r.ok) {
      setNotice({
        variant: 'success',
        text: t('roletransfer.applied', { created: r.data.created, replaced: r.data.replaced }),
      })
      setBody(null)
      setCheck(null)
      setFile(null)
      if (fileRef.current) fileRef.current.value = ''
    } else {
      handleFailure(r.status, r.problem.code, r.problem)
    }
  }

  const totalCleared = check?.roles.reduce((n, r) => n + r.cleared, 0) ?? 0
  return (
    <section className="ms-page">
      <h1>{t('roletransfer.heading')}</h1>
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      <h2>{t('roletransfer.exportHeading')}</h2>
      <p>{t('roletransfer.exportBody')}</p>
      <div>
        <Button
          variant="secondary"
          loading={exporting}
          aria-disabled={exporting}
          onClick={() => void exportFile()}
        >
          {t('roletransfer.export')}
        </Button>
      </div>
      <h2>{t('roletransfer.importHeading')}</h2>
      <p>{t('roletransfer.importBody')}</p>
      <label className="ms-file">
        <span className="ms-file-label">{t('roletransfer.chooseFile')}</span>
        <input
          ref={fileRef}
          type="file"
          accept=".yaml,.yml"
          onChange={(e) => choose(e.target.files?.[0] ?? null)}
        />
      </label>
      <p>
        {file
          ? t('roletransfer.chosen', { name: file.name, size: file.size })
          : t('roletransfer.noFile')}
      </p>
      {fileError && (
        <p className="ms-error" role="alert">
          {fileError}
        </p>
      )}
      <div>
        <Button
          variant="primary"
          loading={checking}
          aria-disabled={!file || Boolean(fileError) || checking}
          onClick={() => void doCheck()}
        >
          {checking ? t('roletransfer.checking') : t('roletransfer.check')}
        </Button>
      </div>
      {checkSlow && (
        <p role="status" className="ms-help">
          {t('roletransfer.checkSlow')}
        </p>
      )}
      {errors && (
        <div>
          <div ref={errorsRef} tabIndex={-1} role="alert">
            <Alert variant="warning">{t('roletransfer.invalid', { n: errors.length })}</Alert>
          </div>
          <div
            className="ms-scroll"
            role="region"
            tabIndex={0}
            aria-label={t('roletransfer.invalid', { n: errors.length })}
          >
            <table className="ms-simple-table">
              <thead>
                <tr>
                  {['line', 'column', 'path', 'kind'].map((c) => (
                    <th key={c} scope="col">
                      {t(`roletransfer.col.${c}`)}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {errors.map((e, i) => {
                  const key = `roletransfer.err.${e.reason}`
                  const text = t(key)
                  return (
                    <tr key={i}>
                      <td>
                        <Mark>{e.line ?? null}</Mark>
                      </td>
                      <td>
                        <Mark>{e.column ?? null}</Mark>
                      </td>
                      <td>
                        <Mark>{e.path || null}</Mark>
                      </td>
                      <td>{text === key ? t('roletransfer.err.unknown') : text}</td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
      {check && (
        <>
          <h3>{t('roletransfer.resultHeading')}</h3>
          <div
            className="ms-scroll"
            role="region"
            tabIndex={0}
            aria-label={t('roletransfer.tableName')}
          >
            <table className="ms-simple-table">
              <caption className="ms-visually-hidden">{t('roletransfer.tableName')}</caption>
              <thead>
                <tr>
                  {['role', 'action', 'added', 'changed', 'cleared', 'notInDsl'].map((c) => (
                    <th key={c} scope="col">
                      {t(`roletransfer.col.${c}`)}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {check.roles.map((role, i) => (
                  <RoleRow key={i} role={role} index={i} />
                ))}
              </tbody>
            </table>
          </div>
          <p>{t('roletransfer.clearedNote', { n: totalCleared })}</p>
          {check.untouchedRoles.length > 0 && (
            <p>{t('roletransfer.untouched', { names: check.untouchedRoles.join('、') })}</p>
          )}
          <div>
            <Button ref={applyRef} variant="primary" onClick={() => setConfirm(true)}>
              {t('roletransfer.apply')}
            </Button>
          </div>
        </>
      )}
      {confirm && check && (
        <ConfirmDialog
          open
          title={t('roletransfer.applyTitle')}
          confirmLabel={t('roletransfer.apply')}
          busy={applying}
          onCancel={() => {
            setConfirm(false)
            window.setTimeout(() => applyRef.current?.focus(), 0)
          }}
          onConfirm={() => void apply()}
        >
          <p>{t('roletransfer.applyBody', { n: check.roles.length, cleared: totalCleared })}</p>
          {applySlow && (
            <p role="status" className="ms-help">
              {t('roletransfer.applySlow')}
            </p>
          )}
        </ConfirmDialog>
      )}
    </section>
  )
}

function RoleRow({ role, index }: { role: TransferRole; index: number }) {
  const { t } = useI18n()
  const [open, setOpen] = useState(false)
  const [page, setPage] = useState(0)
  const id = `transfer-role-${index}`
  const values = (v: Values | null) => {
    if (!v) return t('roletransfer.unset')
    const aux = (b: boolean | null) =>
      b === null ? t('roletransfer.unset') : b ? t('roletransfer.allow') : t('roletransfer.deny')
    return t('roletransfer.values', {
      main: v.main ?? t('roletransfer.unset'),
      create: aux(v.create),
      delete: aux(v.delete),
    })
  }
  const shown = role.changes.slice(page * 100, page * 100 + 100)
  return (
    <>
      <tr>
        <td>
          <button
            type="button"
            className="ms-search-toggle"
            aria-expanded={open}
            aria-controls={id}
            aria-label={
              open
                ? t('roletransfer.close', { role: role.name })
                : t('roletransfer.open', { role: role.name })
            }
            onClick={() => setOpen(!open)}
          >
            {open ? '▾' : '▸'}
          </button>{' '}
          {role.name}
        </td>
        <td>{t(`roletransfer.action.${role.action}`)}</td>
        <td>{role.added}</td>
        <td>{role.changed}</td>
        <td>{role.cleared}</td>
        <td>{role.notInDsl}</td>
      </tr>
      <tr id={id} hidden={!open}>
        <td colSpan={6}>
          {role.changes.length === 0 ? (
            <p>{t('roletransfer.noChanges')}</p>
          ) : (
            <>
              <table className="ms-simple-table">
                <thead>
                  <tr>
                    {['target', 'before', 'after', 'reason'].map((c) => (
                      <th key={c} scope="col">
                        {t(`roletransfer.col.${c}`)}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {shown.map((c, i) => (
                    <tr key={i}>
                      <td>
                        {[c.target.schemaName, c.target.tableName, c.target.columnName]
                          .filter(Boolean)
                          .join('.')}
                        {!c.inCurrentDsl && (
                          <span className="ms-help"> {t('roletransfer.stale')}</span>
                        )}
                      </td>
                      <td>{values(c.before)}</td>
                      <td>{values(c.after)}</td>
                      <td>{t(`roletransfer.reason.${c.reason}`)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <p>
                {t('roletransfer.range', {
                  from: page * 100 + 1,
                  to: page * 100 + shown.length,
                  total: role.changes.length,
                })}
              </p>
              {role.changes.length > 100 && (
                <div className="ms-pager">
                  <Button
                    size="sm"
                    variant="secondary"
                    aria-disabled={page === 0}
                    onClick={() => page > 0 && setPage(page - 1)}
                  >
                    {t('table.previousPage')}
                  </Button>
                  <Button
                    size="sm"
                    variant="secondary"
                    aria-disabled={(page + 1) * 100 >= role.changes.length}
                    onClick={() => (page + 1) * 100 < role.changes.length && setPage(page + 1)}
                  >
                    {t('table.nextPage')}
                  </Button>
                </div>
              )}
            </>
          )}
        </td>
      </tr>
    </>
  )
}
