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
import { afterEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import {
  findHeading,
  normalUser,
  renderApp,
  session,
  type Call,
  type Handler,
  type Reply,
} from '../../test/harness'

const invitation = (id: number, over: Record<string, unknown> = {}) => ({
  invitationId: id,
  email: `user${id}@example.com`,
  language: 'ja',
  invitedBy: '管理 太郎',
  invitedAt: '2026-12-01T01:00:00Z',
  expiresAt: '2026-12-08T01:00:00Z',
  sendResult: 'SENT',
  expired: false,
  ...over,
})

const pageData = (over: Record<string, unknown> = {}) => ({
  items: [
    invitation(1),
    invitation(2, { language: 'en', invitedBy: '', sendResult: 'FAILED', expired: true }),
    invitation(3, { language: 'fr' }),
  ],
  page: 1,
  size: 20,
  total: 3,
  invitationEnabled: true,
  unavailableReasons: [],
  ...over,
})

const list = (data: unknown = pageData()): Record<string, Handler> => ({
  'GET /api/admin/invitations': { body: data },
})

const listCalls = (calls: { method: string; path: string }[]) =>
  calls.filter((c) => c.method === 'GET' && c.path.startsWith('/api/admin/invitations'))

/** 管理の API の本当の 403（apiClient が /api/admin/ の下の ACCESS_DENIED をシェルへ知らせる）。 */
const denied: Reply = { status: 403, body: { code: 'ACCESS_DENIED' } }

/** 403 の後のセッションの読み直し（管理者でなくなった利用者を返す）。 */
const refreshRoute: Record<string, Handler> = {
  'POST /api/auth/session/refresh': { body: session(normalUser) },
}

const refreshCalls = (calls: Call[]) =>
  calls.filter((c) => c.method === 'POST' && c.path === '/api/auth/session/refresh')

/**
 * シェルは 403 を受けた画面（window.location.pathname）が今の道と同じときだけ権限の無い表示に替えるため、
 * テストではブラウザの道を開く道に合わせる。
 */
const openAt = (path: string) => window.history.replaceState(null, '', path)
afterEach(() => window.history.replaceState(null, '', '/'))

/** シェルが権限の無い表示に替え、セッションを読み直したこと。画面は自分の知らせを重ねて出さない。 */
async function expectShellForbidden(calls: Call[]) {
  expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
  expect(screen.getAllByText('この画面を使う権限がありません')).toHaveLength(1)
  expect(await findHeading('利用者の招待')).toBeInTheDocument()
  await waitFor(() => expect(refreshCalls(calls)).toHaveLength(1))
  // 読み直したセッションは管理者でないので、管理のメニューも消える
  await waitFor(() =>
    expect(screen.queryByRole('link', { name: '利用者の招待' })).not.toBeInTheDocument(),
  )
  expect(screen.queryByText('招待中の人を読み込んでいます')).not.toBeInTheDocument()
  expect(screen.queryByText('招待中の人を読み込めませんでした。')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: '招待する' })).not.toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
}

