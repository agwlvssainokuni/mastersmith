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
import { userEmail, userPassword } from './support/env'
import { login } from './support/page'

test('未ログインはログインへ移り、誤ったパスワードでは入れない', async ({ page }) => {
  await page.goto('/admin/users')
  await expect(page).toHaveURL(/\/login$/)
  // 登録済みの利用者（管理者でない人）で、パスワードだけを誤る
  await page.getByLabel('メールアドレス').fill(userEmail)
  await page.getByLabel('パスワード').fill(`${userPassword()}-wrong`)
  await page.getByRole('button', { name: 'ログイン' }).click()
  await expect(page.getByText('メールアドレスまたはパスワードが正しくありません')).toBeVisible()
  await expect(page.getByLabel('パスワード')).toHaveValue('')
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('heading', { level: 1, name: 'ログイン' })).toBeVisible()
  // 登録の無いメールアドレスも同じ文（どちらが誤りかを明かさない）
  await page.getByLabel('メールアドレス').fill('nobody@example.com')
  await page.getByLabel('パスワード').fill('wrong-password')
  await page.getByRole('button', { name: 'ログイン' }).click()
  // 応答を待つ（失敗ではパスワードを空にする）
  await expect(page.getByLabel('パスワード')).toHaveValue('')
  await expect(page.getByText('メールアドレスまたはパスワードが正しくありません')).toBeVisible()
  await expect(page).toHaveURL(/\/login$/)
  // 同じ利用者は正しいパスワードなら入れる（1回の誤りでは止まらない）
  await login(page, userEmail, userPassword())
})

test('ログインは読み込み直しても続き、ログアウトで終わる', async ({ page }) => {
  await login(page)
  await page.reload()
  await expect(page.getByRole('heading', { level: 1, name: 'ホーム' })).toBeVisible()
  await page.goto('/admin/roles')
  await expect(page.getByRole('heading', { level: 1, name: 'ロール' })).toBeVisible()
  await page
    .getByRole('button', { name: /のメニュー$/ })
    .first()
    .click()
  await page.getByText('ログアウト').click()
  await expect(page).toHaveURL(/\/login$/)
  await page.goto('/')
  await expect(page).toHaveURL(/\/login$/)
})
