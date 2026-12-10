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
import { holdFetch } from '../../shared/admin/testHelpers'
import {
  findHeading,
  normalUser,
  renderApp,
  session,
  type Call,
  type Handler,
} from '../../test/harness'

const user = (userId: number, extra: Record<string, unknown> = {}) => ({
  userId,
  email: `u${userId}@example.com`,
  displayName: `利用者 ${userId}`,
  language: 'ja',
  admin: false,
  suspended: false,
  locked: false,
  lockedUntil: null,
  resettable: false,
  registeredAt: '2026-04-01T00:00:00Z',
  self: false,
  ...extra,
})

const rows = [
  user(1, { email: 'admin@example.com', displayName: '管理 太郎', admin: true, self: true }),
  // ロックの期限が今日なら時刻だけ、ほかの日なら日付も出す
  user(2, { locked: true, lockedUntil: new Date().toISOString(), resettable: true }),
  user(3, { suspended: true, admin: true, locked: true, lockedUntil: '2026-04-02T03:04:00Z' }),
  user(4, { admin: true, language: 'xx' }),
]

const listPage = (page = 1, total = 25) => ({ items: rows, page, size: 20, total })

const routes = (extra: Record<string, Handler> = {}): Record<string, Handler> => ({
  'GET /api/admin/users': (c) => {
    const page = Number(new URLSearchParams(c.path.split('?')[1]).get('page') ?? '1')
    return { body: listPage(page) }
  },
  ...extra,
})

const listCalls = (calls: { method: string; path: string }[]) =>
  calls.filter((c) => c.method === 'GET' && c.path.startsWith('/api/admin/users?'))

const refreshCalls = (calls: Call[]) =>
  calls.filter((c) => c.method === 'POST' && c.path === '/api/auth/session/refresh')

/** シェルの「権限が無い」の扱いは今の道（window.location）で決まるので、開く道に合わせる。 */
function atAdminUsers() {
  window.history.replaceState(null, '', '/admin/users')
}

afterEach(() => {
  window.history.replaceState(null, '', '/')
})

async function openMenu(name: string) {
  await userEvent.click(await screen.findByRole('button', { name: new RegExp(`^操作: ${name}`) }))
}