describe('利用者の招待の一覧', () => {
  it('一覧の表示と a11y', async () => {
    const { container } = renderApp('/admin/invitations', { routes: list() })
    await findHeading('利用者の招待')
    expect(await screen.findByText('1〜3 件目 / 全 3 件（1 / 1 ページ）')).toBeInTheDocument()
    const table = screen.getByRole('table')
    expect(within(table).getByText('user1@example.com')).toBeInTheDocument()
    expect(within(table).getByText('日本語')).toBeInTheDocument()
    expect(within(table).getByText('English')).toBeInTheDocument()
    // 知らない言語はそのまま出す
    expect(within(table).getByText('fr')).toBeInTheDocument()
    expect(within(table).getByText('（不明）')).toBeInTheDocument()
    expect(within(table).getAllByText('送信済み').length).toBe(2)
    expect(within(table).getByText('送信に失敗')).toBeInTheDocument()
    expect(within(table).getByText('期限切れ')).toBeInTheDocument()
    expect(within(table).getAllByText('期限内').length).toBe(2)
    // 招待は使える（理由の知らせは出ない）
    expect(screen.queryByText(/招待を使えません/)).not.toBeInTheDocument()
    // 1 ページだけなので［前へ］［次へ］は押せない見た目
    expect(screen.getByRole('button', { name: '前へ' })).toHaveAttribute('aria-disabled', 'true')
    expect(screen.getByRole('button', { name: '次へ' })).toHaveAttribute('aria-disabled', 'true')
    expect(await axe(container)).toHaveNoViolations()
  })

  it('ページを送る・戻る', async () => {
    const { calls } = renderApp('/admin/invitations', {
      routes: {
        'GET /api/admin/invitations': (c) => {
          const page = Number(new URLSearchParams(c.path.split('?')[1]).get('page'))
          return {
            body: pageData({
              items: [invitation(page * 10)],
              page,
              size: 1,
              total: 2,
            }),
          }
        },
      },
    })
    expect(await screen.findByText('1〜1 件目 / 全 2 件（1 / 2 ページ）')).toBeInTheDocument()
    // 1 ページ目では「前へ」は何もしない
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    expect(screen.getByRole('button', { name: '前へ' })).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('2〜2 件目 / 全 2 件（2 / 2 ページ）')).toBeInTheDocument()
    expect(screen.getByText('user20@example.com')).toBeInTheDocument()
    // 押した「次へ」が押せなくなったので、一覧の見出しへフォーカスを移す
    const heading = screen.getByRole('heading', { name: '招待中の人' })
    await waitFor(() => expect(heading).toHaveFocus())
    // 最後のページでは「次へ」は何もしない
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    expect(await screen.findByText('1〜1 件目 / 全 2 件（1 / 2 ページ）')).toBeInTheDocument()
    await waitFor(() => expect(heading).toHaveFocus())
    expect(listCalls(calls).map((c) => c.path)).toEqual([
      '/api/admin/invitations?page=1',
      '/api/admin/invitations?page=2',
      '/api/admin/invitations?page=1',
    ])
  })

  it('空になったページは最後のページへ移る', async () => {
    const { calls } = renderApp('/admin/invitations', {
      routes: {
        'GET /api/admin/invitations': (c) => {
          const page = Number(new URLSearchParams(c.path.split('?')[1]).get('page'))
          if (page === 2) return { body: pageData({ items: [], page: 2, size: 2, total: 6 }) }
          return {
            body: pageData({ items: [invitation(page)], page, size: 2, total: 6 }),
          }
        },
      },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('user3@example.com')).toBeInTheDocument()
    expect(listCalls(calls).map((c) => c.path)).toEqual([
      '/api/admin/invitations?page=1',
      '/api/admin/invitations?page=2',
      '/api/admin/invitations?page=3',
    ])
  })

  it('招待中の人がいない・理由が1つ', async () => {
    renderApp('/admin/invitations', {
      routes: list(
        pageData({
          items: [],
          total: 0,
          invitationEnabled: false,
          unavailableReasons: ['SMTP_NOT_CONFIGURED'],
        }),
      ),
    })
    expect(
      await screen.findByText('招待中の人はいません。『招待する』から招待できます。'),
    ).toBeInTheDocument()
    expect(
      screen.getByText(
        '招待を使えません: メールの送り先が設定されていません。運用者に設定を依頼してください。',
      ),
    ).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('使えない理由が複数・知らない理由', async () => {
    renderApp('/admin/invitations', {
      routes: list(
        pageData({
          invitationEnabled: false,
          unavailableReasons: ['SMTP_NOT_CONFIGURED', 'BASE_URL_NOT_CONFIGURED', 'OTHER'],
        }),
      ),
    })
    expect(await screen.findByText('招待を使えません')).toBeInTheDocument()
    expect(
      screen.getByText('メールの送り先が設定されていません。運用者に設定を依頼してください。'),
    ).toBeInTheDocument()
    expect(
      screen.getByText(
        '招待のリンクに使うアプリの URL が設定されていません。運用者に設定を依頼してください。',
      ),
    ).toBeInTheDocument()
    // 知らない理由（OTHER）は項目にしない（知っている2つだけを並べる）
    const reasonList = screen
      .getByText('メールの送り先が設定されていません。運用者に設定を依頼してください。')
      .closest('ul') as HTMLElement
    expect(within(reasonList).getAllByRole('listitem')).toHaveLength(2)
    expect(screen.queryByText('OTHER')).not.toBeInTheDocument()
    expect(
      screen.queryByText('必要な設定が足りません。運用者に設定を確かめてもらってください。'),
    ).not.toBeInTheDocument()
  })

  it('知らない理由だけ', async () => {
    renderApp('/admin/invitations', {
      routes: list(pageData({ invitationEnabled: false, unavailableReasons: ['OTHER'] })),
    })
    expect(
      await screen.findByText('必要な設定が足りません。運用者に設定を確かめてもらってください。'),
    ).toBeInTheDocument()
  })

  it('読み込めない・もう一度読み込む', async () => {
    let fail = true
    renderApp('/admin/invitations', {
      routes: {
        'GET /api/admin/invitations': () =>
          fail ? { status: 500, body: {} } : { body: pageData() },
      },
    })
    expect(await screen.findByText('招待中の人を読み込めませんでした。')).toBeInTheDocument()
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'もう一度読み込む' }))
    expect(await screen.findByText('user1@example.com')).toBeInTheDocument()
    expect(screen.queryByText('招待中の人を読み込めませんでした。')).not.toBeInTheDocument()
  })

  it('一覧の 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、画面は失敗を出さない', async () => {
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { 'GET /api/admin/invitations': denied, ...refreshRoute },
    })
    await expectShellForbidden(calls)
    expect(listCalls(calls)).toHaveLength(1)
  })

  it('ACCESS_DENIED でない 403 は、ほかの失敗と同じく一覧の失敗を出す', async () => {
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { 'GET /api/admin/invitations': { status: 403, body: { code: 'FORBIDDEN' } } },
    })
    expect(await screen.findByText('招待中の人を読み込めませんでした。')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'もう一度読み込む' })).toBeInTheDocument()
    expect(screen.queryByText('招待中の人を読み込んでいます')).not.toBeInTheDocument()
    expect(listCalls(calls)).toHaveLength(1)
    // シェルが扱う code ではないので、権限の無い表示もセッションの読み直しも無い
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
  })
})

