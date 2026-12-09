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

import { Alert, Button, Card, FormField, TextInput } from 'make-you-chic-ui'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { saveStored, type FontSize, type ThemeSetting } from '../../app/display/displaySettings'
import { useI18n } from '../../app/i18n/I18nContext'
import { isLanguage, type Language } from '../../app/i18n/types'
import { useAppState } from '../../app/session/AppStateContext'
import { giveLoginHandoff } from '../../app/session/loginHandoff'
import { api, logout } from '../../shared/api/apiClient'
import { AppLink } from '../../shared/ui/AppLink'
import { DisplayRadios } from '../../shared/ui/DisplayRadios'
import {
  confirmationError,
  displayNameError,
  passwordError,
} from '../../shared/validation/userInput'

type State = 'loggedIn' | 'loggingOut' | 'checking' | 'loadFailed' | 'invalid' | 'form'

function tokenFromHash(hash: string): string | null {
  const fragment = hash.startsWith('#') ? hash.substring(1) : hash
  for (const pair of fragment.split('&')) {
    const eq = pair.indexOf('=')
    if (eq < 0 || pair.substring(0, eq) !== 'token') continue
    try {
      const value = decodeURIComponent(pair.substring(eq + 1))
      return value === '' ? null : value
    } catch {
      return null
    }
  }
  return null
}

