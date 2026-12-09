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

import { isLanguage, type Language } from '../i18n/types'

export type ThemeSetting = 'light' | 'dark' | 'system'
export type FontSize = 'sm' | 'md' | 'lg'

export interface DisplaySettings {
  language: Language
  theme: ThemeSetting
  fontSize: FontSize
}

export const DISPLAY_SETTINGS_KEY = 'mastersmith.display-settings'
const KIT_THEME_KEY = 'design-system-theme'
const KIT_FONT_SIZE_KEY = 'design-system-font-size'

export function isTheme(value: unknown): value is ThemeSetting {
  return value === 'light' || value === 'dark' || value === 'system'
}

export function isFontSize(value: unknown): value is FontSize {
  return value === 'sm' || value === 'md' || value === 'lg'
}

/** ブラウザに残した値（壊れた値・読みの例外は無いものとして扱う）。 */
export function loadStored(): Partial<DisplaySettings> {
  try {
    const raw = window.localStorage.getItem(DISPLAY_SETTINGS_KEY)
    if (!raw) return {}
    const parsed: unknown = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object') return {}
    const p = parsed as Record<string, unknown>
    const result: Partial<DisplaySettings> = {}
    if (isLanguage(p.language)) result.language = p.language
    if (isTheme(p.theme)) result.theme = p.theme
    if (isFontSize(p.fontSize)) result.fontSize = p.fontSize
    return result
  } catch {
    return {}
  }
}

/** 値を残す（渡した軸だけを書き換える）。 */
export function saveStored(values: Partial<DisplaySettings>) {
  try {
    const next = { ...loadStored(), ...values }
    window.localStorage.setItem(
      DISPLAY_SETTINGS_KEY,
      JSON.stringify({ language: next.language, theme: next.theme, fontSize: next.fontSize }),
    )
    syncKitKeys()
  } catch {
    // 保存できなくても画面は続ける
  }
}

/** ブラウザの希望言語から決める（UI-031）。 */
export function browserLanguage(): Language {
  const langs =
    typeof navigator === 'undefined' ? [] : (navigator.languages ?? [navigator.language])
  for (const lang of langs) {
    const head = String(lang).split('-')[0].toLowerCase()
    if (isLanguage(head)) return head
  }
  return 'ja'
}

/** ログインの前の表示の設定（UI-062）。 */
export function anonymousSettings(): DisplaySettings {
  const stored = loadStored()
  return {
    language: stored.language ?? browserLanguage(),
    theme: stored.theme ?? 'system',
    fontSize: stored.fontSize ?? 'md',
  }
}

export function systemPrefersDark(): boolean {
  try {
    return window.matchMedia('(prefers-color-scheme: dark)').matches
  } catch {
    return false
  }
}

export function resolveTheme(theme: ThemeSetting): 'light' | 'dark' {
  return theme === 'system' ? (systemPrefersDark() ? 'dark' : 'light') : theme
}

/** make-you-chic-ui の鍵の写しを書き直す（描画の前に呼ぶ。UI-061）。 */
export function syncKitKeys() {
  try {
    const stored = loadStored()
    if (stored.theme) window.localStorage.setItem(KIT_THEME_KEY, resolveTheme(stored.theme))
    if (stored.fontSize) window.localStorage.setItem(KIT_FONT_SIZE_KEY, stored.fontSize)
  } catch {
    // 無視する
  }
}
