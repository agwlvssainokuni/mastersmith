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
import { adminApi } from './support/api'
import { displayCombos, narrowWorst, type DisplayCombo } from './support/displayCombos'
import { expectNoAxeViolations, expectNoHorizontalOverflow, login, useCombo } from './support/page'

let roleId = 0

test.beforeAll(async () => {
  const { ctx, call } = await adminApi()
  roleId = (await call('GET', '/api/admin/roles')).body.items.find(
    (r: { name: string }) => r.name === 'E2E 担当',
  ).roleId
  await ctx.dispose()
})

/** 利用者の表示の設定（サーバー側）も組に合わせる。 */
async function savePreferences(combo: DisplayCombo) {
  const { ctx, call } = await adminApi()
  const now = (await call('GET', '/api/me/preferences')).body
  await call('PUT', '/api/me/preferences', {
    ...now,
    language: 'ja',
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

for (const combo of displayCombos) {
  test(`見た目の組 ${combo.name} で、すべての画面に axe の違反と横のはみ出しが無い`, async ({
    page,
  }) => {
    await savePreferences(combo)
    await useCombo(page, combo)
    // ログインの画面（誤りを出した状態も）
    await check(page, '/login', `${combo.name} /login`)
    await page.getByRole('button', { name: 'ログイン' }).click()
    await expectNoAxeViolations(page, `${combo.name} /login（誤り）`)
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