/** 登録（招待から。UI-170〜UI-177）。トークンは画面のメモリだけに持つ。 */
export function RegistrationPage() {
  const { t } = useI18n()
  const { auth, setPreview, reloadStoredSettings } = useAppState()
  const location = useLocation()
  const navigate = useNavigate()
  const [token] = useState(() => tokenFromHash(location.hash))
  const [state, setState] = useState<State>(() =>
    auth.status === 'loggedIn' ? 'loggedIn' : 'checking',
  )
  const [email, setEmail] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [display, setDisplay] = useState<{
    language: Language
    theme: ThemeSetting
    fontSize: FontSize
  }>({
    language: 'ja',
    theme: 'system',
    fontSize: 'md',
  })
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const refs = {
    displayName: useRef<HTMLInputElement>(null),
    password: useRef<HTMLInputElement>(null),
    confirmation: useRef<HTMLInputElement>(null),
  }

  // フラグメントを消す（同じパスへの置き換え）
  useEffect(() => {
    if (location.hash) navigate(location.pathname + location.search, { replace: true })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])
  useEffect(() => () => setPreview(null), [setPreview])
  useEffect(() => {
    if (state === 'loggingOut' && auth.status === 'loggedOut') setState('checking')
  }, [auth.status, state])

  useEffect(() => {
    if (state !== 'checking') return
    if (!token) {
      setState('invalid')
      return
    }
    let alive = true
    void api<{ email: string; language: string }>('POST', '/api/registration/verify', {
      token,
    }).then((r) => {
      if (!alive) return
      if (r.ok) {
        const language = isLanguage(r.data.language) ? r.data.language : 'ja'
        setEmail(r.data.email)
        setDisplayName(r.data.email)
        setDisplay({ language, theme: 'system', fontSize: 'md' })
        setPreview({ language, theme: 'system', fontSize: 'md' })
        setState('form')
      } else if (r.status === 404 && r.problem.code === 'REGISTRATION_LINK_INVALID') {
        setState('invalid')
      } else {
        setState('loadFailed')
      }
    })
    return () => {
      alive = false
    }
  }, [state, token, attempt, setPreview])

  const changeDisplay = (next: typeof display) => {
    setDisplay(next)
    setPreview(next)
  }

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (busy) return
    const next: Record<string, string> = {}
    const nameErr = displayNameError(displayName)
    if (nameErr) next.displayName = t(`registration.error.name.${nameErr}`)
    const pwErr = passwordError(password)
    if (pwErr) next.password = t(`registration.error.password.${pwErr}`)
    const cfErr = confirmationError(password, confirmation)
    if (cfErr) next.confirmation = t(`registration.error.confirmation.${cfErr}`)
    setErrors(next)
    const first = (['displayName', 'password', 'confirmation'] as const).find((k) => next[k])
    if (first) {
      refs[first].current?.focus()
      return
    }
    setBusy(true)
    setFailure(null)
    const r = await api('POST', '/api/registration/complete', {
      token,
      displayName,
      password,
      passwordConfirmation: confirmation,
      language: display.language,
      theme: display.theme,
      fontSize: display.fontSize,
    })
    setBusy(false)
    if (r.ok) {
      saveStored(display)
      // ログインの画面を保存した値（招待の言語など）で描くため、ログイン前の値を読み直す
      reloadStoredSettings()
      giveLoginHandoff(email)
      navigate('/login', { replace: true })
    } else if (r.status === 404 && r.problem.code === 'REGISTRATION_LINK_INVALID') {
      setPassword('')
      setConfirmation('')
      setState('invalid')
    } else if (r.status === 400 && r.problem.code === 'VALIDATION_FAILED') {
      setFailure(t('registration.validationFailed'))
    } else {
      setFailure(t('registration.failed'))
    }
  }

  let body: React.ReactNode
  switch (state) {
    case 'loggedIn':
    case 'loggingOut':
      body = (
        <>
          <Alert variant="info">{t('registration.loggedIn')}</Alert>
          <div className="ms-actions">
            <Button variant="secondary" onClick={() => navigate('/')}>
              {t('registration.backHome')}
            </Button>
            <Button
              variant="primary"
              loading={state === 'loggingOut'}
              aria-disabled={state === 'loggingOut'}
              onClick={() => {
                if (state === 'loggingOut') return
                setState('loggingOut')
                void logout()
              }}
            >
              {state === 'loggingOut'
                ? t('registration.loggingOut')
                : t('registration.logoutContinue')}
            </Button>
          </div>
        </>
      )
      break
    case 'checking':
      body = <p role="status">{t('registration.checking')}</p>
      break
    case 'loadFailed':
      body = (
        <div role="alert">
          <Alert
            variant="danger"
            action={{
              label: t('registration.reload'),
              onClick: () => {
                setState('checking')
                setAttempt((n) => n + 1)
              },
            }}
          >
            {t('registration.loadFailed')}
          </Alert>
        </div>
      )
      break
    case 'invalid':
      body = (
        <>
          <Alert variant="warning">{t('registration.invalidLink')}</Alert>
          <p>
            <AppLink href="/login">{t('registration.toLogin')}</AppLink>
          </p>
        </>
      )
      break
    case 'form':
      body = (
        <form noValidate onSubmit={submit} className="ms-form">
          {failure && (
            <div role="alert">
              <Alert variant="danger">{failure}</Alert>
            </div>
          )}
          <FormField label={t('registration.email')}>
            <TextInput value={email} readOnly autoComplete="username" />
          </FormField>
          <FormField
            label={t('registration.displayName')}
            helperText={t('registration.displayNameHelp')}
            error={errors.displayName}
          >
            <TextInput
              ref={refs.displayName}
              value={displayName}
              onChange={setDisplayName}
              readOnly={busy}
              autoComplete="name"
            />
          </FormField>
          <FormField
            label={t('registration.password')}
            helperText={t('registration.passwordHelp')}
            error={errors.password}
          >
            <TextInput
              ref={refs.password}
              type="password"
              autoComplete="new-password"
              value={password}
              onChange={setPassword}
              readOnly={busy}
            />
          </FormField>
          <FormField label={t('registration.confirmation')} error={errors.confirmation}>
            <TextInput
              ref={refs.confirmation}
              type="password"
              autoComplete="new-password"
              value={confirmation}
              onChange={setConfirmation}
              readOnly={busy}
            />
          </FormField>
          <h2>{t('registration.displaySettings')}</h2>
          <DisplayRadios
            idPrefix="registration"
            labels={{
              language: t('registration.language'),
              theme: t('registration.theme'),
              fontSize: t('registration.fontSize'),
            }}
            value={display}
            onChange={changeDisplay}
            disabled={busy}
          />
          <Button
            type="submit"
            variant="primary"
            loading={busy}
            aria-disabled={busy}
            aria-busy={busy}
          >
            {busy ? t('registration.submitting') : t('registration.submit')}
          </Button>
        </form>
      )
      break
  }
  return (
    <div className="ms-standalone">
      <Card className="ms-register">
        <div className="ms-app-name">{t('app.name')}</div>
        <h1>{t('registration.heading')}</h1>
        {body}
      </Card>
    </div>
  )
}
