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
import { afterEach, describe, expect, it, vi } from 'vitest'
import { findHeading, renderApp, type Call, type Reply } from '../../test/harness'

const completeCalls = (calls: Call[]) =>
  calls.filter((c) => c.path === '/api/registration/complete')

describe('登録の完了の後のログインの画面', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('ブラウザの言語が ja でも、招待の言語 en で保存した値でログインの画面を描く（UI-061・UI-176）', async () => {
    vi.spyOn(navigator, 'languages', 'get').mockReturnValue(['ja-JP'])
    localStorage.setItem(
      'mastersmith.display-settings',
      JSON.stringify({ language: 'ja', theme: 'system', fontSize: 'md' }),
    )
    const { calls } = renderApp('/register#token=abc', {
      session: null,
      routes: {
        'POST /api/registration/verify': { body: { email: 'new@example.com', language: 'en' } },
        'POST /api/registration/complete': { status: 204 },
      },
    })
    expect(await findHeading('Complete your registration')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('radio', { name: 'Large' }))
    await userEvent.type(screen.getByLabelText('Password', { exact: true }), 'long-password-123')
    await userEvent.type(screen.getByLabelText('Password (confirmation)'), 'long-password-123')
    await userEvent.click(screen.getByRole('button', { name: 'Complete registration' }))
    expect(await findHeading('Sign in')).toBeInTheDocument()
    expect(
      screen.getByText('Registration is complete. Log in with the password you set.'),
    ).toBeInTheDocument()
    // 送った本文（表示名は既定のメールアドレス、テーマは触っていないので system）
    expect(completeCalls(calls).map((c) => c.body)).toEqual([
      {
        token: 'abc',
        displayName: 'new@example.com',
        password: 'long-password-123',
        passwordConfirmation: 'long-password-123',
        language: 'en',
        theme: 'system',
        fontSize: 'lg',
      },
    ])
    // ログインの画面へメールアドレスを渡す
    expect(screen.getByRole('textbox', { name: /Email/ })).toHaveValue('new@example.com')
    // 登録の画面の見本（preview）が外れた後も、保存した言語と文字の大きさのまま
    await waitFor(() => expect(document.documentElement.lang).toBe('en'))
    expect(await findHeading('Sign in')).toBeInTheDocument()
    expect(JSON.parse(localStorage.getItem('mastersmith.display-settings') ?? '{}')).toMatchObject({
      language: 'en',
      fontSize: 'lg',
    })
    expect(localStorage.getItem('design-system-font-size')).toBe('lg')
  })
})

describe('登録の完了の失敗', () => {
  const open = (complete: Reply) =>
    renderApp('/register#token=abc', {
      session: null,
      routes: {
        'POST /api/registration/verify': { body: { email: 'new@example.com', language: 'ja' } },
        'POST /api/registration/complete': complete,
      },
    })

  const fillAndSubmit = async () => {
    await userEvent.type(
      await screen.findByLabelText('パスワード', { exact: true }),
      'long-password-123',
    )
    await userEvent.type(screen.getByLabelText('パスワード（確かめ）'), 'long-password-123')
    await userEvent.click(screen.getByRole('button', { name: '登録を完了する' }))
  }

  it('入力の誤りでは登録の完了を送らない', async () => {
    const { calls } = open({ status: 204 })
    await screen.findByLabelText('パスワード', { exact: true })
    await userEvent.click(screen.getByRole('button', { name: '登録を完了する' }))
    expect(screen.getByLabelText('パスワード', { exact: true })).toHaveFocus()
    expect(completeCalls(calls)).toHaveLength(0)
  })

  it('使えないリンク（404 REGISTRATION_LINK_INVALID）は入力をやめ、ログインの画面へのリンクを出す', async () => {
    const { calls } = open({ status: 404, body: { code: 'REGISTRATION_LINK_INVALID' } })
    await fillAndSubmit()
    expect(await screen.findByText(/このリンクは使えません/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'ログインの画面へ' })).toHaveAttribute('href', '/login')
    expect(screen.queryByLabelText('パスワード', { exact: true })).not.toBeInTheDocument()
    expect(screen.queryByText(/登録できませんでした/)).not.toBeInTheDocument()
    expect(completeCalls(calls)).toHaveLength(1)
  })

  it.each<[string, Reply, string]>([
    [
      '400 VALIDATION_FAILED',
      { status: 400, body: { code: 'VALIDATION_FAILED' } },
      '入力を確かめてください。直しても登録できないときは、招待した管理者に連絡してください。',
    ],
    [
      '500',
      { status: 500, body: {} },
      '登録できませんでした。しばらくしてから、もう一度お試しください。',
    ],
    [
      '404（ほかの code）',
      { status: 404, body: { code: 'NOT_FOUND' } },
      '登録できませんでした。しばらくしてから、もう一度お試しください。',
    ],
    ['通信の失敗', 'network', '登録できませんでした。しばらくしてから、もう一度お試しください。'],
  ])('%s は画面にとどまって知らせ、表示の設定を保存しない', async (_, reply, message) => {
    const { calls } = open(reply)
    await fillAndSubmit()
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '登録を完了する', level: 1 })).toBeInTheDocument()
    // 入力は残る（もう一度送れる）
    expect(screen.getByLabelText('パスワード', { exact: true })).toHaveValue('long-password-123')
    expect(screen.getByRole('button', { name: '登録を完了する' })).not.toHaveAttribute(
      'aria-disabled',
      'true',
    )
    expect(completeCalls(calls)).toHaveLength(1)
    expect(JSON.parse(localStorage.getItem('mastersmith.display-settings') ?? '{}')).toEqual({
      language: 'ja',
    })
  })
})
