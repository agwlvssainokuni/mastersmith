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

import { Alert, Button, Modal } from 'make-you-chic-ui'
import { useRef, useState } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { failureMessage, failureOf, isNotSaved } from './ErrorView'
import { call, type Definition, type Key } from './tablesApi'
import { useForbiddenReload } from './useTablePage'

export type DeleteOutcome = 'deleted' | 'forbidden' | 'definitionChanged' | 'checkList'

interface Props {
  open: boolean
  def: Definition
  tableName: string
  label: string
  rowKey: Key
  onClose: () => void
  onOutcome: (outcome: DeleteOutcome) => void
  /** 送信の最中かどうか（一覧の行の「（処理中）」に使う）。 */
  onBusyChange?: (busy: boolean) => void
}

/** 削除の確かめ（UI-460）。 */
export function DeleteDialog({
  open,
  def,
  tableName,
  label,
  rowKey,
  onClose,
  onOutcome,
  onBusyChange,
}: Props) {
  const { t } = useI18n()
  const onForbidden = useForbiddenReload()
  const cancelRef = useRef<HTMLButtonElement>(null)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [unknown, setUnknown] = useState(false)
  const [resendConfirm, setResendConfirm] = useState(false)

  const close = () => {
    if (busy) return
    setMessage(null)
    setUnknown(false)
    setResendConfirm(false)
    onClose()
  }

  const send = async () => {
    if (busy) return
    if (unknown && !resendConfirm) {
      setResendConfirm(true)
      return
    }
    setBusy(true)
    onBusyChange?.(true)
    setMessage(null)
    const r = await call('POST', '/api/tables/rows/delete', {
      schema: def.schema,
      table: def.table,
      definitionId: def.definitionId,
      key: rowKey,
    })
    setBusy(false)
    onBusyChange?.(false)
    setResendConfirm(false)
    // 削除した: 200 で JSON の本文（UI-460）
    if (r.ok && r.status === 200 && r.data !== null && typeof r.data === 'object') {
      setUnknown(false)
      onOutcome('deleted')
      return
    }
    const f = failureOf(r)
    // 期待と違う 2xx・通信の失敗・表に無い組は「分からない」
    if (r.ok || !isNotSaved(f)) {
      setUnknown(true)
      setMessage(t('tables.delete.unknown'))
      return
    }
    setUnknown(false)
    if (f.status === 403) {
      onForbidden(403)
      onOutcome('forbidden')
      return
    }
    switch (f.code) {
      case 'BUSINESS_DEFINITION_CHANGED':
        onOutcome('definitionChanged')
        return
      case 'BUSINESS_SAVE_REJECTED':
        setMessage(t('tables.delete.rejected'))
        return
      case 'BUSINESS_TARGET_DB_UNAVAILABLE':
        setMessage(t('tables.delete.unavailable'))
        return
      case 'BUSINESS_WRITE_NOT_CONFIGURED':
        setMessage(t('tables.form.writeNotConfigured'))
        return
      default:
        setMessage(t(failureMessage(f)))
    }
  }

  return (
    <Modal
      open={open}
      onClose={close}
      title={t('tables.delete.title', { table: tableName, label })}
      role="alertdialog"
      closeOnBackdropClick={false}
      initialFocusRef={cancelRef}
      closeLabel={t('common.close')}
    >
      <p>{resendConfirm ? t('tables.delete.resend') : t('tables.delete.body')}</p>
      {message && (
        <div role="alert">
          <Alert variant="danger">
            {message}
            {unknown && (
              <>
                {' '}
                <Button size="sm" variant="secondary" onClick={() => onOutcome('checkList')}>
                  {t('tables.delete.checkList')}
                </Button>
              </>
            )}
          </Alert>
        </div>
      )}
      <div className="ms-actions">
        <Button
          variant="danger"
          loading={busy}
          aria-disabled={busy}
          aria-busy={busy}
          onClick={() => void send()}
        >
          {busy ? t('tables.delete.deleting') : t('tables.delete.submit')}
        </Button>
        <Button ref={cancelRef} variant="secondary" onClick={close}>
          {t('common.cancel')}
        </Button>
      </div>
    </Modal>
  )
}
