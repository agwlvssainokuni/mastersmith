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

import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { findHeading, normalUser, renderApp, session, type Handler } from '../../test/harness'

const FAILED = 'メールアドレスまたはパスワードが正しくありません'
const ERROR = 'ログインできませんでした。しばらくしてから、もう一度お試しください'

async function fillLogin(email: string, password: string) {
  await userEvent.type(await screen.findByLabelText('メールアドレス'), email)
  await userEvent.type(screen.getByLabelText('パスワード'), password)
  await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
}

describe('振り分けとログイン', () => {
  it('未ログインではログインへ移り、空の送信は止める', async () => {
    const { container, calls } = renderApp('/admin/users', { session: null })
    await findHeading('ログイン')
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(screen.getByText('メールアドレスを入力してください')).toBeInTheDocument()
    expect(screen.getByText('パスワードを入力してください')).toBeInTheDocument()
    expect(screen.getByLabelText('メールアドレス')).toHaveFocus()
    expect(calls.some((c) => c.path === '/api/auth/login')).toBe(false)
    expect(await axe(container)).toHaveNoViolations()
  })

  it('空白だけのメールアドレスは入力なしとし、パスワードだけ空でも送らない', async () => {
    const { calls } = renderApp('/login', { session: null })
    await userEvent.type(await screen.findByLabelText('メールアドレス'), '   ')
    await userEvent.type(screen.getByLabelText('パスワード'), 'x')
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(screen.getByText('メールアドレスを入力してください')).toBeInTheDocument()
    expect(screen.queryByText('パスワードを入力してください')).toBeNull()
    await userEvent.clear(screen.getByLabelText('メールアドレス'))
    await userEvent.type(screen.getByLabelText('メールアドレス'), 'a@example.com')
    await userEvent.clear(screen.getByLabelText('パスワード'))
    await userEvent.click(screen.getByRole('button', { name: 'ログイン' }))
    expect(screen.queryByText('メールアドレスを入力してください')).toBeNull()
    expect(screen.getByText('パスワードを入力してください')).toBeInTheDocument()
    expect(screen.getByLabelText('パスワード')).toHaveFocus()
    expect(calls.some((c) => c.path === '/api/auth/login')).toBe(false)
  })

  it('失敗の文を出し、パスワードを空にする', async () => {
    renderApp('/login', {
      session: null,
      routes: { 'POST /api/auth/login': { status: 401, body: { code: 'AUTHENTICATION_FAILED' } } },
    })
    await fillLogin('a@example.com', 'wrong')
    expect(await screen.findByText(FAILED)).toBeInTheDocument()
    expect(screen.queryByText(ERROR)).toBeNull()
    expect(screen.getByLabelText('パスワード')).toHaveValue('')
    expect(screen.getByLabelText('メールアドレス')).toHaveValue('a@example.com')
  })

  it.each<[string, Handler]>([
    ['通信の失敗', 'network'],
    ['500', { status: 500, body: {} }],
    ['401 でも AUTHENTICATION_FAILED でない', { status: 401, body: { code: 'OTHER' } }],
    ['429', { status: 429, body: { code: 'TOO_MANY_REQUESTS' } }],
  ])('通信の失敗とほかの失敗は別の文（%s）', async (_name, reply) => {
    renderApp('/login', { session: null, routes: { 'POST /api/auth/login': reply } })
    await fillLogin('a@example.com', 'x')
    expect(await screen.findByText(ERROR)).toBeInTheDocument()
    expect(screen.queryByText(FAILED)).toBeNull()
    expect(screen.getByLabelText('パスワード')).toHaveValue('')
  })

  it('成功したらホームへ移る', async () => {
    const { calls } = renderApp('/login', {
      session: null,
      routes: { 'POST /api/auth/login': { body: session(normalUser) } },
    })
    await fillLogin('user@example.com', 'pw')
    expect(await findHeading('ホーム')).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/auth/login').map((c) => c.body)).toEqual([
      { email: 'user@example.com', password: 'pw' },
    ])
    // ログインした人の名前でシェルを出す
    expect(screen.getByRole('button', { name: /一般 花子のメニュー$/ })).toBeInTheDocument()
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
    expect(await screen.findByText('作業ロールを閲覧に切り替えました')).toBeInTheDocument()
    expect(
      calls.filter((c) => c.method === 'PUT' && c.path === '/api/me/work-role').map((c) => c.body),
    ).toEqual([{ roleId: 2 }])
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
    const { container, calls } = renderApp('/register#token=abc', {
      session: null,
      routes: {
        'POST /api/registration/verify': { body: { email: 'new@example.com', language: 'en' } },
        'POST /api/registration/complete': { status: 204 },
      },
    })
    expect(await findHeading('Complete your registration')).toBeInTheDocument()
    const name = await screen.findByLabelText(/^Name/)
    expect(name).toHaveValue('new@example.com')
    expect(calls.find((c) => c.path === '/api/registration/verify')?.body).toEqual({
      token: 'abc',
    })
    expect(await axe(container)).toHaveNoViolations()
    const completes = () => calls.filter((c) => c.path === '/api/registration/complete')
    // 11 文字は短い
    await userEvent.type(screen.getByLabelText('Password', { exact: true }), 'short-pw-11')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    expect(screen.getByText('Enter a password of at least 12 characters')).toBeInTheDocument()
    expect(completes()).toHaveLength(0)
    // 12 文字でも確かめが違えば送らない
    await userEvent.clear(screen.getByLabelText('Password', { exact: true }))
    await userEvent.type(screen.getByLabelText('Password', { exact: true }), 'long-pass-12')
    await userEvent.type(screen.getByLabelText('Password (confirmation)'), 'long-pass-13')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    expect(screen.queryByText('Enter a password of at least 12 characters')).toBeNull()
    expect(screen.getByText('The passwords do not match')).toBeInTheDocument()
    expect(completes()).toHaveLength(0)
    await userEvent.clear(screen.getByLabelText('Password (confirmation)'))
    await userEvent.type(screen.getByLabelText('Password (confirmation)'), 'long-pass-12')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    // 完了するとログインの画面へ移り、メールアドレスを入れておく
    expect(
      await screen.findByText('Registration is complete. Log in with the password you set.'),
    ).toBeInTheDocument()
    expect(await findHeading('Sign in')).toBeInTheDocument()
    expect(screen.getByLabelText('Email address')).toHaveValue('new@example.com')
    expect(completes().map((c) => c.body)).toEqual([
      {
        token: 'abc',
        displayName: 'new@example.com',
        password: 'long-pass-12',
        passwordConfirmation: 'long-pass-12',
        language: 'en',
        theme: 'system',
        fontSize: 'md',
      },
    ])
  })

  it('ログイン中に開いた', async () => {
    const { calls } = renderApp('/register', {
      routes: { 'POST /api/auth/session/logout': { status: 204 } },
    })
    expect(await screen.findByText(/ログインしたままです/)).toBeInTheDocument()
    // ログアウトして続けると、リンクを確かめる（ここではトークンが無いので使えないリンク）
    await userEvent.click(screen.getByRole('button', { name: 'ログアウトして続ける' }))
    expect(await screen.findByText(/このリンクは使えません/)).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/auth/session/logout')).toHaveLength(1)
    expect(calls.some((c) => c.path === '/api/registration/verify')).toBe(false)
  })
})
