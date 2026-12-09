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
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { useTheme } from 'make-you-chic-ui'
import {
  anonymousSettings,
  isFontSize,
  isTheme,
  resolveTheme,
  saveStored,
  type DisplaySettings,
  type FontSize,
  type ThemeSetting,
} from '../display/displaySettings'
import { I18nProvider } from '../i18n/I18nContext'
import { clearExpanded } from '../shell/navigation'
import { isLanguage, type Language } from '../i18n/types'
import {
  setLanguageProvider,
  subscribe,
  type Session,
  type SessionUser,
} from '../../shared/api/apiClient'

export type AuthState = { status: 'loggedIn'; user: SessionUser } | { status: 'loggedOut' }

export interface Preview {
  language?: Language
  theme?: ThemeSetting
  fontSize?: FontSize
}

interface AppStateValue {
  auth: AuthState
  /** ログイン⇄未ログインが変わるたびに増える（覚えた記憶を捨てる合図。AUTH-131）。 */
  authEpoch: number
  /** 作業ロールが切り替わるたびに増える（作業ロールに結び付く画面の読み直しの合図）。 */
  workRoleEpoch: number
  bumpWorkRole: () => void
  settings: DisplaySettings
  /** ログイン前の言語の切り替え（ブラウザの言語の値だけを書き換える）。 */
  setAnonymousLanguage: (language: Language) => void
  /** ブラウザの保存の値を読み直してログイン前の値に当てる（登録の完了の後など。UI-061・UI-062）。 */
  reloadStoredSettings: () => void
  /** 保存の成功などで利用者の値を書き換える。 */
  updateUser: (user: Partial<SessionUser>) => void
  setPreview: (preview: Preview | null) => void
}

const AppStateContext = createContext<AppStateValue | null>(null)

function userSettings(user: SessionUser, fallback: DisplaySettings): DisplaySettings {
  return {
    language: isLanguage(user.language) ? user.language : fallback.language,
    theme: isTheme(user.theme) ? user.theme : fallback.theme,
    fontSize: isFontSize(user.fontSize) ? user.fontSize : fallback.fontSize,
  }
}

function saveUserSettings(user: SessionUser) {
  const s = userSettings(user, anonymousSettings())
  saveStored(s)
}

export function AppStateProvider({
  initialSession,
  children,
}: {
  initialSession: Session | null
  children: ReactNode
}) {
  const [auth, setAuth] = useState<AuthState>(
    initialSession ? { status: 'loggedIn', user: initialSession.user } : { status: 'loggedOut' },
  )
  const [authEpoch, setAuthEpoch] = useState(0)
  const [workRoleEpoch, setWorkRoleEpoch] = useState(0)
  const [anonymous, setAnonymous] = useState<DisplaySettings>(anonymousSettings)
  const [preview, setPreview] = useState<Preview | null>(null)
  const [systemDark, setSystemDark] = useState(() => resolveTheme('system') === 'dark')

  useEffect(() => {
    if (initialSession) saveUserSettings(initialSession.user)
  }, [initialSession])

  useEffect(
    () =>
      subscribe({
        onSession: (session) => {
          saveUserSettings(session.user)
          setAuth((prev) => {
            if (prev.status !== 'loggedIn') setAuthEpoch((n) => n + 1)
            return { status: 'loggedIn', user: session.user }
          })
        },
        onSessionLost: () => {
          // 未ログインになったら（ログアウトに限らず）サイドバーの開閉の保存を消す（UI-108）
          clearExpanded()
          setAuth((prev) => {
            if (prev.status === 'loggedIn') setAuthEpoch((n) => n + 1)
            return { status: 'loggedOut' }
          })
          setAnonymous(anonymousSettings())
        },
      }),
    [],
  )

  useEffect(() => {
    let media: MediaQueryList | null = null
    try {
      media = window.matchMedia('(prefers-color-scheme: dark)')
    } catch {
      return
    }
    const listener = (e: MediaQueryListEvent) => setSystemDark(e.matches)
    media.addEventListener?.('change', listener)
    return () => media?.removeEventListener?.('change', listener)
  }, [])

  const base = auth.status === 'loggedIn' ? userSettings(auth.user, anonymous) : anonymous
  const settings: DisplaySettings = {
    language: preview?.language ?? base.language,
    theme: preview?.theme ?? base.theme,
    fontSize: preview?.fontSize ?? base.fontSize,
  }

  const theme = useTheme()
  const resolved = settings.theme === 'system' ? (systemDark ? 'dark' : 'light') : settings.theme
  useEffect(() => {
    if (theme.theme !== resolved) theme.setTheme(resolved)
  }, [theme, resolved])
  useEffect(() => {
    if (theme.fontSize !== settings.fontSize) theme.setFontSize(settings.fontSize)
  }, [theme, settings.fontSize])
  useEffect(() => {
    document.documentElement.lang = settings.language
    setLanguageProvider(() => settings.language)
  }, [settings.language])

  const setAnonymousLanguage = useCallback((language: Language) => {
    saveStored({ language })
    setAnonymous((prev) => ({ ...prev, language }))
  }, [])
  const reloadStoredSettings = useCallback(() => setAnonymous(anonymousSettings()), [])
  const updateUser = useCallback((user: Partial<SessionUser>) => {
    setAuth((prev) => {
      if (prev.status !== 'loggedIn') return prev
      const next = { ...prev.user, ...user }
      saveUserSettings(next)
      return { status: 'loggedIn', user: next }
    })
  }, [])
  const bumpWorkRole = useCallback(() => setWorkRoleEpoch((n) => n + 1), [])

  const value = useMemo<AppStateValue>(
    () => ({
      auth,
      authEpoch,
      workRoleEpoch,
      bumpWorkRole,
      settings,
      setAnonymousLanguage,
      reloadStoredSettings,
      updateUser,
      setPreview,
    }),
    // settings は毎回作り直すため、中身で比べる
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [
      auth,
      authEpoch,
      workRoleEpoch,
      bumpWorkRole,
      settings.language,
      settings.theme,
      settings.fontSize,
      setAnonymousLanguage,
      reloadStoredSettings,
      updateUser,
    ],
  )
  return (
    <AppStateContext.Provider value={value}>
      <I18nProvider language={settings.language}>{children}</I18nProvider>
    </AppStateContext.Provider>
  )
}

export function useAppState(): AppStateValue {
  const value = useContext(AppStateContext)
  if (!value) throw new Error('AppStateProvider がありません')
  return value
}
