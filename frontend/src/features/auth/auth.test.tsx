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

import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { findHeading, normalUser, renderApp, session } from '../../test/harness'

describe('振り分けとログイン', () => {
  it('未ログインではログインへ移り、空の送信は止める', async () => {
    const { container, calls } = renderApp('/admin/users', { session: null })
    await findHeading('ログイン')
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(screen.getByText('メールアドレスを入力してください')).toBeInTheDocument()
    expect(screen.getByText('パスワードを入力してください')).toBeInTheDocument()
    expect(calls.some((c) => c.path === '/api/auth/login')).toBe(false)
    expect(await axe(container)).toHaveNoViolations()
  })

  it('失敗の文を出し、パスワードを空にする', async () => {
    renderApp('/login', {
      session: null,
      routes: { 'POST /api/auth/login': { status: 401, body: { code: 'AUTHENTICATION_FAILED' } } },
    })
    await userEvent.type(await screen.findByLabelText('メールアドレス'), 'a@example.com')
    await userEvent.type(screen.getByLabelText('パスワード'), 'wrong')
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(
      await screen.findByText('メールアドレスまたはパスワードが正しくありません'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('パスワード')).toHaveValue('')
  })

  it('通信の失敗とほかの失敗は別の文', async () => {
    renderApp('/login', { session: null, routes: { 'POST /api/auth/login': 'network' } })
    await userEvent.type(await screen.findByLabelText('メールアドレス'), 'a@example.com')
    await userEvent.type(screen.getByLabelText('パスワード'), 'x')
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(await screen.findByText(/ログインできませんでした/)).toBeInTheDocument()
  })

  it('成功したらホームへ移る', async () => {
    renderApp('/login', {
      session: null,
      routes: { 'POST /api/auth/login': { body: session(normalUser) } },
    })
    await userEvent.type(await screen.findByLabelText('メールアドレス'), 'user@example.com')
    await userEvent.type(screen.getByLabelText('パスワード'), 'pw')
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(await findHeading('ホーム')).toBeInTheDocument()
  })

  it('言語を切り替える', async () => {
    renderApp('/login', { session: null })
    await userEvent.click(await screen.findByRole('button', { name: 'English' }))
    expect(await findHeading('Sign in')).toBeInTheDocument()
    expect(document.documentElement.lang).toBe('en')
    expect(JSON.parse(localStorage.getItem('mastersmith.display-settings') ?? '{}').language).toBe(
      'en',
    )
  })
})

describe('シェル', () => {
  it('管理者のホームと管理のカード', async () => {
    const { container } = renderApp('/')
    await findHeading('ホーム')
    expect(await screen.findByText('業務のメニューが設定されていません。')).toBeInTheDocument()
    expect(screen.getAllByText('利用者の管理').length).toBeGreaterThan(0)
    expect(await screen.findByText('作業ロール: 営業')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
  })

  it('業務のメニューの木とカード', async () => {
    renderApp('/tables?schema=s&table=t&item=0.0', {
      routes: {
        'GET /api/me/navigation': {
          body: {
            items: [
              {
                id: '0',
                label: { ja: '基本', en: 'Basic' },
                icon: 'folder',
                table: null,
                tableKind: null,
                navigable: false,
                items: [
                  {
                    id: '0.0',
                    label: { ja: '<script>x</script>', en: null },
                    icon: null,
                    table: { schemaName: 's', tableName: 't' },
                    tableKind: 'TABLE',
                    navigable: true,
                    items: [],
                  },
                ],
              },
            ],
            emptyReason: null,
          },
        },
        'POST /api/tables/definition': { status: 403, body: { code: 'ACCESS_DENIED' } },
      },
    })
    expect(await screen.findByRole('link', { name: '<script>x</script>' })).toHaveAttribute(
      'aria-current',
      'page',
    )
    expect(
      await findHeading('このテーブルを見る権限がありません。作業ロールを確かめてください。'),
    ).toBeInTheDocument()
    expect(JSON.parse(sessionStorage.getItem('mastersmith.nav.expanded') ?? '[]')).toContain(
      'biz:0',
    )
  })

  it('管理者でない人の管理の道と、見つからない道', async () => {
    renderApp('/admin/users', { session: session(normalUser) })
    expect(await findHeading('利用者の管理')).toBeInTheDocument()
    expect(screen.getByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(screen.queryByText('管理', { selector: 'h2' })).toBeNull()
  })

  it('見つからない', async () => {
    renderApp('/no-such')
    expect(await findHeading('ページが見つかりません')).toBeInTheDocument()
  })

  it('印の無いログアウトはホームへ', async () => {
    renderApp('/logout')
    expect(await findHeading('ホーム')).toBeInTheDocument()
  })

  it('作業ロールを切り替える', async () => {
    const { calls } = renderApp('/', { routes: { 'PUT /api/me/work-role': { status: 204 } } })
    await userEvent.click(await screen.findByRole('button', { name: '作業ロール: 営業' }))
    await userEvent.click(await screen.findByText('閲覧'))
    await waitFor(() =>
      expect(calls.some((c) => c.method === 'PUT' && c.path === '/api/me/work-role')).toBe(true),
    )
    expect(await screen.findByText('作業ロールを閲覧に切り替えました')).toBeInTheDocument()
  })

  it('作業ロールの切り替えの拒否', async () => {
    renderApp('/', {
      routes: { 'PUT /api/me/work-role': { status: 409, body: { code: 'ROLE_NOT_ASSIGNED' } } },
    })
    await userEvent.click(await screen.findByRole('button', { name: '作業ロール: 営業' }))
    await userEvent.click(await screen.findByText('閲覧'))
    expect(await screen.findByText(/作業ロールを切り替えられませんでした/)).toBeInTheDocument()
  })
})

describe('登録', () => {
  it('使えないリンク', async () => {
    renderApp('/register', {
      session: null,
      routes: {
        'POST /api/registration/verify': {
          status: 404,
          body: { code: 'REGISTRATION_LINK_INVALID' },
        },
      },
    })
    expect(await screen.findByText(/このリンクは使えません/)).toBeInTheDocument()
  })

  it('確かめ・フォームの誤り・完了', async () => {
    const { calls } = renderApp('/register#token=abc', {
      session: null,
      routes: {
        'POST /api/registration/verify': { body: { email: 'new@example.com', language: 'en' } },
        'POST /api/registration/complete': { status: 204 },
      },
    })
    expect(await findHeading('Complete your registration')).toBeInTheDocument()
    const name = await screen.findByLabelText(/^Name/)
    expect(name).toHaveValue('new@example.com')
    await userEvent.type(screen.getByLabelText('Password', { exact: true }), 'short')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    expect(screen.getByText('Enter a password of at least 12 characters')).toBeInTheDocument()
    await userEvent.clear(screen.getByLabelText('Password', { exact: true }))
    await userEvent.type(screen.getByLabelText('Password', { exact: true }), 'long-password-123')
    await userEvent.type(screen.getByLabelText('Password (confirmation)'), 'long-password-123')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    expect(
      await screen.findByText('Registration is complete. Log in with the password you set.'),
    ).toBeInTheDocument()
    expect(calls.find((c) => c.path === '/api/registration/complete')?.body).toMatchObject({
      token: 'abc',
      language: 'en',
    })
  })

  it('ログイン中に開いた', async () => {
    renderApp('/register', { routes: { 'POST /api/auth/session/logout': { status: 204 } } })
    expect(await screen.findByText(/ログインしたままです/)).toBeInTheDocument()
  })
})
