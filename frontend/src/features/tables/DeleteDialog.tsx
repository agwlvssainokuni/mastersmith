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
import { failureMessage, failureOf } from './ErrorView'
import { call, type Definition, type Key } from './tablesApi'

export type DeleteOutcome = 'deleted' | 'forbidden' | 'definitionChanged' | 'checkList'

interface Props {
  open: boolean
  def: Definition
  tableName: string
  label: string
  rowKey: Key
  onClose: () => void
  onOutcome: (outcome: DeleteOutcome) => void
}

/** 削除の確かめ（UI-460）。 */
export function DeleteDialog({ open, def, tableName, label, rowKey, onClose, onOutcome }: Props) {
  const { t } = useI18n()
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
    setMessage(null)
    const r = await call('POST', '/api/tables/rows/delete', {
      schema: def.schema,
      table: def.table,
      definitionId: def.definitionId,
      key: rowKey,
    })
    setBusy(false)
    setResendConfirm(false)
    if (r.ok) {
      setUnknown(false)
      onOutcome('deleted')
      return
    }
    const f = failureOf(r)
    if (f.status === 403) {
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
      default:
        break
    }
    const known = !f.networkError && f.status !== 503 && f.status < 500
    if (!known) {
      setUnknown(true)
      setMessage(t('tables.delete.unknown'))
      return
    }
    setMessage(t(failureMessage(f)))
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
