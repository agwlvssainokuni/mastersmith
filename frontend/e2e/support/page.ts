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

import AxeBuilder from '@axe-core/playwright'
import { expect, type Page } from '@playwright/test'
import { adminEmail, adminPassword } from './env'
import type { DisplayCombo } from './displayCombos'

/** 表示の組を本物の道で切り替える（読み込みの前に表示の設定を置き、ブランドカラーは答えを差し替える。UI-902）。 */
export async function useCombo(page: Page, combo: DisplayCombo, language: Language = 'ja') {
  if (combo.viewport) await page.setViewportSize(combo.viewport)
  await page.addInitScript(
    ([language, theme, fontSize]) => {
      localStorage.setItem(
        'mastersmith.display-settings',
        JSON.stringify({ language, theme, fontSize }),
      )
    },
    [language, combo.theme, combo.fontSize],
  )
  await page.route('**/api/appearance', async (route) => {
    const response = await route.fetch()
    const body = await response.json()
    await route.fulfill({ response, json: { ...body, brandColor: combo.brandColor } })
  })
}

export type Language = 'ja' | 'en'

/** ログインの画面の文言（言語ごと）。 */
export const loginLabels = {
  ja: { email: 'メールアドレス', password: 'パスワード', submit: 'ログイン', home: 'ホーム' },
  en: { email: 'Email address', password: 'Password', submit: 'Log in', home: 'Home' },
} as const

/** 画面からログインする（ログインの画面とホームの文言は language で選ぶ）。 */
export async function login(
  page: Page,
  email = adminEmail,
  password = adminPassword,
  language: Language = 'ja',
) {
  const labels = loginLabels[language]
  await page.goto('/login')
  await page.getByLabel(labels.email).fill(email)
  await page.getByLabel(labels.password).fill(password)
  await page.getByRole('button', { name: labels.submit }).click()
  await expect(page.getByRole('heading', { level: 1, name: labels.home })).toBeVisible()
}

/** 実際のブラウザの axe（WCAG 2.x の A・AA）。規則を外さない（UI-900）。 */
export async function expectNoAxeViolations(page: Page, label: string) {
  const result = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'])
    .analyze()
  const summary = result.violations.map((v) => {
    const nodes = v.nodes.map((n) => {
      const data = n.any[0]?.data as
        { fgColor?: string; bgColor?: string; contrastRatio?: number } | undefined
      const contrast = data?.contrastRatio
        ? ` (${data.fgColor} / ${data.bgColor} = ${data.contrastRatio})`
        : ''
      return `${n.target.join(' ')}${contrast}`
    })
    return `${v.id}: ${nodes.join(', ')}`
  })
  expect(summary, `${label} の axe の違反`).toEqual([])
}

/** 画面全体に横のスクロールが出ていない（UI-901）。はみ出したときは、はみ出しの元の要素を挙げる。 */
export async function expectNoHorizontalOverflow(page: Page, label: string) {
  const found = await page.evaluate(() => {
    const width = document.documentElement.clientWidth
    const overflow = document.documentElement.scrollWidth - width
    if (overflow <= 0) return { overflow: 0, culprits: [] as string[] }
    // 祖先の切り取り（overflow）の中に収まるか。絶対配置の要素は、位置の基準（static でない祖先）より
    // 内側の切り取りでは切られない（基準の外へ抜けてページを押し広げる）ので、基準から外側だけを見る
    const clipped = (el: Element) => {
      let absolute = getComputedStyle(el).position === 'absolute'
      for (let p = el.parentElement; p && p !== document.body; p = p.parentElement) {
        const style = getComputedStyle(p)
        if (!absolute && ['auto', 'scroll', 'hidden', 'clip'].includes(style.overflowX)) return true
        if (absolute && style.position !== 'static') {
          absolute = style.position === 'absolute'
          if (['auto', 'scroll', 'hidden', 'clip'].includes(style.overflowX)) return true
        }
      }
      return false
    }
    const sticksOut = (el: Element | null) => !!el && el.getBoundingClientRect().right > width + 0.5
    const culprits: string[] = []
    for (const el of Array.from(document.querySelectorAll('body *'))) {
      if (!sticksOut(el) || clipped(el)) continue
      // 子がはみ出していないのに自分がはみ出している要素（はみ出しの元）だけを挙げる。
      // 自分のスクロールの中に収まる子（切り取られる子）のはみ出しは数えない（自分が元になる）
      if (Array.from(el.children).some((c) => sticksOut(c) && !clipped(c))) continue
      const r = el.getBoundingClientRect()
      const text = (el.textContent ?? '').trim().slice(0, 30)
      culprits.push(
        `${el.tagName.toLowerCase()}.${String(el.className).slice(0, 50)} w=${Math.round(r.width)} right=${Math.round(r.right)} 「${text}」`,
      )
    }
    return { overflow, culprits: culprits.slice(0, 10) }
  })
  expect(found, `${label} の横のはみ出し`).toEqual({ overflow: 0, culprits: [] })
}
