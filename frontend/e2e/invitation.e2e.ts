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
import { registrationLink } from './support/mail'
import { login } from './support/page'

// 招待と登録（AC-UI-12）: 管理者が画面から招待し、届いたリンクから登録し、その人でログインする
test('招待から登録してログインする', async ({ page, browser }) => {
  const email = `e2e-invitee-${Date.now()}@example.com`
  await login(page)
  await page.goto('/admin/invitations')
  await page.getByRole('button', { name: '招待する' }).first().click()
  const dialog = page.getByRole('dialog', { name: '利用者を招待する' })
  await dialog.getByLabel('メールアドレス（必須）').fill(email)
  await dialog.getByRole('button', { name: '招待する' }).click()
  await expect(page.getByText('招待を送りました')).toBeVisible()
  await expect(page.getByText(email)).toBeVisible()

  const link = await registrationLink(email)
  const context = await browser.newContext()
  const invitee = await context.newPage()
  await invitee.goto(link)
  await expect(invitee.getByRole('heading', { level: 1, name: '登録を完了する' })).toBeVisible()
  await invitee.getByLabel('パスワード', { exact: true }).fill('invitee-password-123')
  await invitee.getByLabel('パスワード（確かめ）').fill('invitee-password-123')
  await invitee.getByRole('button', { name: '登録を完了する' }).click()
  await expect(invitee.getByText(/登録が完了しました/)).toBeVisible()

  await login(invitee, email, 'invitee-password-123')
  // 管理者でない人の管理の画面（権限が無いときの表示）
  await invitee.goto('/admin/users')
  await expect(invitee.getByText('この画面を使う権限がありません')).toBeVisible()
  await context.close()
})