describe('利用者を招待する', () => {
  it('入力の確かめと送信（送れた）', async () => {
    const { container, calls } = renderApp('/admin/invitations', {
      routes: {
        ...list(),
        'POST /api/admin/invitations': { status: 201, body: { sendResult: 'SENT' } },
      },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog', { name: '利用者を招待する' })
    const email = within(dialog).getByLabelText('メールアドレス（必須）')
    await waitFor(() => expect(email).toHaveFocus())
    // 自分の言語が初期値
    expect(within(dialog).getByLabelText('日本語')).toBeChecked()
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    expect(within(dialog).getByText('メールアドレスを入れてください。')).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await userEvent.type(email, 'new@example.com')
    await userEvent.click(within(dialog).getByLabelText('English'))
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    expect(await screen.findByText('招待を送りました')).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.queryByRole('dialog', { name: '利用者を招待する' })).not.toBeInTheDocument(),
    )
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
      email: 'new@example.com',
      language: 'en',
    })
    // 招待の後に一覧を読み直す
    await waitFor(() => expect(listCalls(calls).length).toBe(2))
  })

  it.each([
    ['送った結果の無い 201', {}],
    ['送った結果が FAILED の 201', { sendResult: 'FAILED' }],
  ])('作れたが送れなかった（%s）', async (_, body) => {
    renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations': { status: 201, body } },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.type(within(dialog).getByLabelText('メールアドレス（必須）'), 'a@example.com')
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    expect(
      await screen.findByText(
        '招待は作りましたが、メールを送れませんでした。一覧から送り直せます。',
      ),
    ).toBeInTheDocument()
    // 知らせは閉じられる
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    expect(
      screen.queryByText('招待は作りましたが、メールを送れませんでした。一覧から送り直せます。'),
    ).not.toBeInTheDocument()
  })

  it('サーバーの誤りを出し分ける', async () => {
    let reply: Reply = { status: 400, body: { code: 'VALIDATION_FAILED' } }
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations': () => reply },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.type(within(dialog).getByLabelText('メールアドレス（必須）'), 'bad')
    const submit = () => userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    await submit()
    expect(
      await within(dialog).findByText('メールアドレスの形式が正しくありません。'),
    ).toBeInTheDocument()

    reply = { status: 409, body: { code: 'INVITATION_EMAIL_REGISTERED' } }
    await submit()
    expect(
      await within(dialog).findByText('このメールアドレスの利用者はすでに登録されています。'),
    ).toBeInTheDocument()

    reply = { status: 409, body: { code: 'INVITATION_ALREADY_PENDING' } }
    await submit()
    expect(
      await within(dialog).findByText('すでに招待中です。一覧から送り直してください。'),
    ).toBeInTheDocument()
    // 行の位置が分からなければ「一覧でこの招待を見る」は出さない
    expect(
      within(dialog).queryByRole('button', { name: '一覧でこの招待を見る' }),
    ).not.toBeInTheDocument()

    reply = {
      status: 409,
      body: { code: 'INVITATION_NOT_CONFIGURED', unavailableReasons: ['BASE_URL_NOT_CONFIGURED'] },
    }
    await submit()
    expect(
      await within(dialog).findByText(
        '招待を使えません: 招待のリンクに使うアプリの URL が設定されていません。運用者に設定を依頼してください。',
      ),
    ).toBeInTheDocument()

    reply = { status: 409, body: { code: 'INVITATION_NOT_CONFIGURED' } }
    await submit()
    expect(
      await within(dialog).findByText(
        '必要な設定が足りません。運用者に設定を確かめてもらってください。',
      ),
    ).toBeInTheDocument()

    reply = { status: 500, body: {} }
    await submit()
    expect(
      await within(dialog).findByText(
        'サーバーで問題が起きました。しばらくしてからやり直してください',
      ),
    ).toBeInTheDocument()

    reply = { status: 400, body: { code: 'SOMETHING' } }
    await submit()
    expect(
      await within(dialog).findByText(
        '操作を受け付けられませんでした。画面を読み込み直してからやり直してください',
      ),
    ).toBeInTheDocument()

    reply = 'network'
    await submit()
    expect(
      await within(dialog).findByText(
        'サーバーにつながりませんでした。通信の状態を確かめてからやり直してください',
      ),
    ).toBeInTheDocument()

    // ACCESS_DENIED でない 403（シェルが扱わない）は、ほかの失敗と同じくダイアログに失敗を出す
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await submit()
    expect(
      await within(dialog).findByText(
        '操作を受け付けられませんでした。画面を読み込み直してからやり直してください',
      ),
    ).toBeInTheDocument()
    expect(within(dialog).getByLabelText('メールアドレス（必須）')).toHaveFocus()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
  })

  it('すでに招待中なら、一覧でその招待の行へ移る', async () => {
    const { calls } = renderApp('/admin/invitations', {
      routes: {
        'GET /api/admin/invitations': (c) => {
          const page = Number(new URLSearchParams(c.path.split('?')[1]).get('page'))
          return {
            body: pageData({ items: [invitation(page * 10)], page, size: 1, total: 2 }),
          }
        },
        'POST /api/admin/invitations': {
          status: 409,
          body: { code: 'INVITATION_ALREADY_PENDING', invitationId: 20, page: 2 },
        },
      },
    })
    await screen.findByText('user10@example.com')
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.type(
      within(dialog).getByLabelText('メールアドレス（必須）'),
      'user20@example.com',
    )
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    await userEvent.click(
      await within(dialog).findByRole('button', { name: '一覧でこの招待を見る' }),
    )
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(await screen.findByText('user20@example.com')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('user20@example.com').closest('tr')).toHaveFocus())
    expect(listCalls(calls).at(-1)?.path).toBe('/api/admin/invitations?page=2')
  })

  it('やめると閉じて招待するへ戻る', async () => {
    renderApp('/admin/invitations', { routes: list() })
    await screen.findByText('user1@example.com')
    const open = screen.getByRole('button', { name: '招待する' })
    await userEvent.click(open)
    const dialog = await screen.findByRole('dialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    await waitFor(() => expect(open).toHaveFocus())
  })

  it('送っている間はもう一度押しても送らない', async () => {
    let release: () => void = () => {}
    const { calls } = renderApp('/admin/invitations', {
      routes: {
        ...list(),
        'POST /api/admin/invitations': { status: 201, body: { sendResult: 'SENT' } },
      },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.type(within(dialog).getByLabelText('メールアドレス（必須）'), 'new@example.com')
    // 招待の要求の応答を待たせる
    const original = globalThis.fetch
    globalThis.fetch = ((input: RequestInfo | URL, init?: RequestInit) =>
      new Promise<Response>((resolve) => {
        release = () => {
          globalThis.fetch = original
          resolve(original(input, init))
        }
      })) as typeof fetch
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    const sending = await within(dialog).findByRole('button', { name: '送信しています' })
    expect(sending).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(sending)
    // 送信中は［やめる］でも閉じない
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    release()
    expect(await screen.findByText('招待を送りました')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST')).toHaveLength(1)
  })

  it('招待の 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、ダイアログは失敗を出さない', async () => {
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations': denied, ...refreshRoute },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.type(within(dialog).getByLabelText('メールアドレス（必須）'), 'new@example.com')
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    await expectShellForbidden(calls)
    expect(
      calls.filter((c) => c.method === 'POST' && c.path === '/api/admin/invitations'),
    ).toHaveLength(1)
  })
})

describe('招待の送り直し', () => {
  it('送れた・送れなかった・誤り', async () => {
    let reply: Reply = { body: { sendResult: 'SENT' } }
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations/1/resend': () => reply },
    })
    await screen.findByText('user1@example.com')
    const resend = () =>
      userEvent.click(screen.getByRole('button', { name: 'user1@example.com への招待を送り直す' }))
    await resend()
    expect(await screen.findByText('招待を送り直しました')).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/invitations/1/resend').length).toBe(1)

    reply = { body: { sendResult: 'FAILED' } }
    await resend()
    expect(
      await screen.findByText(
        '招待を送り直しましたが、メールを送れませんでした。もう一度送り直せます。',
      ),
    ).toBeInTheDocument()

    reply = { status: 404, body: { code: 'INVITATION_NOT_FOUND' } }
    await resend()
    expect(
      await screen.findByText(
        'この招待は見つかりません。ほかの管理者が取り消したか、登録が完了した可能性があります。',
      ),
    ).toBeInTheDocument()

    reply = { status: 500, body: {} }
    await resend()
    expect(
      await screen.findByText('サーバーで問題が起きました。しばらくしてからやり直してください'),
    ).toBeInTheDocument()

    reply = 'network'
    await resend()
    expect(
      await screen.findByText(
        'サーバーにつながりませんでした。通信の状態を確かめてからやり直してください',
      ),
    ).toBeInTheDocument()

    // ACCESS_DENIED でない 403（シェルが扱わない）は、ほかの失敗と同じく知らせる
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await resend()
    expect(
      await screen.findByText(
        '操作を受け付けられませんでした。画面を読み込み直してからやり直してください',
      ),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/invitations/1/resend').length).toBe(6)
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
    // 送り直しのたびに一覧を読み直す
    await waitFor(() => expect(listCalls(calls).length).toBe(7))
  })

  it('送り直しの 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、画面は失敗を出さない', async () => {
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations/1/resend': denied, ...refreshRoute },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(
      screen.getByRole('button', { name: 'user1@example.com への招待を送り直す' }),
    )
    await expectShellForbidden(calls)
  })

  it('送り直しの間は他の行の送り直しを受け付けない', async () => {
    let release: (r: Reply) => void = () => {}
    const { calls } = renderApp('/admin/invitations', {
      routes: {
        ...list(),
        'POST /api/admin/invitations/1/resend': { body: { sendResult: 'SENT' } },
      },
    })
    await screen.findByText('user1@example.com')
    // 応答を待たせる fetch に差し替える
    const original = globalThis.fetch
    globalThis.fetch = ((input: RequestInfo | URL, init?: RequestInit) =>
      new Promise<Response>((resolve) => {
        release = () => {
          globalThis.fetch = original
          resolve(original(input, init))
        }
      })) as typeof fetch
    await userEvent.click(
      screen.getByRole('button', { name: 'user1@example.com への招待を送り直す' }),
    )
    expect(
      await screen.findByRole('button', { name: 'user1@example.com への招待を送信しています' }),
    ).toBeInTheDocument()
    await userEvent.click(
      screen.getByRole('button', { name: 'user2@example.com への招待を送り直す' }),
    )
    release({})
    expect(await screen.findByText('招待を送り直しました')).toBeInTheDocument()
    expect(calls.some((c) => c.path === '/api/admin/invitations/2/resend')).toBe(false)
  })
})

