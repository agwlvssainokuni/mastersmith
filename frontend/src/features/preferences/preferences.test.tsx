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

import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { findHeading, renderApp } from '../../test/harness'

const prefs = {
  displayName: '管理 太郎',
  language: 'ja',
  theme: 'light',
  fontSize: 'md',
  displayTimeZone: 'Asia/Tokyo',
}

describe('プリファレンス', () => {
  it('読み込んで保存する', async () => {
    const { container, calls } = renderApp('/me/preferences', {
      routes: {
        'PUT /api/me/preferences': {
          body: { ...prefs, displayName: '新しい名前', language: 'en' },
        },
      },
    })
    const puts = () => calls.filter((c) => c.method === 'PUT' && c.path === '/api/me/preferences')
    await findHeading('プリファレンス')
    const name = await screen.findByLabelText('氏名')
    expect(name).toHaveValue('管理 太郎')
    expect(await axe(container)).toHaveNoViolations()
    // light は部品の既定のため data-theme を付けない
    expect(document.documentElement.getAttribute('data-theme')).toBeNull()
    await userEvent.click(screen.getByLabelText('ダーク'))
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    // 元に戻すと、試したテーマも保存してあるテーマ（light）に戻る
    await userEvent.click(screen.getByRole('button', { name: '元に戻す' }))
    expect(document.documentElement.getAttribute('data-theme')).toBeNull()
    expect(screen.getByLabelText('ライト')).toBeChecked()
    await userEvent.clear(name)
    await userEvent.click(screen.getByRole('button', { name: '保存する' }))
    expect(screen.getByText('氏名を入力してください')).toBeInTheDocument()
    expect(name).toHaveFocus()
    expect(puts()).toHaveLength(0)
    await userEvent.type(name, '新しい名前')
    await userEvent.click(screen.getByLabelText('English'))
    await userEvent.click(screen.getByRole('button', { name: '保存する' }))
    expect(await findHeading('Preferences')).toBeInTheDocument()
    // 変えていない項目も今の値で送る（全部の項目を送る作り）
    expect(puts().map((c) => c.body)).toEqual([
      {
        displayName: '新しい名前',
        language: 'en',
        theme: 'light',
        fontSize: 'md',
        displayTimeZone: 'Asia/Tokyo',
      },
    ])
  })

  it('保存すると知らせを出し、シェルの名前と表示の設定を保存した値にする', async () => {
    const { calls } = renderApp('/me/preferences', {
      routes: {
        'PUT /api/me/preferences': { body: { ...prefs, displayName: '新しい名前', theme: 'dark' } },
      },
    })
    const name = await screen.findByLabelText('氏名')
    await userEvent.clear(name)
    await userEvent.type(name, '新しい名前')
    await userEvent.click(screen.getByLabelText('ダーク'))
    await userEvent.click(screen.getByRole('button', { name: '保存する' }))
    expect(await screen.findByText('保存しました')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /新しい名前のメニュー$/ })).toBeInTheDocument()
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    // 保存した後の「元に戻す」は保存した値（dark）に戻す
    await userEvent.click(screen.getByLabelText('ライト'))
    await userEvent.click(screen.getByRole('button', { name: '元に戻す' }))
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    expect(screen.getByLabelText('氏名')).toHaveValue('新しい名前')
    expect(
      calls
        .filter((c) => c.method === 'PUT' && c.path === '/api/me/preferences')
        .map((c) => c.body),
    ).toEqual([
      {
        displayName: '新しい名前',
        language: 'ja',
        theme: 'dark',
        fontSize: 'md',
        displayTimeZone: 'Asia/Tokyo',
      },
    ])
  })

  it('言語を English に変えて保存すると、保存の知らせも English で出す', async () => {
    renderApp('/me/preferences', {
      routes: {
        'PUT /api/me/preferences': { body: { ...prefs, language: 'en' } },
      },
    })
    await screen.findByLabelText('氏名')
    await userEvent.click(screen.getByLabelText('English'))
    await userEvent.click(screen.getByRole('button', { name: '保存する' }))
    expect(await screen.findByText('Saved')).toBeInTheDocument()
    expect(screen.queryByText('保存しました')).not.toBeInTheDocument()
  })

  it('保存の誤りと読み込みの失敗', async () => {
    const { calls } = renderApp('/me/preferences', {
      routes: {
        'PUT /api/me/preferences': {
          status: 400,
          body: {
            code: 'VALIDATION_FAILED',
            fieldErrors: [
              { field: 'displayName', reason: 'TOO_LONG' },
              { field: 'displayTimeZone', reason: 'INVALID_VALUE' },
              { field: 'theme', reason: 'INVALID_VALUE' },
            ],
          },
        },
      },
    })
    await screen.findByLabelText('氏名')
    await userEvent.selectOptions(screen.getByLabelText('表示のタイムゾーン'), 'UTC')
    await userEvent.click(screen.getByRole('button', { name: '保存する' }))
    expect(await screen.findByText('入力を確かめてください。')).toBeInTheDocument()
    expect(screen.getByText('氏名は 254 文字以内で入力してください')).toBeInTheDocument()
    expect(screen.getByText('タイムゾーンを選び直してください')).toBeInTheDocument()
    // テーマの項目の誤りは、テーマのまとまりのすぐ下に出す
    const themeError = screen.getByText('選択を確かめてください')
    expect(themeError).toHaveAttribute('id', 'preferences-theme-error')
    expect(screen.getByRole('group', { name: 'テーマ' }).nextElementSibling).toBe(themeError)
    expect(
      calls
        .filter((c) => c.method === 'PUT' && c.path === '/api/me/preferences')
        .map((c) => c.body),
    ).toEqual([
      {
        displayName: '管理 太郎',
        language: 'ja',
        theme: 'light',
        fontSize: 'md',
        displayTimeZone: 'UTC',
      },
    ])
  })

  it('読み込めない・保存できない', async () => {
    let fail = true
    renderApp('/me/preferences', {
      routes: {
        'GET /api/me/preferences': () => (fail ? { status: 500, body: {} } : { body: prefs }),
        'PUT /api/me/preferences': 'network',
      },
    })
    expect(await screen.findByText('プリファレンスを読み込めませんでした。')).toBeInTheDocument()
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'もう一度読み込む' }))
    await screen.findByLabelText('氏名')
    await userEvent.click(screen.getByRole('button', { name: '保存する' }))
    expect(await screen.findByText(/保存できませんでした/)).toBeInTheDocument()
    // 保存できなくても入力は残す
    expect(screen.getByLabelText('氏名')).toHaveValue('管理 太郎')
  })

  it('保存されたタイムゾーンを扱えない', async () => {
    renderApp('/me/preferences', {
      routes: { 'GET /api/me/preferences': { body: { ...prefs, displayTimeZone: 'Mars/Base' } } },
    })
    expect(
      await screen.findByText(/保存されているタイムゾーンを、今のブラウザでは扱えません/),
    ).toBeInTheDocument()
  })
})