describe('利用者の管理', () => {
  it('一覧・印・ページ・検索', async () => {
    const { container, calls } = renderApp('/admin/users', { routes: routes() })
    await findHeading('利用者の管理')
    expect(await screen.findByText('1〜4 件目 / 全 25 件')).toBeInTheDocument()
    expect(screen.getByText('1 / 2ページ（全25件）')).toBeInTheDocument()
    expect(screen.getByText('あなた')).toBeInTheDocument()
    expect(screen.getByText('利用停止')).toBeInTheDocument()
    expect(screen.getAllByText('ロック中').length).toBe(2)
    expect(screen.getByText(/^\d{2}:\d{2} \S+ まで$/)).toBeInTheDocument()
    expect(screen.getByText(/^2026-04-02 12:04 \S+ まで$/)).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    // ページ送り
    // 1 ページ目の「前へ」は送らない
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('2 / 2ページ（全25件）')).toBeInTheDocument()
    expect(listCalls(calls).map((c) => c.path)).toEqual([
      '/api/admin/users?page=1',
      '/api/admin/users?page=2',
    ])
    // 検索（長すぎる文字・送信・クリア）
    const box = screen.getByRole('textbox', { name: /検索/ })
    await userEvent.click(box)
    await userEvent.paste('あ'.repeat(255))
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    expect(await screen.findByText('検索の文字は 254 文字までにしてください。')).toBeInTheDocument()
    // 長すぎる検索は送らない
    expect(listCalls(calls).length).toBe(2)
    await userEvent.clear(box)
    await userEvent.type(box, '  太郎 ')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    await waitFor(() =>
      expect(listCalls(calls).at(-1)?.path).toBe('/api/admin/users?page=1&q=%E5%A4%AA%E9%83%8E'),
    )
    await userEvent.click(screen.getByRole('button', { name: '検索を消す' }))
    await waitFor(() => expect(listCalls(calls).at(-1)?.path).toBe('/api/admin/users?page=1'))
    expect(box).toHaveValue('')
  })

  it('空の一覧・当たらない検索・誤った検索', async () => {
    let reply: unknown = { body: { items: [], page: 1, size: 20, total: 0 } }
    renderApp('/admin/users', { routes: { 'GET /api/admin/users': () => reply as never } })
    expect(await screen.findByText('全 0 件')).toBeInTheDocument()
    expect(screen.getByText('このページに利用者はいません。')).toBeInTheDocument()
    await userEvent.type(screen.getByRole('textbox', { name: /検索/ }), 'zzz')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    expect(await screen.findByText(/「zzz」に当たる利用者はいません。/)).toBeInTheDocument()
    reply = { status: 400, body: { code: 'VALIDATION_FAILED' } }
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    expect(await screen.findByText('検索の文字が正しくありません。')).toBeInTheDocument()
  })

  it('ページの外を開いたら最後のページへ戻る', async () => {
    const { calls } = renderApp('/admin/users', {
      routes: {
        'GET /api/admin/users': (c) =>
          c.path.includes('page=2')
            ? { body: { items: [], page: 2, size: 20, total: 3 } }
            : { body: { items: rows, page: 1, size: 20, total: 21 } },
      },
    })
    await screen.findByText('1〜4 件目 / 全 21 件')
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    await waitFor(() =>
      expect(listCalls(calls).map((c) => c.path)).toEqual([
        '/api/admin/users?page=1',
        '/api/admin/users?page=2',
        '/api/admin/users?page=1',
      ]),
    )
  })

  it('読み込めない', async () => {
    let fail = true
    renderApp('/admin/users', {
      routes: {
        'GET /api/admin/users': () => (fail ? 'network' : { body: listPage() }),
      },
    })
    expect(await screen.findByText(/利用者の一覧を読み込めませんでした。/)).toBeInTheDocument()
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'もう一度読み込む' }))
    expect(await screen.findByText('1〜4 件目 / 全 25 件')).toBeInTheDocument()
  })

  it('印を付ける・外す・止める・解く・ロックを解除する', async () => {
    const { calls } = renderApp('/admin/users', {
      routes: routes({
        'POST /api/admin/users/2/grant-admin': { status: 204 },
        'POST /api/admin/users/2/suspend': { status: 204 },
        'POST /api/admin/users/2/reset-login-failures': { status: 204 },
        'POST /api/admin/users/3/resume': { status: 204 },
        'POST /api/admin/users/4/revoke-admin': { status: 204 },
      }),
    })
    await screen.findByText('1〜4 件目 / 全 25 件')
    // 自分自身の印は外せず、止められない
    await openMenu('管理 太郎')
    expect(await screen.findByText('自分自身の印は外せません')).toBeInTheDocument()
    expect(screen.getByText('自分自身は止められません')).toBeInTheDocument()
    // 理由を出した項目は押せない
    expect(screen.getByRole('menuitem', { name: /管理者の印を外す/ })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
    expect(screen.getByRole('menuitem', { name: /利用を止める/ })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
    await userEvent.keyboard('{Escape}')

    const steps: [string, string, string, string, string][] = [
      [
        '利用者 2',
        '管理者の印を付ける',
        '印を付ける',
        '利用者 2さんに管理者の印を付けました',
        'grant-admin',
      ],
      ['利用者 2', '利用を止める', '止める', '利用者 2さんの利用を止めました', 'suspend'],
      [
        '利用者 2',
        'ロックを解除（失敗回数を戻す）',
        'ロックを解除',
        '利用者 2さんのロックを解除しました',
        'reset-login-failures',
      ],
      ['利用者 3', '停止を解く', '停止を解く', '利用者 3さんの停止を解きました', 'resume'],
      [
        '利用者 4',
        '管理者の印を外す',
        '印を外す',
        '利用者 4さんの管理者の印を外しました',
        'revoke-admin',
      ],
    ]
    let listsBefore = listCalls(calls).length
    for (const [name, item, submit, done, op] of steps) {
      await openMenu(name)
      await userEvent.click(await screen.findByText(item))
      const dialog = await screen.findByRole('alertdialog')
      expect(within(dialog).getByText(new RegExp(`対象: ${name}`))).toBeInTheDocument()
      await userEvent.click(within(dialog).getByRole('button', { name: submit }))
      expect(await screen.findByText(done)).toBeInTheDocument()
      const posts = calls.filter((c) => c.method === 'POST')
      expect(posts.at(-1)?.path).toBe(`/api/admin/users/${name.split(' ')[1]}/${op}`)
      expect(posts.at(-1)?.body).toBeUndefined()
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
      // 成功の後に一覧を読み直す
      await waitFor(() => expect(listCalls(calls).length).toBe(listsBefore + 1))
      listsBefore += 1
    }
    // やめると送らない
    const before = calls.length
    await openMenu('利用者 2')
    await userEvent.click(await screen.findByText('管理者の印を付ける'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(calls.slice(before).some((c) => c.method === 'POST')).toBe(false)
  })

  it('操作の拒否を知らせる', async () => {
    let reply: unknown = { status: 409, body: { code: 'USER_ADMIN_LAST_ADMIN' } }
    atAdminUsers()
    const { calls } = renderApp('/admin/users', {
      routes: routes({ 'POST /api/admin/users/4/revoke-admin': () => reply as never }),
    })
    await screen.findByText('1〜4 件目 / 全 25 件')
    const revoke = async () => {
      await openMenu('利用者 4')
      await userEvent.click(await screen.findByText('管理者の印を外す'))
      const dialog = await screen.findByRole('alertdialog')
      await userEvent.click(within(dialog).getByRole('button', { name: '印を外す' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    }
    await revoke()
    expect(
      await screen.findByText(/管理者が1人もいなくなるため受け付けられません/),
    ).toBeInTheDocument()
    reply = { status: 409, body: { code: 'USER_ADMIN_NO_CHANGE' } }
    await revoke()
    expect(await screen.findByText(/利用者 4さんはすでにこの状態です/)).toBeInTheDocument()
    reply = { status: 500, body: { code: 'SOMETHING' } }
    await revoke()
    expect(
      await screen.findByText(
        '操作を完了できませんでした。一覧を読み直して状態を確かめてください。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    expect(screen.queryByText(/操作を完了できませんでした/)).not.toBeInTheDocument()
    reply = 'network'
    await revoke()
    expect(await screen.findByText(/操作を完了できませんでした/)).toBeInTheDocument()
    // ACCESS_DENIED でない 403 はシェルが扱わず、ほかの失敗と同じく画面が知らせる
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await revoke()
    expect(await screen.findByText(/操作を完了できませんでした/)).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
    expect(await screen.findByText('1〜4 件目 / 全 25 件')).toBeInTheDocument()
  })

  it('一覧の 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、ログインの状態を読み直す', async () => {
    atAdminUsers()
    const { calls } = renderApp('/admin/users', {
      routes: {
        'GET /api/admin/users': { status: 403, body: { code: 'ACCESS_DENIED' } },
        'POST /api/auth/session/refresh': { body: session(normalUser) },
      },
    })
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(await findHeading('利用者の管理')).toBeInTheDocument()
    await waitFor(() => expect(refreshCalls(calls).length).toBe(1))
    // 画面の失敗の知らせを重ねて出さない
    expect(screen.queryByText(/利用者の一覧を読み込めませんでした。/)).not.toBeInTheDocument()
    expect(screen.queryByRole('textbox', { name: /検索/ })).not.toBeInTheDocument()
    expect(listCalls(calls).length).toBe(1)
  })

  it('一覧の ACCESS_DENIED でない 403 は、ほかの失敗と同じく読み込みの失敗を出す', async () => {
    atAdminUsers()
    const { calls } = renderApp('/admin/users', {
      routes: { 'GET /api/admin/users': { status: 403, body: { code: 'FORBIDDEN' } } },
    })
    expect(await screen.findByText(/利用者の一覧を読み込めませんでした。/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'もう一度読み込む' })).toBeInTheDocument()
    expect(screen.queryByText('利用者を読み込んでいます…')).not.toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
    expect(listCalls(calls).length).toBe(1)
  })

  it('操作の 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、画面は知らせない', async () => {
    atAdminUsers()
    const { calls } = renderApp('/admin/users', {
      routes: routes({
        'POST /api/admin/users/4/revoke-admin': { status: 403, body: { code: 'ACCESS_DENIED' } },
        'POST /api/auth/session/refresh': { body: session(normalUser) },
      }),
    })
    await screen.findByText('1〜4 件目 / 全 25 件')
    await openMenu('利用者 4')
    await userEvent.click(await screen.findByText('管理者の印を外す'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '印を外す' }))
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(await findHeading('利用者の管理')).toBeInTheDocument()
    await waitFor(() => expect(refreshCalls(calls).length).toBe(1))
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(screen.queryByText(/操作を完了できませんでした/)).not.toBeInTheDocument()
    expect(screen.queryByText('1〜4 件目 / 全 25 件')).not.toBeInTheDocument()
  })

  it('氏名の保存の 403（ACCESS_DENIED）はシェルが権限の無い表示に替え、ダイアログは知らせない', async () => {
    atAdminUsers()
    const { calls } = renderApp('/admin/users', {
      routes: routes({
        'PUT /api/admin/users/4/profile': { status: 403, body: { code: 'ACCESS_DENIED' } },
        'POST /api/auth/session/refresh': { body: session(normalUser) },
      }),
    })
    await screen.findByText('1〜4 件目 / 全 25 件')
    await openMenu('利用者 4')
    await userEvent.click(await screen.findByText('氏名・言語を直す'))
    const dialog = await screen.findByRole('dialog', { name: '氏名と言語を直す' })
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    await waitFor(() => expect(refreshCalls(calls).length).toBe(1))
    expect(screen.queryByRole('dialog', { name: '氏名と言語を直す' })).not.toBeInTheDocument()
    expect(screen.queryByText(/保存できませんでした。/)).not.toBeInTheDocument()
  })

  it('氏名と言語を直す', async () => {
    let reply: unknown = {
      status: 400,
      body: { code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'displayName', reason: 'X' }] },
    }
    const { calls, container } = renderApp('/admin/users', {
      routes: routes({
        'PUT /api/admin/users/1/profile': { status: 204 },
        'PUT /api/admin/users/4/profile': () => reply as never,
      }),
    })
    await screen.findByText('1〜4 件目 / 全 25 件')
    await openMenu('利用者 4')
    await userEvent.click(await screen.findByText('氏名・言語を直す'))
    const dialog = await screen.findByRole('dialog', { name: '氏名と言語を直す' })
    expect(await axe(container)).toHaveNoViolations()
    // 言語が分からないときは日本語を選んでおく
    expect(within(dialog).getByLabelText('日本語')).toBeChecked()
    const name = within(dialog).getByLabelText(/氏名（必須）/)
    await userEvent.clear(name)
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(within(dialog).getByText('氏名を入れてください。')).toBeInTheDocument()
    await userEvent.type(name, ' 新しい 名前 ')
    await userEvent.click(within(dialog).getByLabelText('English'))
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(await within(dialog).findByText('入力の内容を確かめてください。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({
      displayName: '新しい 名前',
      language: 'en',
    })
    reply = { status: 400, body: { code: 'VALIDATION_FAILED', fieldErrors: [] } }
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    // 項目に結び付かない誤りは上の知らせに出す
    await waitFor(() =>
      expect(
        within(dialog)
          .getAllByRole('alert')
          .some((a) => a.textContent === '入力の内容を確かめてください。'),
      ).toBe(true),
    )
    reply = { status: 500, body: {} }
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(await within(dialog).findByText(/保存できませんでした。/)).toBeInTheDocument()
    reply = { status: 404, body: { code: 'USER_NOT_FOUND' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(
      await within(dialog).findByText('対象の利用者が見つかりません。一覧を読み直してください。'),
    ).toBeInTheDocument()
    // 見つからない後は送らない
    const puts = calls.filter((c) => c.method === 'PUT').length
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(calls.filter((c) => c.method === 'PUT').length).toBe(puts)
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

    // 自分自身を直すとシェルの名前も変わる
    expect(screen.getByRole('button', { name: /管理 太郎のメニュー$/ })).toBeInTheDocument()
    await openMenu('管理 太郎')
    await userEvent.click(await screen.findByText('氏名・言語を直す'))
    const own = await screen.findByRole('dialog', { name: '氏名と言語を直す' })
    const ownName = within(own).getByLabelText(/氏名（必須）/)
    await userEvent.clear(ownName)
    await userEvent.type(ownName, '管理 次郎')
    await userEvent.click(within(own).getByRole('button', { name: '保存' }))
    expect(await screen.findByText('管理 次郎さんの氏名と言語を直しました')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    const ownPut = calls.filter((c) => c.method === 'PUT').at(-1)
    expect(ownPut?.path).toBe('/api/admin/users/1/profile')
    expect(ownPut?.body).toEqual({ displayName: '管理 次郎', language: 'ja' })
    expect(screen.getByRole('button', { name: /管理 次郎のメニュー$/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /管理 太郎のメニュー$/ })).not.toBeInTheDocument()

    // 自分の言語を変えたら、送った言語で知らせる
    await openMenu('管理 太郎')
    await userEvent.click(await screen.findByText('氏名・言語を直す'))
    const again = await screen.findByRole('dialog', { name: '氏名と言語を直す' })
    await userEvent.click(within(again).getByLabelText('English'))
    await userEvent.click(within(again).getByRole('button', { name: '保存' }))
    expect(
      await screen.findByText('Updated the name and language of 管理 太郎'),
    ).toBeInTheDocument()
    // 自分の言語を変えると画面の言語も変わる
    expect(await findHeading('Users')).toBeInTheDocument()
  })

  it('読み直しの間は「読み込んでいます…」で、検索・ページ送りを捨てる', async () => {
    const { calls } = renderApp('/admin/users', { routes: routes() })
    expect(await screen.findByText('1〜4 件目 / 全 25 件')).toBeInTheDocument()
    const release = holdFetch((url) => url.includes('/api/admin/users?page=2'))
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('読み込んでいます…')).toBeInTheDocument()
    const searchButton = screen.getByRole('button', { name: '検索' })
    expect(searchButton).toHaveAttribute('aria-disabled', 'true')
    expect(screen.getByRole('button', { name: '検索を消す' })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
    await userEvent.click(searchButton)
    await userEvent.click(screen.getByRole('button', { name: '検索を消す' }))
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    release()
    expect(await screen.findByText('2 / 2ページ（全25件）')).toBeInTheDocument()
    // 押した「次へ」が最後のページで押せなくなったので、一覧の見出しへ
    expect(screen.getByRole('heading', { name: '利用者の一覧' })).toHaveFocus()
    expect(listCalls(calls).map((c) => c.path)).toEqual([
      '/api/admin/users?page=1',
      '/api/admin/users?page=2',
    ])
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    expect(await screen.findByText('1 / 2ページ（全25件）')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '利用者の一覧' })).toHaveFocus()
  })

  it('ロールを見る', async () => {
    let reply: unknown = {
      body: [
        {
          roleId: 1,
          name: '営業',
          sources: [
            { type: 'DIRECT', groupId: null, name: null },
            { type: 'GROUP', groupId: 5, name: '東京' },
          ],
        },
      ],
    }
    const { container } = renderApp('/admin/users', {
      routes: routes({ 'GET /api/admin/users/2/roles': () => reply as never }),
    })
    await screen.findByText('1〜4 件目 / 全 25 件')
    const open = async () => {
      await openMenu('利用者 2')
      await userEvent.click(await screen.findByText('ロールを見る'))
      return screen.findByRole('dialog', { name: '利用者 2さんのロール' })
    }
    let dialog = await open()
    expect(await within(dialog).findByText('営業（直接・グループ 東京）')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(within(dialog).getByRole('button', { name: '閉じる' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

    reply = { body: [] }
    dialog = await open()
    expect(await within(dialog).findByText('ロールはありません。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '閉じる' }))

    reply = { status: 404, body: { code: 'USER_NOT_FOUND' } }
    dialog = await open()
    expect(await within(dialog).findByText('この利用者はいません。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '閉じる' }))

    reply = 'network'
    dialog = await open()
    expect(
      await within(dialog).findByText('読み込めませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    // ロールの一覧へ移る
    await userEvent.click(within(dialog).getByRole('link', { name: 'ロールの一覧へ' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })
})
