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

import { Alert, Button, FormField, Select, TextInput, useToast } from 'make-you-chic-ui'
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import {
  isFontSize,
  isTheme,
  type FontSize,
  type ThemeSetting,
} from '../../app/display/displaySettings'
import { translate, useI18n } from '../../app/i18n/I18nContext'
import { isLanguage, type Language } from '../../app/i18n/types'
import { useAppState } from '../../app/session/AppStateContext'
import { isValidZone, useDisplayTimeZone } from '../../app/time/DisplayTimeZone'
import { api } from '../../shared/api/apiClient'
import { DisplayRadios } from '../../shared/ui/DisplayRadios'
import { displayNameError } from '../../shared/validation/userInput'
import { zoneOptions } from './timeZones'

interface Prefs {
  displayName: string
  language: Language
  theme: ThemeSetting
  fontSize: FontSize
  displayTimeZone: string | null
}

function toPrefs(raw: Record<string, unknown>): Prefs {
  return {
    displayName: String(raw.displayName ?? ''),
    language: isLanguage(raw.language) ? raw.language : 'ja',
    theme: isTheme(raw.theme) ? raw.theme : 'system',
    fontSize: isFontSize(raw.fontSize) ? raw.fontSize : 'md',
    displayTimeZone:
      typeof raw.displayTimeZone === 'string' && raw.displayTimeZone !== ''
        ? raw.displayTimeZone
        : null,
  }
}

