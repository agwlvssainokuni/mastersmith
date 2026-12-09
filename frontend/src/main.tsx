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

import '@fontsource/noto-sans-jp/japanese-400.css'
import '@fontsource/noto-sans-jp/japanese-500.css'
import '@fontsource/noto-sans-jp/japanese-600.css'
import '@fontsource/noto-sans-jp/japanese-700.css'
import '@fontsource/noto-sans-jp/latin-400.css'
import '@fontsource/noto-sans-jp/latin-500.css'
import '@fontsource/noto-sans-jp/latin-600.css'
import '@fontsource/noto-sans-jp/latin-700.css'
import '@fontsource/noto-serif-jp/japanese-400.css'
import '@fontsource/noto-serif-jp/japanese-500.css'
import '@fontsource/noto-serif-jp/japanese-600.css'
import '@fontsource/noto-serif-jp/japanese-700.css'
import '@fontsource/noto-serif-jp/latin-400.css'
import '@fontsource/noto-serif-jp/latin-500.css'
import '@fontsource/noto-serif-jp/latin-600.css'
import '@fontsource/noto-serif-jp/latin-700.css'
import 'make-you-chic-ui/style.css'
import './styles/app.css'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { App, type Appearance } from './app/App'
import { anonymousSettings, syncKitKeys } from './app/display/displaySettings'
import { api, refreshSession, setLanguageProvider } from './shared/api/apiClient'

// (1) 描画の前に make-you-chic-ui の鍵の写しを書き直し、要求の言語を決め、見た目の読み取りを始める（UI-005）
syncKitKeys()
const initialLanguage = anonymousSettings().language
setLanguageProvider(() => initialLanguage)
document.documentElement.lang = initialLanguage
const appearance = api<Appearance>('GET', '/api/appearance').then((r) => (r.ok ? r.data : null))
// (2)(3) セッションの復元と見た目の答えが出るまで描かない
const session = refreshSession()

void Promise.all([session, appearance]).then(([s, a]) => {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <App session={s} appearance={a} />
    </StrictMode>,
  )
})
