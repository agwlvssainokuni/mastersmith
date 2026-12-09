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

import { Alert, Button, FormField, TextInput, useToast } from 'make-you-chic-ui'
import { useRef, useState, type FormEvent } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { api } from '../../shared/api/apiClient'
import { confirmationError, passwordError } from '../../shared/validation/userInput'

/** サーバーの項目ごとの誤り（USR-008・USR-048 の理由）から文言の鍵への写し。 */
const serverReasonKeys: Record<string, Record<string, string>> = {
  currentPassword: { REQUIRED: 'preferences.password.error.current.required' },
  newPassword: {
    REQUIRED: 'preferences.password.error.new.required',
    TOO_SHORT: 'preferences.password.error.new.tooShort',
    TOO_LONG: 'preferences.password.error.new.tooLong',
  },
  newPasswordConfirmation: {
    REQUIRED: 'preferences.password.error.confirmation.required',
    MISMATCH: 'preferences.password.error.confirmation.mismatch',
  },
}

/** パスワードの変更（UI-210〜UI-212）。値はメモリだけに持つ。 */
export function PasswordPage() {
  const { t } = useI18n()
  const toast = useToast()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const refs = {
    currentPassword: useRef<HTMLInputElement>(null),
    newPassword: useRef<HTMLInputElement>(null),
    newPasswordConfirmation: useRef<HTMLInputElement>(null),
  }
  const order = ['currentPassword', 'newPassword', 'newPasswordConfirmation'] as const

  const show = (found: Record<string, string>) => {
    setErrors(found)
    const first = order.find((k) => found[k])
    if (first) refs[first].current?.focus()
  }

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (busy) return
    const found: Record<string, string> = {}
    if (current === '') found.currentPassword = t('preferences.password.error.current.required')
    const pw = passwordError(next)
    if (pw) found.newPassword = t(`preferences.password.error.new.${pw}`)
    const cf = confirmationError(next, confirmation)
    if (cf) found.newPasswordConfirmation = t(`preferences.password.error.confirmation.${cf}`)
    setFailure(null)
    if (Object.keys(found).length > 0) {
      show(found)
      return
    }
    setErrors({})
    setBusy(true)
    const r = await api('POST', '/api/me/password', {
      currentPassword: current,
      newPassword: next,
      newPasswordConfirmation: confirmation,
    })
    setBusy(false)
    if (r.ok) {
      setCurrent('')
      setNext('')
      setConfirmation('')
      toast.show({ message: t('preferences.password.changed'), variant: 'success' })
    } else if (r.status === 400 && r.problem.code === 'PASSWORD_CURRENT_MISMATCH') {
      show({ currentPassword: t('preferences.password.currentMismatch') })
    } else if (r.status === 400 && r.problem.code === 'VALIDATION_FAILED') {
      const fieldErrors: Record<string, string> = {}
      for (const fe of r.problem.fieldErrors ?? []) {
        // 知っている理由は項目ごとの文に写し、知らない理由は一般の文にする（ERR-008）
        const key = serverReasonKeys[fe.field]?.[fe.reason]
        fieldErrors[fe.field] = t(key ?? 'preferences.error.field')
      }
      show(fieldErrors)
    } else {
      setFailure(t('preferences.password.failed'))
    }
  }

  return (
    <section className="ms-page">
      <h1>{t('preferences.password.heading')}</h1>
      <form noValidate onSubmit={submit} className="ms-form ms-narrow-form">
        {failure && (
          <div role="alert">
            <Alert variant="danger">{failure}</Alert>
          </div>
        )}
        <FormField label={t('preferences.password.current')} error={errors.currentPassword}>
          <TextInput
            ref={refs.currentPassword}
            type="password"
            autoComplete="current-password"
            value={current}
            onChange={setCurrent}
          />
        </FormField>
        <FormField
          label={t('preferences.password.new')}
          helperText={t('preferences.password.newHelp')}
          error={errors.newPassword}
        >
          <TextInput
            ref={refs.newPassword}
            type="password"
            autoComplete="new-password"
            value={next}
            onChange={setNext}
          />
        </FormField>
        <FormField
          label={t('preferences.password.confirmation')}
          error={errors.newPasswordConfirmation}
        >
          <TextInput
            ref={refs.newPasswordConfirmation}
            type="password"
            autoComplete="new-password"
            value={confirmation}
            onChange={setConfirmation}
          />
        </FormField>
        <div>
          <Button
            type="submit"
            variant="primary"
            loading={busy}
            aria-disabled={busy}
            aria-busy={busy}
          >
            {busy ? t('preferences.password.submitting') : t('preferences.password.submit')}
          </Button>
        </div>
      </form>
    </section>
  )
}