describe('パスワードの変更', () => {
  it('確かめと送信', async () => {
    let reply: unknown = { status: 400, body: { code: 'PASSWORD_CURRENT_MISMATCH' } }
    const { container, calls } = renderApp('/me/password', {
      routes: { 'POST /api/me/password': () => reply as never },
    })
    const posts = () => calls.filter((c) => c.method === 'POST' && c.path === '/api/me/password')
    await findHeading('パスワードの変更')
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(screen.getByRole('button', { name: '変更する' }))
    expect(screen.getByText('今のパスワードを入力してください')).toBeInTheDocument()
    expect(screen.getByText('新しいパスワードを入力してください')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('今のパスワード'), 'old')
    await userEvent.type(screen.getByLabelText('新しいパスワード'), 'new-password-123')
    await userEvent.type(screen.getByLabelText('新しいパスワード（確かめ）'), 'different-12345')
    await userEvent.click(screen.getByRole('button', { name: '変更する' }))
    expect(screen.getByText('新しいパスワードと同じ値を入力してください')).toBeInTheDocument()
    // 入力の誤りでは送らない
    expect(posts()).toHaveLength(0)
    await userEvent.clear(screen.getByLabelText('新しいパスワード（確かめ）'))
    await userEvent.type(screen.getByLabelText('新しいパスワード（確かめ）'), 'new-password-123')
    await userEvent.click(screen.getByRole('button', { name: '変更する' }))
    expect(await screen.findByText('今のパスワードが正しくありません')).toBeInTheDocument()
    expect(posts().map((c) => c.body)).toEqual([
      {
        currentPassword: 'old',
        newPassword: 'new-password-123',
        newPasswordConfirmation: 'new-password-123',
      },
    ])
    reply = {
      status: 400,
      body: {
        code: 'VALIDATION_FAILED',
        fieldErrors: [
          { field: 'newPassword', reason: 'TOO_SHORT' },
          { field: 'newPasswordConfirmation', reason: 'SOMETHING_NEW' },
        ],
      },
    }
    await userEvent.click(screen.getByRole('button', { name: '変更する' }))
    // 知っている理由は項目ごとの文、知らない理由は一般の文
    expect(await screen.findByText('12 文字以上で入力してください')).toBeInTheDocument()
    expect(screen.getByText('入力を確かめてください')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByLabelText('新しいパスワード')).toHaveFocus())
    reply = { status: 500, body: {} }
    await userEvent.click(screen.getByRole('button', { name: '変更する' }))
    expect(await screen.findByText(/パスワードを変更できませんでした/)).toBeInTheDocument()
    reply = { status: 204 }
    await userEvent.click(screen.getByRole('button', { name: '変更する' }))
    expect(await screen.findByText('パスワードを変更しました')).toBeInTheDocument()
    expect(screen.getByLabelText('今のパスワード')).toHaveValue('')
    expect(screen.getByLabelText('新しいパスワード')).toHaveValue('')
    expect(screen.getByLabelText('新しいパスワード（確かめ）')).toHaveValue('')
    expect(posts()).toHaveLength(4)
  })
})

