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

import { expect, test, type Page } from '@playwright/test'
import { adminApi, userApi } from './support/api'
import { adminEmail, adminPassword, userEmail, userPassword } from './support/env'
import { displayCombos, narrowWorst, type DisplayCombo } from './support/displayCombos'
import {
  expectNoAxeViolations,
  expectNoHorizontalOverflow,
  login,
  loginLabels,
  useCombo,
  type Language,
} from './support/page'

let roleId = 0
/** 始める前の表示の設定（サーバー側）。終わったら戻す。 */
const original: { email: string; password: () => string; prefs: unknown }[] = []

test.beforeAll(async () => {
  const { ctx, call } = await adminApi()
  roleId = (await call('GET', '/api/admin/roles')).body.items.find(
    (r: { name: string }) => r.name === 'E2E 担当',
  ).roleId
  await ctx.dispose()
  for (const [email, password] of [
    [adminEmail, () => adminPassword],
    [userEmail, userPassword],
  ] as const) {
    const user = await userApi(email, password())
    original.push({ email, password, prefs: (await user.call('GET', '/api/me/preferences')).body })
    await user.ctx.dispose()
  }
})

test.afterAll(async () => {
  for (const { email, password, prefs } of original) {
    const { ctx, call } = await userApi(email, password())
    const saved = await call('PUT', '/api/me/preferences', prefs)
    await ctx.dispose()
    expect(saved.status, `${email} の表示の設定を戻す`).toBe(200)
  }
})

/** 利用者の表示の設定（サーバー側）も組に合わせる。 */
async function savePreferences(
  combo: DisplayCombo,
  email = adminEmail,
  password = adminPassword,
  language: Language = 'ja',
) {
  const { ctx, call } = await userApi(email, password)
  const now = (await call('GET', '/api/me/preferences')).body
  await call('PUT', '/api/me/preferences', {
    ...now,
    language,
    theme: combo.theme,
    fontSize: combo.fontSize,
  })
  await ctx.dispose()
}

async function check(page: Page, path: string, label: string) {
  await page.goto(path)
  await expect(page.locator('h1').first()).toBeVisible()
  await page.waitForLoadState('networkidle')
  await expectNoAxeViolations(page, label)
  await expectNoHorizontalOverflow(page, label)
}

const screens = [
  '/',
  '/me/preferences',
  '/me/password',
  '/me/permissions',
  '/tables?schema=sample&table=emp',
  '/tables/new?schema=sample&table=emp',
  '/admin/users',
  '/admin/invitations',
  '/admin/groups',
  '/admin/roles',
  '/admin/role-transfer',
  '/admin/dsl',
  '/no-such-page',
]

/** 開いたメニュー・ダイアログ・ピッカー・グループの詳細（AC-UI-16）。 */
async function openStates(page: Page, combo: DisplayCombo) {
  // 行の「操作」のメニュー
  await page.goto('/tables?schema=sample&table=emp')
  await page
    .getByRole('button', { name: /^操作:/ })
    .first()
    .click()
  await expect(page.getByRole('menu')).toBeVisible()
  await expectNoAxeViolations(page, `${combo.name} 行の操作のメニュー`)
  await expectNoHorizontalOverflow(page, `${combo.name} 行の操作のメニュー`)
  await page.keyboard.press('Escape')
  // 作業ロールの切り替え
  await page
    .getByRole('button', { name: /^作業ロール:/ })
    .first()
    .click()
  await expect(page.getByRole('menu')).toBeVisible()
  await expectNoAxeViolations(page, `${combo.name} 作業ロールのメニュー`)
  await expectNoHorizontalOverflow(page, `${combo.name} 作業ロールのメニュー`)
  await page.keyboard.press('Escape')
  // 削除の確かめ
  await page
    .getByRole('link', { name: /^詳細: / })
    .first()
    .click()
  await page.getByRole('button', { name: '削除' }).click()
  const dialog = page.getByRole('alertdialog')
  await expect(dialog).toBeVisible()
  await expectNoAxeViolations(page, `${combo.name} 削除の確かめ`)
  await expectNoHorizontalOverflow(page, `${combo.name} 削除の確かめ`)
  await dialog.getByRole('button', { name: 'やめる' }).click()
  // 参照ピッカー
  await page.goto('/tables/new?schema=sample&table=emp')
  await page
    .getByRole('button', { name: /^選ぶ…/ })
    .first()
    .click()
  const picker = page.getByRole('dialog')
  await expect(picker).toBeVisible()
  await picker.getByRole('button', { name: '検索' }).click()
  await expect(picker.getByText('条件を入れてください')).toBeVisible()
  await expectNoAxeViolations(page, `${combo.name} 参照ピッカー`)
  await expectNoHorizontalOverflow(page, `${combo.name} 参照ピッカー`)
  await page.keyboard.press('Escape')
  // グループの詳細
  await page.goto('/admin/groups')
  await page.getByRole('link', { name: 'E2E グループ' }).first().click()
  await expect(page.getByRole('heading', { level: 1, name: /E2E グループ/ })).toBeVisible()
  await expectNoAxeViolations(page, `${combo.name} グループの詳細`)
  await expectNoHorizontalOverflow(page, `${combo.name} グループの詳細`)
}

