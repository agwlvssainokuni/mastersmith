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

import { expect, test } from '@playwright/test'
import { adminApi } from './support/api'
import { login } from './support/page'

/** このテストで作った社員の氏名の頭（途中で失敗しても後片付けで消す）。 */
let createdPrefix: string | null = null

test.afterEach(async () => {
  if (!createdPrefix) return
  const prefix = createdPrefix
  createdPrefix = null
  const { ctx, call } = await adminApi()
  try {
    const table = { schema: 'sample', table: 'emp' }
    const def = await call('POST', '/api/tables/definition', table)
    const definitionId = def.body.definitionId
    const found = await call('POST', '/api/tables/rows/search', {
      ...table,
      definitionId,
      page: 1,
      size: 100,
    })
    expect(found.status, '後片付けの検索').toBe(200)
    const rows = found.body.items.filter((r: { values: Record<string, string | null> }) =>
      r.values.name?.startsWith(prefix),
    )
    for (const row of rows) {
      const deleted = await call('POST', '/api/tables/rows/delete', {
        ...table,
        definitionId,
        key: row.key,
      })
      expect(deleted.status, `後片付けの削除 ${JSON.stringify(row.key)}`).toBe(200)
    }
  } finally {
    await ctx.dispose()
  }
})

// 業務データの一連の操作（一覧 → 作成 → 詳細 → 更新 → 削除）。対象DB は見本の PostgreSQL
test('社員を作って直して消す', async ({ page }) => {
  await login(page)
  await page.goto('/tables?schema=sample&table=emp')
  await expect(page.getByRole('heading', { level: 1, name: '社員' })).toBeVisible()
  await expect(page.getByText('山田 太郎')).toBeVisible()

  // 作成（必須の誤りを出してから入れる）
  await page
    .getByRole('link', { name: '作成' })
    .or(page.getByRole('button', { name: '作成' }))
    .first()
    .click()
  await expect(page.getByRole('heading', { level: 1, name: '社員を作成' })).toBeVisible()
  await page.getByRole('button', { name: '保存' }).click()
  await expect(page.getByText(/件の入力を確かめてください/)).toBeVisible()
  const name = `E2E 社員 ${Date.now()}`
  createdPrefix = name
  await page.getByLabel(/^氏名/).fill(name)
  await page.getByRole('button', { name: '保存' }).click()
  await expect(page.getByText('作成しました。')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1, name: /^社員: / })).toBeVisible()
  await expect(page.getByText(name)).toBeVisible()

  // 更新
  await page
    .getByRole('button', { name: '更新' })
    .or(page.getByRole('link', { name: '更新' }))
    .first()
    .click()
  await expect(page.getByRole('heading', { level: 1, name: /^社員を更新: / })).toBeVisible()
  await page.getByLabel(/^氏名/).fill(`${name} 改`)
  await page.getByRole('button', { name: '保存' }).click()
  await expect(page.getByText('更新しました。')).toBeVisible()
  await expect(page.getByText(`${name} 改`)).toBeVisible()

  // 削除
  await page.getByRole('button', { name: '削除' }).click()
  const dialog = page.getByRole('alertdialog')
  await dialog.getByRole('button', { name: '削除する' }).click()
  await expect(page.getByText('削除しました。')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1, name: '社員' })).toBeVisible()
  await expect(page.getByText(`${name} 改`)).toHaveCount(0)
})

test('業務のメニューから開ける', async ({ page }) => {
  await login(page)
  await page.getByRole('navigation').getByRole('link', { name: '部署' }).first().click()
  await expect(page.getByRole('heading', { level: 1, name: '部署' })).toBeVisible()
  await expect(page.getByText('営業部')).toBeVisible()
})