describe('自分の権限', () => {
  const node = (schema: string, table: string | null, column: string | null, main: string) => ({
    schemaName: schema,
    tableName: table,
    columnName: column,
    displayName: column ?? table ?? schema,
    effective: { main, create: column ? null : true, delete: column ? null : false },
    inMenu: true,
    hasChildren: !column,
  })

  it('木から選んで表を出す', async () => {
    const { container } = renderApp('/me/permissions', {
      routes: {
        'GET /api/me/permissions/schemas': {
          body: {
            workRole: { roleId: 1, name: '営業' },
            items: [node('sales', null, null, 'READ')],
          },
        },
        'GET /api/me/permissions/tables': {
          body: {
            workRole: { roleId: 1, name: '営業' },
            items: [node('sales', 'emp', null, 'FULL')],
          },
        },
        'GET /api/me/permissions/columns': {
          body: {
            workRole: { roleId: 1, name: '営業' },
            items: [node('sales', 'emp', 'salary', 'NONE')],
          },
        },
      },
    })
    await findHeading('自分の権限')
    expect(await screen.findByText('今の作業ロール: 営業')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'salesを開く' }))
    await userEvent.click(await screen.findByRole('button', { name: 'emp' }))
    expect(await screen.findByText('FULL（見られる・直せる）')).toBeInTheDocument()
    expect(await screen.findByText('NONE（見られない）')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'sales' }))
    expect(await screen.findByText('READ（見られる・直せない）')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
  })

  it('テーブルの段を読めなければ［もう一度］で読み直す', async () => {
    let fail = true
    const { calls } = renderApp('/me/permissions', {
      routes: {
        'GET /api/me/permissions/schemas': {
          body: {
            workRole: { roleId: 1, name: '営業' },
            items: [node('sales', null, null, 'READ')],
          },
        },
        'GET /api/me/permissions/tables': () =>
          fail
            ? { status: 500, body: {} }
            : { body: { workRole: null, items: [node('sales', 'emp', null, 'FULL')] } },
        'GET /api/me/permissions/columns': () =>
          fail ? { status: 500, body: {} } : { body: { workRole: null, items: [] } },
      },
    })
    await userEvent.click(await screen.findByRole('button', { name: 'salesを開く' }))
    const children = await screen.findByRole('group', { name: 'salesの子' })
    expect(await within(children).findByText(/読み込めませんでした。/)).toBeInTheDocument()
    expect(screen.queryByText('子がありません')).not.toBeInTheDocument()
    fail = false
    await userEvent.click(within(children).getByRole('button', { name: 'もう一度' }))
    await userEvent.click(await screen.findByRole('button', { name: 'emp' }))
    expect(await screen.findByText('カラムがありません。')).toBeInTheDocument()
    // 閉じて開き直しても、読めたものは読み直さない
    await userEvent.click(screen.getByRole('button', { name: 'salesを閉じる' }))
    await userEvent.click(screen.getByRole('button', { name: 'salesを開く' }))
    expect(calls.filter((c) => c.path.startsWith('/api/me/permissions/tables'))).toHaveLength(2)
  })

  it('テーブルが無ければ「子がありません」、閉じて開き直すと失敗の後は読み直す', async () => {
    let fail = true
    const { calls } = renderApp('/me/permissions', {
      routes: {
        'GET /api/me/permissions/schemas': {
          body: {
            workRole: { roleId: 1, name: '営業' },
            items: [node('sales', null, null, 'READ')],
          },
        },
        'GET /api/me/permissions/tables': () =>
          fail ? 'network' : { body: { workRole: null, items: [] } },
      },
    })
    await userEvent.click(await screen.findByRole('button', { name: 'salesを開く' }))
    expect(await screen.findByText(/読み込めませんでした。/)).toBeInTheDocument()
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'salesを閉じる' }))
    await userEvent.click(screen.getByRole('button', { name: 'salesを開く' }))
    expect(await screen.findByText('子がありません')).toBeInTheDocument()
    expect(calls.filter((c) => c.path.startsWith('/api/me/permissions/tables'))).toHaveLength(2)
  })

  it('作業ロールが無い・読めない', async () => {
    let fail = true
    renderApp('/me/permissions', {
      routes: {
        'GET /api/me/permissions/schemas': () =>
          fail ? { status: 500, body: {} } : { body: { workRole: null, items: [] } },
      },
    })
    expect(await screen.findByText('読み込めませんでした。')).toBeInTheDocument()
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'もう一度' }))
    expect(await screen.findByText(/作業ロールがありません。/)).toBeInTheDocument()
    expect(screen.getByText('対象がありません。')).toBeInTheDocument()
  })
})