for (const combo of displayCombos) {
  test(`見た目の組 ${combo.name} で、すべての画面に axe の違反と横のはみ出しが無い`, async ({
    page,
  }) => {
    await savePreferences(combo)
    await useCombo(page, combo)
    // ログインの画面（誤りを出した状態も）
    await check(page, '/login', `${combo.name} /login`)
    await page.getByRole('button', { name: 'ログイン' }).click()
    await expect(page.getByText('メールアドレスを入力してください')).toBeVisible()
    await expectNoAxeViolations(page, `${combo.name} /login（誤り）`)
    await expectNoHorizontalOverflow(page, `${combo.name} /login（誤り）`)
    await check(page, '/register', `${combo.name} /register`)
    await login(page)
    for (const path of [
      ...screens,
      `/admin/roles/${roleId}`,
      `/admin/roles/${roleId}/assignments`,
    ]) {
      await check(page, path, `${combo.name} ${path}`)
    }
    // 誤りを出した作成の画面
    await page.goto('/tables/new?schema=sample&table=emp')
    await page.getByRole('button', { name: '保存' }).click()
    await expect(page.getByText(/件の入力を確かめてください/)).toBeVisible()
    await expectNoAxeViolations(page, `${combo.name} 作成（誤り）`)
    await expectNoHorizontalOverflow(page, `${combo.name} 作成（誤り）`)
    // 詳細と更新（一覧から開く）
    await page.goto('/tables?schema=sample&table=emp')
    await page
      .getByRole('link', { name: /^詳細: / })
      .first()
      .click()
    await expect(page.getByRole('heading', { level: 1, name: /^社員: / })).toBeVisible()
    await expectNoAxeViolations(page, `${combo.name} 詳細`)
    await expectNoHorizontalOverflow(page, `${combo.name} 詳細`)
    await page
      .getByRole('button', { name: '更新' })
      .or(page.getByRole('link', { name: '更新' }))
      .first()
      .click()
    await expect(page.getByRole('heading', { level: 1, name: /^社員を更新: / })).toBeVisible()
    await expectNoAxeViolations(page, `${combo.name} 更新`)
    await expectNoHorizontalOverflow(page, `${combo.name} 更新`)
    await openStates(page, combo)
    // 管理者でない人（権限が無いときの表示）
    await savePreferences(combo, userEmail, userPassword())
    await page.context().clearCookies()
    await login(page, userEmail, userPassword())
    await check(page, '/admin/users', `${combo.name} 管理者でない /admin/users`)
    await expect(page.getByText('この画面を使う権限がありません')).toBeVisible()
    await check(page, '/', `${combo.name} 管理者でない /`)
  })
}

// 英語の画面（文言が長く、折り返し・はみ出しが変わる）。既定の幅と狭い幅の悪い側の組で確かめる
for (const combo of [displayCombos.find((c) => c.name === 'a-light-md')!, narrowWorst]) {
  test(`英語の画面（見た目の組 ${combo.name}）で、axe の違反と横のはみ出しが無い`, async ({
    page,
  }) => {
    const en = loginLabels.en
    await savePreferences(combo, adminEmail, adminPassword, 'en')
    await useCombo(page, combo, 'en')
    await check(page, '/login', `en ${combo.name} /login`)
    await expect(page.getByRole('heading', { level: 1, name: 'Sign in' })).toBeVisible()
    await page.getByRole('button', { name: en.submit }).click()
    await expect(page.getByText('Enter your email address')).toBeVisible()
    await expectNoAxeViolations(page, `en ${combo.name} /login（誤り）`)
    await expectNoHorizontalOverflow(page, `en ${combo.name} /login（誤り）`)
    await check(page, '/register', `en ${combo.name} /register`)
    await login(page, adminEmail, adminPassword, 'en')
    for (const path of [
      ...screens,
      `/admin/roles/${roleId}`,
      `/admin/roles/${roleId}/assignments`,
    ]) {
      await check(page, path, `en ${combo.name} ${path}`)
    }
    // 誤りを出した作成の画面
    await page.goto('/tables/new?schema=sample&table=emp')
    await page.getByRole('button', { name: 'Save', exact: true }).click()
    await expect(page.getByText(/^Check \d+ input/)).toBeVisible()
    await expectNoAxeViolations(page, `en ${combo.name} 作成（誤り）`)
    await expectNoHorizontalOverflow(page, `en ${combo.name} 作成（誤り）`)
    // 管理者でない人（権限が無いときの表示）
    await savePreferences(combo, userEmail, userPassword(), 'en')
    await page.context().clearCookies()
    await login(page, userEmail, userPassword(), 'en')
    await check(page, '/admin/users', `en ${combo.name} 管理者でない /admin/users`)
    await expect(page.getByText('You do not have permission to use this page.')).toBeVisible()
  })
}

test('狭い幅の悪い側の組で、開いたメニューが画面に収まる', async ({ page }) => {
  await savePreferences(narrowWorst)
  await useCombo(page, narrowWorst)
  await login(page)
  await page.goto('/tables?schema=sample&table=emp')
  await expect(page.getByRole('heading', { level: 1, name: '社員' })).toBeVisible()
  await page
    .getByRole('button', { name: /^操作:/ })
    .first()
    .click()
  await expect(page.getByRole('menu')).toBeVisible()
  await expectNoHorizontalOverflow(page, '行の操作のメニュー')
  const box = await page.getByRole('menu').boundingBox()
  expect(box && box.x >= 0 && box.x + box.width <= 360).toBe(true)
  await expectNoAxeViolations(page, '行の操作のメニュー')
})