describe('招待の取り消し', () => {
  it('確かめてから取り消す・やめる', async () => {
    const { calls, container } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations/2/cancel': { status: 204 } },
    })
    await screen.findByText('user2@example.com')
    const cancelButton = screen.getByRole('button', {
      name: 'user2@example.com への招待を取り消す',
    })
    await userEvent.click(cancelButton)
    let dialog = await screen.findByRole('alertdialog', { name: '招待を取り消しますか' })
    expect(
      within(dialog).getByText(
        'user2@example.com への招待を取り消します。取り消すと、招待メールのリンクは使えなくなります。',
      ),
    ).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(calls.some((c) => c.path.endsWith('/cancel'))).toBe(false)

    await userEvent.click(cancelButton)
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '取り消す' }))
    expect(await screen.findByText('招待を取り消しました')).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/invitations/2/cancel').length).toBe(1)
    await waitFor(() => expect(listCalls(calls).length).toBe(2))
  })

  it('取り消せない', async () => {
    let reply: Reply = { status: 404, body: { code: 'INVITATION_NOT_FOUND' } }
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations/1/cancel': () => reply },
    })
    await screen.findByText('user1@example.com')
    const cancelOnce = async () => {
      await userEvent.click(
        screen.getByRole('button', { name: 'user1@example.com への招待を取り消す' }),
      )
      const dialog = await screen.findByRole('alertdialog')
      await userEvent.click(within(dialog).getByRole('button', { name: '取り消す' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    }
    await cancelOnce()
    expect(
      await screen.findByText(
        'この招待は見つかりません。ほかの管理者が取り消したか、登録が完了した可能性があります。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))

    reply = 'network'
    await cancelOnce()
    expect(
      await screen.findByText(
        'サーバーにつながりませんでした。通信の状態を確かめてからやり直してください',
      ),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))

    // ACCESS_DENIED でない 403（シェルが扱わない）は、ほかの失敗と同じく知らせる
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await cancelOnce()
    expect(
      await screen.findByText(
        '操作を受け付けられませんでした。画面を読み込み直してからやり直してください',
      ),
    ).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
  })

  it('取り消しの 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、画面は失敗を出さない', async () => {
    openAt('/admin/invitations')
    const { calls } = renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations/1/cancel': denied, ...refreshRoute },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(
      screen.getByRole('button', { name: 'user1@example.com への招待を取り消す' }),
    )
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '取り消す' }))
    await expectShellForbidden(calls)
  })

  it('取り消せたら前の失敗の知らせを消す', async () => {
    let reply: Reply = { status: 500, body: {} }
    renderApp('/admin/invitations', {
      routes: { ...list(), 'POST /api/admin/invitations/1/cancel': () => reply },
    })
    await screen.findByText('user1@example.com')
    const cancelOnce = async () => {
      await userEvent.click(
        screen.getByRole('button', { name: 'user1@example.com への招待を取り消す' }),
      )
      const dialog = await screen.findByRole('alertdialog')
      await userEvent.click(within(dialog).getByRole('button', { name: '取り消す' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    }
    await cancelOnce()
    expect(
      await screen.findByText('サーバーで問題が起きました。しばらくしてからやり直してください'),
    ).toBeInTheDocument()
    reply = { status: 204 }
    await cancelOnce()
    expect(await screen.findByText('招待を取り消しました')).toBeInTheDocument()
    expect(
      screen.queryByText('サーバーで問題が起きました。しばらくしてからやり直してください'),
    ).not.toBeInTheDocument()
  })

  it('招待を送れたら前の失敗の知らせを消す', async () => {
    renderApp('/admin/invitations', {
      routes: {
        ...list(),
        'POST /api/admin/invitations/1/resend': 'network',
        'POST /api/admin/invitations': { status: 201, body: { sendResult: 'SENT' } },
      },
    })
    await screen.findByText('user1@example.com')
    await userEvent.click(
      screen.getByRole('button', { name: 'user1@example.com への招待を送り直す' }),
    )
    const failure = 'サーバーにつながりませんでした。通信の状態を確かめてからやり直してください'
    expect(await screen.findByText(failure)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '招待する' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.type(within(dialog).getByLabelText('メールアドレス（必須）'), 'new@example.com')
    await userEvent.click(within(dialog).getByRole('button', { name: '招待する' }))
    expect(await screen.findByText('招待を送りました')).toBeInTheDocument()
    expect(screen.queryByText(failure)).not.toBeInTheDocument()
  })
})
