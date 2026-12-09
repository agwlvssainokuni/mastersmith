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

import { Alert, Button, FormField, TextInput } from 'make-you-chic-ui'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { LANGUAGES, LANGUAGE_NAMES } from '../../app/i18n/types'
import { takeLoginHandoff } from '../../app/session/loginHandoff'
import { useAppState } from '../../app/session/AppStateContext'
import { login } from '../../shared/api/apiClient'
import { AppIcon } from '../../shared/ui/AppIcon'

/** ログインの画面（UI-150〜UI-157）。 */
export function LoginPage() {
  const { t, language } = useI18n()
  const { setAnonymousLanguage } = useAppState()
  const navigate = useNavigate()
  const [handoff] = useState(takeLoginHandoff)
  const [email, setEmail] = useState(handoff ?? '')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<{ email?: string; password?: string }>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const emailRef = useRef<HTMLInputElement>(null)
  const passwordRef = useRef<HTMLInputElement>(null)
  useEffect(() => {
    // 受け渡しの値は最初の描画で1回だけ使う
  }, [])

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (busy) return
    const next: typeof errors = {}
    if (email.trim() === '') next.email = t('auth.login.emailRequired')
    if (password === '') next.password = t('auth.login.passwordRequired')
    setErrors(next)
    if (next.email || next.password) {
      ;(next.email ? emailRef : passwordRef).current?.focus()
      return
    }
    setBusy(true)
    setFailure(null)
    const r = await login(email, password)
    setBusy(false)
    if (r.ok) {
      navigate('/', { replace: true })
      return
    }
    setPassword('')
    setFailure(
      r.status === 401 && r.problem.code === 'AUTHENTICATION_FAILED'
        ? t('auth.login.failed')
        : t('auth.login.error'),
    )
  }

  return (
    <div className="ms-standalone">
      <div className="ms-language-switch" role="group" aria-label={t('display.language')}>
        {LANGUAGES.map((lang) => (
          <Button
            key={lang}
            size="sm"
            lang={lang}
            variant={lang === language ? 'primary' : 'secondary'}
            aria-pressed={lang === language}
            onClick={() => setAnonymousLanguage(lang)}
          >
            {LANGUAGE_NAMES[lang]}
          </Button>
        ))}
      </div>
      <div className="ms-login">
        <div className="ms-login-brand">
          <AppIcon size={48} />
          <div className="ms-app-name">{t('app.name')}</div>
        </div>
        <h1>{t('auth.login.heading')}</h1>
        {handoff && !failure && <Alert variant="success">{t('auth.login.registered')}</Alert>}
        {failure && (
          <div role="alert">
            <Alert variant="danger">{failure}</Alert>
          </div>
        )}
        <form noValidate onSubmit={submit} className="ms-form">
          <FormField label={t('auth.login.email')} error={errors.email}>
            <TextInput
              ref={emailRef}
              type="email"
              autoComplete="username"
              value={email}
              onChange={setEmail}
            />
          </FormField>
          <FormField label={t('auth.login.password')} error={errors.password}>
            <TextInput
              ref={passwordRef}
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={setPassword}
            />
          </FormField>
          <Button type="submit" variant="primary" disabled={busy}>
            {t('auth.login.submit')}
          </Button>
        </form>
      </div>
    </div>
  )
}