/** プリファレンス（UI-200〜UI-205）。 */
export function PreferencesPage() {
  const { t } = useI18n()
  const { updateUser, setPreview } = useAppState()
  const timeZone = useDisplayTimeZone()
  const toast = useToast()
  const [status, setStatus] = useState<'loading' | 'failed' | 'ready'>('loading')
  const [saved, setSaved] = useState<Prefs | null>(null)
  const [form, setForm] = useState<Prefs | null>(null)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [options] = useState(() => zoneOptions(null))
  const mounted = useRef(true)
  const nameRef = useRef<HTMLInputElement>(null)

  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
      setPreview(null)
    }
  }, [setPreview])

  useEffect(() => {
    let alive = true
    setStatus('loading')
    void api<Record<string, unknown>>('GET', '/api/me/preferences').then((r) => {
      if (!alive) return
      if (!r.ok) {
        setStatus('failed')
        return
      }
      const prefs = toPrefs(r.data)
      setSaved(prefs)
      setForm(prefs)
      updateUser({
        displayName: prefs.displayName,
        language: prefs.language,
        theme: prefs.theme,
        fontSize: prefs.fontSize,
      })
      timeZone.apply(prefs.displayTimeZone)
      setStatus('ready')
    })
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [attempt])

  const change = useCallback(
    (next: Prefs) => {
      setForm(next)
      setPreview({ theme: next.theme, fontSize: next.fontSize })
    },
    [setPreview],
  )

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (busy || !form) return
    const nameErr = displayNameError(form.displayName)
    if (nameErr) {
      setErrors({ displayName: t(`preferences.error.name.${nameErr}`) })
      nameRef.current?.focus()
      return
    }
    setErrors({})
    setFailure(null)
    setBusy(true)
    const r = await api<Record<string, unknown>>('PUT', '/api/me/preferences', {
      displayName: form.displayName,
      language: form.language,
      theme: form.theme,
      fontSize: form.fontSize,
      displayTimeZone: form.displayTimeZone,
    })
    setBusy(false)
    if (r.ok) {
      const prefs = r.data && typeof r.data === 'object' ? toPrefs(r.data) : form
      updateUser({
        displayName: prefs.displayName,
        language: prefs.language,
        theme: prefs.theme,
        fontSize: prefs.fontSize,
      })
      timeZone.apply(prefs.displayTimeZone)
      if (!mounted.current) return
      setSaved(prefs)
      setForm(prefs)
      setPreview(null)
      window.setTimeout(
        // 言語を変えて保存したときは、新しい言語で知らせる（この t は保存の前の言語のまま）
        () =>
          toast.show({
            message: translate(prefs.language, 'preferences.saved'),
            variant: 'success',
          }),
        0,
      )
      return
    }
    if (r.status === 400 && r.problem.code === 'VALIDATION_FAILED') {
      const next: Record<string, string> = {}
      for (const fe of r.problem.fieldErrors ?? []) {
        if (fe.field === 'displayName') {
          next.displayName =
            fe.reason === 'TOO_LONG'
              ? t('preferences.error.name.tooLong')
              : fe.reason === 'REQUIRED'
                ? t('preferences.error.name.required')
                : t('preferences.error.name.invalidChar')
        } else if (fe.field === 'displayTimeZone') {
          next.displayTimeZone = t('preferences.error.timeZone')
        } else {
          next[fe.field] = t('preferences.error.choice')
        }
      }
      setErrors(next)
      setFailure(t('preferences.validationFailed'))
    } else {
      setFailure(t('preferences.saveFailed'))
    }
  }

  if (status === 'loading' && !form) {
    return (
      <section className="ms-page">
        <h1>{t('preferences.heading')}</h1>
        <p role="status">{t('preferences.loading')}</p>
      </section>
    )
  }
  if (status === 'failed' || !form || !saved) {
    return (
      <section className="ms-page">
        <h1>{t('preferences.heading')}</h1>
        <div role="alert">
          <Alert
            variant="danger"
            action={{ label: t('preferences.reload'), onClick: () => setAttempt((n) => n + 1) }}
          >
            {t('preferences.loadFailed')}
          </Alert>
        </div>
      </section>
    )
  }
  const storedUnusable = form.displayTimeZone !== null && !isValidZone(form.displayTimeZone)
  const zoneSelectOptions = [
    { value: '', label: t('preferences.timeZoneBrowser') },
    ...(form.displayTimeZone &&
    !storedUnusable &&
    !options.some((o) => o.value === form.displayTimeZone)
      ? zoneOptions(form.displayTimeZone).filter((o) => o.value === form.displayTimeZone)
      : []),
    ...options,
  ]
  return (
    <section className="ms-page">
      <h1>{t('preferences.heading')}</h1>
      <form noValidate onSubmit={submit} className="ms-form ms-narrow-form">
        {failure && (
          <div role="alert">
            <Alert variant="danger">{failure}</Alert>
          </div>
        )}
        <FormField label={t('preferences.displayName')} error={errors.displayName}>
          <TextInput
            ref={nameRef}
            value={form.displayName}
            readOnly={busy}
            autoComplete="name"
            onChange={(v) => setForm({ ...form, displayName: v })}
          />
        </FormField>
        <DisplayRadios
          idPrefix="preferences"
          labels={{
            language: t('preferences.language'),
            theme: t('preferences.theme'),
            fontSize: t('preferences.fontSize'),
          }}
          languageHelp={t('preferences.languageHelp')}
          themeHelp={t('preferences.previewHelp')}
          value={form}
          disabled={busy}
          errors={{ language: errors.language, theme: errors.theme, fontSize: errors.fontSize }}
          onChange={(v) => change({ ...form, ...v })}
        />
        {storedUnusable && <Alert variant="warning">{t('preferences.timeZoneUnusable')}</Alert>}
        <FormField
          label={t('preferences.timeZone')}
          helperText={t('preferences.timeZoneHelp')}
          error={errors.displayTimeZone}
        >
          <Select
            options={zoneSelectOptions}
            value={storedUnusable ? '' : (form.displayTimeZone ?? '')}
            disabled={busy}
            onChange={(v) =>
              setForm({
                ...form,
                displayTimeZone: v === '' ? (storedUnusable ? form.displayTimeZone : null) : v,
              })
            }
          />
        </FormField>
        <div className="ms-actions">
          <Button
            type="button"
            variant="secondary"
            disabled={busy}
            onClick={() => {
              setForm(saved)
              setErrors({})
              setPreview(null)
            }}
          >
            {t('preferences.revert')}
          </Button>
          <Button
            type="submit"
            variant="primary"
            loading={busy}
            aria-disabled={busy}
            aria-busy={busy}
          >
            {busy ? t('preferences.saving') : t('preferences.save')}
          </Button>
        </div>
      </form>
    </section>
  )
}
