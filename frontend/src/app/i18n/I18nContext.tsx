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

import { createContext, useCallback, useContext, useMemo, type ReactNode } from 'react'
import { format } from './format'
import { allMessages } from './registry'
import type { Language } from './types'

export type Translate = (key: string, params?: Record<string, string | number>) => string

interface I18nValue {
  language: Language
  t: Translate
}

const I18nContext = createContext<I18nValue | null>(null)

export function translate(
  language: Language,
  key: string,
  params?: Record<string, string | number>,
): string {
  const value = allMessages[language][key] ?? allMessages.ja[key]
  return value === undefined ? key : format(value, params)
}

export function I18nProvider({ language, children }: { language: Language; children: ReactNode }) {
  const t = useCallback<Translate>((key, params) => translate(language, key, params), [language])
  const value = useMemo(() => ({ language, t }), [language, t])
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>
}

export function useI18n(): I18nValue {
  const value = useContext(I18nContext)
  if (!value) {
    return { language: 'ja', t: (key, params) => translate('ja', key, params) }
  }
  return value
}
