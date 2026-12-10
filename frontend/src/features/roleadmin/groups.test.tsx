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
import { holdFetch, hurrySlow } from '../../shared/admin/testHelpers'
import {
  findHeading,
  renderApp,
  session,
  type Call,
  type Handler,
  type Reply,
} from '../../test/harness'

const groupItems = (from: number, count: number) =>
  Array.from({ length: count }, (_, i) => ({
    groupId: from + i,
    name: `グループ${from + i}`,
    memberCount: i,
    assignedRoleCount: 1,
  }))

/** グループの一覧の答え（20 件ずつ・全 25 件）。 */
function groupList(): Handler {
  return (c) => {
    const page = Number(new URLSearchParams(c.path.split('?')[1]).get('page') ?? '1')
    return page === 1
      ? { body: { items: groupItems(1, 20), page: 1, size: 20, total: 25 } }
      : { body: { items: groupItems(21, 5), page: 2, size: 20, total: 25 } }
  }
}

/** 管理の API の権限が無い応答（シェルが権限の無い表示にし、ログイン状態を読み直す。UI-041）。 */
const accessDenied: Reply = { status: 403, body: { code: 'ACCESS_DENIED' } }
/** ログインが切れた応答（更新して1回だけ送り直す。AUTH-124）。 */
const authRequired: Reply = { status: 401, body: { code: 'AUTHENTICATION_REQUIRED' } }
/** ログイン状態の読み直し（管理者のまま）。 */
const refreshed: Reply = { body: session() }

const refreshCalls = (calls: Call[]) =>
  calls.filter((c) => c.method === 'POST' && c.path === '/api/auth/session/refresh')

/** シェルは 403 を受けた画面（window.location.pathname）が今の道と同じときだけ権限の無い表示に替えるため、ブラウザの道を合わせる。 */
const openAt = (path: string) => window.history.replaceState(null, '', path)
afterEach(() => window.history.replaceState(null, '', '/'))

/** シェルが権限の無い表示に替え、ログイン状態を読み直したこと。画面は自分の知らせを重ねて出さない。 */
async function expectShellForbidden(calls: Call[]) {
  expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
  expect(screen.getAllByText('この画面を使う権限がありません')).toHaveLength(1)
  expect(screen.queryByText('読み込めませんでした。')).not.toBeInTheDocument()
  expect(
    screen.queryByText('操作できませんでした。もう一度お試しください。'),
  ).not.toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  await waitFor(() => expect(refreshCalls(calls)).toHaveLength(1))
}

async function openMenu(row: string, item: string) {
  await userEvent.click(screen.getByRole('button', { name: `操作: ${row}` }))
  await userEvent.click(await screen.findByText(item))
}

describe('グループの一覧', () => {
  it('読み込んでページを送る', async () => {
    const { container, calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': groupList() },
    })
    await findHeading('グループ')
    expect(await screen.findByText('1〜20 件目 / 全 25 件')).toBeInTheDocument()
    expect(screen.getByText('1 / 2ページ（全25件）')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'グループ1を開く' })).toHaveAttribute(
      'href',
      '/admin/groups/1',
    )
    expect(screen.getAllByText('0 人').length).toBeGreaterThan(0)
    expect(await axe(container)).toHaveNoViolations()
    // 先頭のページでは「前へ」は動かない
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('21〜25 件目 / 全 25 件')).toBeInTheDocument()
    expect(screen.getByText('グループ25')).toBeInTheDocument()
    // 最後のページでは「次へ」は動かない
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    expect(await screen.findByText('1〜20 件目 / 全 25 件')).toBeInTheDocument()
    expect(calls.filter((c) => c.path.startsWith('/api/admin/groups?')).map((c) => c.path)).toEqual(
      ['/api/admin/groups?page=1', '/api/admin/groups?page=2', '/api/admin/groups?page=1'],
    )
  })

  it('読み直しの間はページ送り・操作を捨て、押したボタンが押せなくなれば見出しへフォーカスを移す', async () => {
    const { calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': groupList() },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    const release = holdFetch((url) => url.includes('/api/admin/groups?page=2'))
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('読み込んでいます…')).toBeInTheDocument()
    // 読み直しの間も表は残り、ページ送りと操作は押せない
    expect(screen.getByText('グループ1')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '次へ' })).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await openMenu('グループ1', '削除')
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    release()
    expect(await screen.findByText('21〜25 件目 / 全 25 件')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'グループの一覧' })).toHaveFocus()
    await userEvent.click(screen.getByRole('button', { name: '前へ' }))
    expect(await screen.findByText('1〜20 件目 / 全 25 件')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'グループの一覧' })).toHaveFocus()
    expect(calls.filter((c) => c.path.startsWith('/api/admin/groups?')).map((c) => c.path)).toEqual(
      ['/api/admin/groups?page=1', '/api/admin/groups?page=2', '/api/admin/groups?page=1'],
    )
  })

  it('空・読み込めない・もう一度', async () => {
    let reply: Reply = { status: 500, body: {} }
    renderApp('/admin/groups', { routes: { 'GET /api/admin/groups': () => reply } })
    expect(await screen.findByText('読み込めませんでした。')).toBeInTheDocument()
    reply = { body: { items: [], page: 1, size: 20, total: 0 } }
    await userEvent.click(screen.getByRole('button', { name: 'もう一度' }))
    expect(await screen.findByText('グループがありません。')).toBeInTheDocument()
    expect(screen.getByText('全 0 件')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '次へ' })).not.toBeInTheDocument()
  })

  it('一覧が ACCESS_DENIED でない 403 なら、読み込めないことを出す（シェルは扱わない）', async () => {
    openAt('/admin/groups')
    const { calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': { status: 403, body: { code: 'FORBIDDEN' } } },
    })
    expect(await screen.findByText('読み込めませんでした。')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'もう一度' })).toBeInTheDocument()
    expect(screen.queryByText('読み込んでいます…')).not.toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
  })

  it('ページが空になったら最後のページへ戻る', async () => {
    let total = 25
    const { calls } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': (c) =>
          c.path.endsWith('page=2')
            ? { body: { items: [], page: 2, size: 20, total } }
            : { body: { items: groupItems(1, 20), page: 1, size: 20, total } },
      },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    total = 20
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    expect(await screen.findByText('1〜20 件目 / 全 20 件')).toBeInTheDocument()
    expect(calls.filter((c) => c.path.startsWith('/api/admin/groups?')).map((c) => c.path)).toEqual(
      ['/api/admin/groups?page=1', '/api/admin/groups?page=2', '/api/admin/groups?page=1'],
    )
  })

  it('一覧が権限なし（ACCESS_DENIED）なら、シェルが権限の無い表示にし、失敗の知らせを出さない', async () => {
    openAt('/admin/groups')
    const { calls } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': accessDenied,
        'POST /api/auth/session/refresh': refreshed,
      },
    })
    await expectShellForbidden(calls)
    expect(await findHeading('グループ')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'グループを作る' })).not.toBeInTheDocument()
    expect(screen.queryByText('読み込んでいます…')).not.toBeInTheDocument()
  })

  it('作る（画面の確かめ・サーバーの誤り・成功）', async () => {
    let reply: Reply = { status: 400, body: { code: 'VALIDATION_FAILED' } }
    const { calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': groupList(), 'POST /api/admin/groups': () => reply },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    const dialog = await screen.findByRole('dialog', { name: 'グループを作る' })
    const input = within(dialog).getByLabelText('名前')
    expect(within(dialog).getByText('残り 64 文字')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(within(dialog).getByText('名前を入れてください。')).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await userEvent.type(input, 'あ'.repeat(66))
    expect(within(dialog).getByText('名前は 64 文字以内で入れてください。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await userEvent.clear(input)
    await userEvent.type(input, 'a\u0007b')
    expect(within(dialog).getByText('名前に改行などの制御文字は使えません。')).toBeInTheDocument()
    await userEvent.clear(input)
    await userEvent.type(input, '  営業部  ')
    expect(within(dialog).getByText('残り 61 文字')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await within(dialog).findByText('名前を正しく入れてください。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ name: '営業部' })
    reply = { status: 409, body: { code: 'GROUP_NAME_DUPLICATE' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await within(dialog).findByText('同じ名前のグループがあります。')).toBeInTheDocument()
    reply = { status: 409, body: { code: 'GROUP_BUSY' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(
      await within(dialog).findByText(
        'ほかの操作と重なりました。少し待ってからもう一度お試しください。',
      ),
    ).toBeInTheDocument()
    reply = 'network'
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    reply = { status: 201, body: { groupId: 99, name: '営業部' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await screen.findByText('グループ「営業部」を作りました。')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/groups?page=1').length).toBe(2),
    )
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    expect(screen.queryByText('グループ「営業部」を作りました。')).not.toBeInTheDocument()
  })

  it('作るのをやめる・ACCESS_DENIED でない 403・本文の無い 401', async () => {
    let reply: Reply = { status: 403, body: { code: 'FORBIDDEN' } }
    openAt('/admin/groups')
    const { calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': groupList(), 'POST /api/admin/groups': () => reply },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    let dialog = await screen.findByRole('dialog', { name: 'グループを作る' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    dialog = await screen.findByRole('dialog', { name: 'グループを作る' })
    await userEvent.type(within(dialog).getByLabelText('名前'), '総務')
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    // ACCESS_DENIED でない 403 はシェルが扱わず、ほかの失敗と同じくダイアログに知らせる（ダイアログは開いたまま）
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    expect(within(dialog).getByLabelText('名前')).not.toHaveAttribute('readonly')
    expect(screen.getByRole('dialog', { name: 'グループを作る' })).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    // AUTHENTICATION_REQUIRED でない 401 は更新を試さず、ダイアログを閉じるだけ
    reply = { status: 401, body: {} }
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([
      { name: '総務' },
      { name: '総務' },
    ])
    expect(refreshCalls(calls)).toHaveLength(0)
  })

  it('作るが権限なし（ACCESS_DENIED）なら、シェルが権限の無い表示にし、ダイアログに知らせを出さない', async () => {
    openAt('/admin/groups')
    const { calls } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': groupList(),
        'POST /api/admin/groups': accessDenied,
        'POST /api/auth/session/refresh': refreshed,
      },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    const dialog = await screen.findByRole('dialog', { name: 'グループを作る' })
    await userEvent.type(within(dialog).getByLabelText('名前'), '総務')
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    await expectShellForbidden(calls)
    expect(calls.filter((c) => c.method === 'POST' && c.path === '/api/admin/groups')).toHaveLength(
      1,
    )
  })

  it('作るでログインが切れていて更新もできなければ、ログインの画面へ移る', async () => {
    const { calls, router } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': groupList(),
        'POST /api/admin/groups': authRequired,
        'POST /api/auth/session/refresh': { status: 401, body: {} },
      },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    const dialog = await screen.findByRole('dialog', { name: 'グループを作る' })
    await userEvent.type(within(dialog).getByLabelText('名前'), '総務')
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await findHeading('ログイン')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/login')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST' && c.path === '/api/admin/groups')).toHaveLength(
      1,
    )
    expect(refreshCalls(calls)).toHaveLength(1)
  })

  it('削除でログインが切れていて更新もできなければ、ログインの画面へ移る', async () => {
    const { calls, router } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': groupList(),
        'DELETE /api/admin/groups/3': authRequired,
        'POST /api/auth/session/refresh': { status: 401, body: {} },
      },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await openMenu('グループ3', '削除')
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(await findHeading('ログイン')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/login')
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE')).toHaveLength(1)
    expect(refreshCalls(calls)).toHaveLength(1)
  })

  it('削除が権限なし（ACCESS_DENIED）なら、シェルが権限の無い表示にし、確かめに知らせを出さない', async () => {
    openAt('/admin/groups')
    const { calls } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': groupList(),
        'DELETE /api/admin/groups/3': accessDenied,
        'POST /api/auth/session/refresh': refreshed,
      },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await openMenu('グループ3', '削除')
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await expectShellForbidden(calls)
    expect(calls.filter((c) => c.method === 'DELETE')).toHaveLength(1)
  })

  it('名前の長さの境界（64 文字は送り、65 文字は送らない・コードポイントで数える）', async () => {
    const { calls } = renderApp('/admin/groups', {
      routes: {
        'GET /api/admin/groups': groupList(),
        'POST /api/admin/groups': (c) => ({
          status: 201,
          body: { groupId: 99, name: (c.body as { name: string }).name },
        }),
      },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await userEvent.click(screen.getByRole('button', { name: 'グループを作る' }))
    const dialog = await screen.findByRole('dialog', { name: 'グループを作る' })
    const input = within(dialog).getByLabelText('名前')
    // サロゲートペアの文字も 1 文字と数える（65 文字）
    await userEvent.click(input)
    await userEvent.paste('𠮷'.repeat(65))
    expect(within(dialog).getByText('名前は 64 文字以内で入れてください。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    // 64 文字ちょうどは誤りにせず送る
    await userEvent.clear(input)
    await userEvent.paste('𠮷'.repeat(64))
    expect(within(dialog).getByText('残り 0 文字')).toBeInTheDocument()
    expect(
      within(dialog).queryByText('名前は 64 文字以内で入れてください。'),
    ).not.toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(
      await screen.findByText(`グループ「${'𠮷'.repeat(64)}」を作りました。`),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([
      { name: '𠮷'.repeat(64) },
    ])
  })

  it('名前を変える', async () => {
    let reply: Reply = { status: 409, body: { code: 'GROUP_NO_CHANGE' } }
    const { calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': groupList(), 'PUT /api/admin/groups/2': () => reply },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await openMenu('グループ2', '名前を変える')
    const dialog = await screen.findByRole('dialog', { name: 'グループの名前を変える' })
    const input = within(dialog).getByLabelText('名前')
    expect(input).toHaveValue('グループ2')
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(await within(dialog).findByText('今と同じ名前です。')).toBeInTheDocument()
    await userEvent.type(input, '改')
    expect(within(dialog).queryByText('今と同じ名前です。')).not.toBeInTheDocument()
    reply = { status: 200, body: { groupId: 2, name: 'グループ2改' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '保存' }))
    expect(
      await screen.findByText('グループの名前を「グループ2改」に変えました。'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toEqual([
      { name: 'グループ2' },
      { name: 'グループ2改' },
    ])
  })

  it('削除する（やめる・使われている・失敗・無くなっていた・成功）', async () => {
    let reply: Reply = {
      status: 409,
      body: { code: 'GROUP_IN_USE', members: 3, assignedRoles: 2 },
    }
    const { calls } = renderApp('/admin/groups', {
      routes: { 'GET /api/admin/groups': groupList(), 'DELETE /api/admin/groups/3': () => reply },
    })
    await screen.findByText('1〜20 件目 / 全 25 件')
    await openMenu('グループ3', '削除')
    let dialog = await screen.findByRole('alertdialog', { name: 'グループを削除する' })
    expect(
      within(dialog).getByText('グループ「グループ3」を削除します。元に戻せません。'),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(calls.some((c) => c.method === 'DELETE')).toBe(false)

    await openMenu('グループ3', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await screen.findByText(
        'グループ「グループ3」はメンバー 3 人とロール 2 つが残っているため削除できません。',
      ),
    ).toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    // グループには割り当てへの道は出さない
    expect(screen.queryByRole('link', { name: '割り当てを開く' })).not.toBeInTheDocument()

    reply = { status: 409, body: { code: 'GROUP_IN_USE' } }
    await openMenu('グループ3', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await screen.findByText(
        'グループ「グループ3」はメンバーかロールが残っているため削除できません。',
      ),
    ).toBeInTheDocument()

    reply = { status: 500, body: {} }
    await openMenu('グループ3', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    // ACCESS_DENIED でない 403 は、ほかの失敗と同じく確かめに知らせを出し、確かめを開いておく
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(calls.filter((c) => c.method === 'DELETE').length).toBe(4))
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    expect(screen.getByRole('alertdialog')).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    // AUTHENTICATION_REQUIRED でない 401 は確かめを閉じるだけ
    reply = { status: 401, body: {} }
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())

    reply = { status: 404, body: { code: 'GROUP_NOT_FOUND' } }
    const before = calls.filter((c) => c.path === '/api/admin/groups?page=1').length
    await openMenu('グループ3', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/groups?page=1').length).toBe(before + 1),
    )

    reply = { status: 204 }
    await openMenu('グループ3', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(await screen.findByText('グループ「グループ3」を削除しました。')).toBeInTheDocument()
  })
})

describe('ロールの一覧', () => {
  it('読み込み・使われているロールの割り当てへ移る', async () => {
    let reply: Reply = { status: 409, body: { code: 'ROLE_IN_USE' } }
    const { container } = renderApp('/admin/roles', {
      routes: {
        'GET /api/admin/roles': {
          body: {
            items: [
              { roleId: 1, name: '営業', userCount: 2, groupCount: 1 },
              { roleId: 2, name: '閲覧', userCount: 0, groupCount: 0 },
            ],
            page: 1,
            size: 20,
            total: 2,
          },
        },
        'DELETE /api/admin/roles/1': () => reply,
        'GET /api/admin/roles/1': { body: { roleId: 1, name: '営業' } },
        'GET /api/admin/roles/1/assignments': { body: { users: [], groups: [] } },
      },
    })
    await findHeading('ロール')
    expect(await screen.findByText('1〜2 件目 / 全 2 件')).toBeInTheDocument()
    expect(screen.getByText('2 人')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    await openMenu('営業', '削除')
    let dialog = await screen.findByRole('alertdialog', { name: 'ロールを削除する' })
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await screen.findByText(
        'ロール「営業」は割り当てられているため削除できません。先に割り当てを外してください。',
      ),
    ).toBeInTheDocument()
    reply = { status: 409, body: { code: 'ROLE_IN_USE', assignedUsers: 2, assignedGroups: 1 } }
    await openMenu('営業', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await screen.findByText(
        'ロール「営業」は利用者 2 人とグループ 1 つに割り当てられているため削除できません。先に割り当てを外してください。',
      ),
    ).toBeInTheDocument()
    reply = { status: 409, body: { code: 'ROLE_BUSY' } }
    await openMenu('営業', '削除')
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await within(dialog).findByText(
        'ほかの操作と重なりました。少し待ってからもう一度お試しください。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    // 前の知らせ（割り当てを開く）は残っている
    await userEvent.click(screen.getByRole('link', { name: '割り当てを開く' }))
    expect(await findHeading('ロール: 営業')).toBeInTheDocument()
    expect(await screen.findByText('利用者の割り当てはありません。')).toBeInTheDocument()
  })

  it('ロールを作る（重なる名前）', async () => {
    let reply: Reply = { status: 409, body: { code: 'ROLE_NAME_DUPLICATE' } }
    renderApp('/admin/roles', {
      routes: {
        'GET /api/admin/roles': { body: { items: [], page: 1, size: 20, total: 0 } },
        'POST /api/admin/roles': () => reply,
      },
    })
    expect(await screen.findByText('ロールがありません。')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'ロールを作る' }))
    const dialog = await screen.findByRole('dialog', { name: 'ロールを作る' })
    await userEvent.type(within(dialog).getByLabelText('名前'), '監査')
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await within(dialog).findByText('同じ名前のロールがあります。')).toBeInTheDocument()
    reply = { status: 201, body: { roleId: 5, name: '監査' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await screen.findByText('ロール「監査」を作りました。')).toBeInTheDocument()
  })

  it('ロールを作る・名前を変える（名前の誤り・サーバーの誤り・変わらない）', async () => {
    let create: Reply = { status: 400, body: { code: 'VALIDATION_FAILED' } }
    let rename: Reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    const { calls } = renderApp('/admin/roles', {
      routes: {
        'GET /api/admin/roles': {
          body: {
            items: [{ roleId: 2, name: '閲覧', userCount: 0, groupCount: 0 }],
            page: 1,
            size: 20,
            total: 1,
          },
        },
        'POST /api/admin/roles': () => create,
        'PUT /api/admin/roles/2': () => rename,
      },
    })
    await screen.findByText('1〜1 件目 / 全 1 件')
    await userEvent.click(screen.getByRole('button', { name: 'ロールを作る' }))
    const dialog = await screen.findByRole('dialog', { name: 'ロールを作る' })
    const input = within(dialog).getByLabelText('名前')
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(within(dialog).getByText('名前を入れてください。')).toBeInTheDocument()
    await userEvent.click(input)
    await userEvent.paste('あ'.repeat(65))
    expect(within(dialog).getByText('名前は 64 文字以内で入れてください。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    await userEvent.clear(input)
    await userEvent.type(input, 'a\u0007b')
    expect(within(dialog).getByText('名前に改行などの制御文字は使えません。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await userEvent.clear(input)
    await userEvent.type(input, ' 監査 ')
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(await within(dialog).findByText('名前を正しく入れてください。')).toBeInTheDocument()
    create = { status: 409, body: { code: 'ROLE_BUSY' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '作る' }))
    expect(
      await within(dialog).findByText(
        'ほかの操作と重なりました。少し待ってからもう一度お試しください。',
      ),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([
      { name: '監査' },
      { name: '監査' },
    ])
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await openMenu('閲覧', '名前を変える')
    const renameDialog = await screen.findByRole('dialog', { name: 'ロールの名前を変える' })
    expect(within(renameDialog).getByLabelText('名前')).toHaveValue('閲覧')
    await userEvent.click(within(renameDialog).getByRole('button', { name: '保存' }))
    expect(await within(renameDialog).findByText('今と同じ名前です。')).toBeInTheDocument()
    rename = { status: 409, body: { code: 'ROLE_NAME_DUPLICATE' } }
    await userEvent.type(within(renameDialog).getByLabelText('名前'), '2')
    await userEvent.click(within(renameDialog).getByRole('button', { name: '保存' }))
    expect(
      await within(renameDialog).findByText('同じ名前のロールがあります。'),
    ).toBeInTheDocument()
    rename = { status: 200, body: { roleId: 2, name: '閲覧2' } }
    await userEvent.click(within(renameDialog).getByRole('button', { name: '保存' }))
    expect(await screen.findByText('ロールの名前を「閲覧2」に変えました。')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toEqual([
      { name: '閲覧' },
      { name: '閲覧2' },
      { name: '閲覧2' },
    ])
  })

  it('ロールを削除する（失敗・無くなっていた・成功）', async () => {
    let reply: Reply = { status: 500, body: {} }
    const { calls } = renderApp('/admin/roles', {
      routes: {
        'GET /api/admin/roles': {
          body: {
            items: [{ roleId: 2, name: '閲覧', userCount: 0, groupCount: 0 }],
            page: 1,
            size: 20,
            total: 1,
          },
        },
        'DELETE /api/admin/roles/2': () => reply,
      },
    })
    await screen.findByText('1〜1 件目 / 全 1 件')
    const lists = () => calls.filter((c) => c.path === '/api/admin/roles?page=1').length
    await openMenu('閲覧', '削除')
    const dialog = await screen.findByRole('alertdialog', { name: 'ロールを削除する' })
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    // 失敗は確かめの中に出し、確かめを開いたまま
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    expect(screen.getByRole('alertdialog')).toBeInTheDocument()

    // 無くなっていた（404）は確かめを閉じて一覧を読み直す
    reply = { status: 404, body: { code: 'ROLE_NOT_FOUND' } }
    const before = lists()
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    await waitFor(() => expect(lists()).toBe(before + 1))
    expect(screen.queryByText(/削除しました/)).not.toBeInTheDocument()

    reply = { status: 204 }
    await openMenu('閲覧', '削除')
    const again = await screen.findByRole('alertdialog')
    await userEvent.click(within(again).getByRole('button', { name: '削除する' }))
    expect(await screen.findByText('ロール「閲覧」を削除しました。')).toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    await waitFor(() => expect(lists()).toBe(before + 2))
    expect(calls.filter((c) => c.method === 'DELETE').map((c) => c.path)).toEqual([
      '/api/admin/roles/2',
      '/api/admin/roles/2',
      '/api/admin/roles/2',
    ])
  })
})

const member = (userId: number, displayName: string, suspended = false) => ({
  userId,
  displayName,
  email: `u${userId}@example.com`,
  suspended,
})

function groupDetail(extra: Record<string, Handler> = {}): Record<string, Handler> {
  return {
    'GET /api/admin/groups/7': {
      body: {
        groupId: 7,
        name: '営業部',
        members: [member(1, '山田 一郎'), member(2, '鈴木 次郎', true)],
      },
    },
    'GET /api/admin/groups/7/roles': {
      body: [
        { roleId: 1, name: '営業' },
        { roleId: 2, name: '閲覧' },
      ],
    },
    ...extra,
  }
}

describe('グループの詳細', () => {
  it('メンバーとロールを読み込み、名前を変える', async () => {
    const { container, calls } = renderApp('/admin/groups/7', {
      routes: groupDetail({
        'PUT /api/admin/groups/7': { body: { groupId: 7, name: '営業一部' } },
      }),
    })
    expect(await findHeading('グループ: 営業部')).toBeInTheDocument()
    expect(screen.getByText('鈴木 次郎 （利用停止）')).toBeInTheDocument()
    expect(screen.getByText('u1@example.com')).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: '閲覧' })).toHaveAttribute(
      'href',
      '/admin/roles/2/assignments',
    )
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(screen.getByRole('button', { name: '名前を変える' }))
    const dialog = await screen.findByRole('dialog', { name: 'グループの名前を変える' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    // やめると閉じて、名前を変えない
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(calls.some((c) => c.method === 'PUT')).toBe(false)
    await userEvent.click(screen.getByRole('button', { name: '名前を変える' }))
    const again = await screen.findByRole('dialog', { name: 'グループの名前を変える' })
    await userEvent.clear(within(again).getByLabelText('名前'))
    await userEvent.type(within(again).getByLabelText('名前'), '営業一部')
    await userEvent.click(within(again).getByRole('button', { name: '保存' }))
    expect(
      await screen.findByText('グループの名前を「営業一部」に変えました。'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toEqual([
      { name: '営業一部' },
    ])
  })

  it('メンバーを外す（ロールも外れる・結果のいろいろ）', async () => {
    let reply: Reply = { status: 204 }
    let after: Reply = { body: [{ roleId: 2, name: '閲覧' }] }
    const { calls } = renderApp('/admin/groups/7', {
      routes: groupDetail({
        'DELETE /api/admin/groups/7/members/1': () => reply,
        'GET /api/admin/users/1/roles': () => after,
      }),
    })
    await findHeading('グループ: 営業部')
    await screen.findByRole('link', { name: '営業' })
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(
      await screen.findByText(
        '山田 一郎さんは営業部から外れました。グループ経由のロール: 営業 も外れます。',
      ),
    ).toBeInTheDocument()
    after = { status: 500, body: {} }
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(await screen.findByText('山田 一郎さんは営業部から外れました。')).toBeInTheDocument()
    reply = { status: 409, body: { code: 'GROUP_NO_CHANGE' } }
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(await screen.findByText('すでに外れています。')).toBeInTheDocument()
    reply = { status: 404, body: { code: 'USER_NOT_FOUND' } }
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(await screen.findByText('この利用者はいません。')).toBeInTheDocument()
    reply = { status: 409, body: { code: 'GROUP_BUSY' } }
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(
      await screen.findByText('ほかの操作と重なりました。少し待ってからもう一度お試しください。'),
    ).toBeInTheDocument()
    reply = 'network'
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE').length).toBe(6)
  })

  it('外す・足すの待ちが 5 秒を超えたら案内し、最中の押下は捨てる', async () => {
    const { calls } = renderApp('/admin/groups/7', {
      routes: groupDetail({
        'DELETE /api/admin/groups/7/members/1': { status: 204 },
        'GET /api/admin/users/1/roles': { body: [{ roleId: 1 }, { roleId: 2 }] },
        'GET /api/admin/users': {
          body: {
            items: [{ userId: 3, displayName: '佐藤 三郎', email: 'u3@example.com' }],
            total: 1,
          },
        },
        'POST /api/admin/groups/7/members': { status: 201, body: {} },
      }),
    })
    await findHeading('グループ: 営業部')
    let release = holdFetch((url, method) => method === 'DELETE' && url.includes('/members/1'))
    let restore = hurrySlow()
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    expect(
      await screen.findByText('時間がかかっています。そのままお待ちください。'),
    ).toBeInTheDocument()
    restore()
    release()
    expect(await screen.findByText('山田 一郎さんは営業部から外れました。')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE').length).toBe(1)
    await waitFor(() =>
      expect(
        screen.queryByText('時間がかかっています。そのままお待ちください。'),
      ).not.toBeInTheDocument(),
    )

    await userEvent.click(screen.getByRole('button', { name: 'メンバーを足す' }))
    const dialog = await screen.findByRole('dialog', { name: 'メンバーを足す' })
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    await within(dialog).findByText('1 件見つかりました。')
    release = holdFetch((url, method) => method === 'POST' && url.includes('/members'))
    restore = hurrySlow()
    await userEvent.click(within(dialog).getByRole('button', { name: '佐藤 三郎を足す' }))
    expect(
      await within(dialog).findByText('時間がかかっています。そのままお待ちください。'),
    ).toBeInTheDocument()
    restore()
    release()
    expect(
      await within(dialog).findByText('佐藤 三郎さんをメンバーにしました。'),
    ).toBeInTheDocument()
  })

  it('メンバーを足す（検索・結果のいろいろ）', async () => {
    let users: Reply = { status: 500, body: {} }
    let reply: Reply = { status: 201, body: {} }
    const { calls } = renderApp('/admin/groups/7', {
      routes: groupDetail({
        'GET /api/admin/users': () => users,
        'POST /api/admin/groups/7/members': () => reply,
      }),
    })
    await findHeading('グループ: 営業部')
    await userEvent.click(screen.getByRole('button', { name: 'メンバーを足す' }))
    const dialog = await screen.findByRole('dialog', { name: 'メンバーを足す' })
    const query = within(dialog).getByLabelText('氏名かメールアドレス')
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('読み込めませんでした。')).toBeInTheDocument()
    expect(calls.at(-1)?.path).toBe('/api/admin/users?page=1')
    const searches = () => calls.filter((c) => c.path.startsWith('/api/admin/users?'))
    await userEvent.click(query)
    await userEvent.paste('x'.repeat(255))
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(
      within(dialog).getByText('検索の文字は 254 文字以内で入れてください。'),
    ).toBeInTheDocument()
    // 255 文字は送らない
    expect(searches()).toHaveLength(1)
    // 254 文字ちょうどは送る
    users = { body: { items: [], total: 0 } }
    await userEvent.clear(query)
    await userEvent.paste('x'.repeat(254))
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('見つかりませんでした。')).toBeInTheDocument()
    expect(
      within(dialog).queryByText('検索の文字は 254 文字以内で入れてください。'),
    ).not.toBeInTheDocument()
    expect(searches().map((c) => c.path)).toEqual([
      '/api/admin/users?page=1',
      `/api/admin/users?page=1&q=${'x'.repeat(254)}`,
    ])
    await userEvent.clear(query)
    await userEvent.type(query, 'none')
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('見つかりませんでした。')).toBeInTheDocument()
    users = {
      body: {
        items: [
          { userId: 1, displayName: '山田 一郎', email: 'u1@example.com', suspended: false },
          { userId: 3, displayName: '佐藤 三郎', email: 'u3@example.com', suspended: true },
          { userId: 4, displayName: '高橋 四郎', email: 'u4@example.com', suspended: false },
          { userId: 5, displayName: '田中 五郎', email: 'u5@example.com', suspended: false },
          { userId: 6, displayName: '伊藤 六郎', email: 'u6@example.com', suspended: false },
        ],
        total: 5,
      },
    }
    await userEvent.clear(query)
    await userEvent.type(query, ' 郎 ')
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('5 件見つかりました。')).toBeInTheDocument()
    expect(calls.at(-1)?.path).toBe('/api/admin/users?page=1&q=%E9%83%8E')
    expect(within(dialog).getByText('メンバー済み')).toBeInTheDocument()
    expect(within(dialog).getByText(/佐藤 三郎（u3@example.com） （利用停止）/)).toBeInTheDocument()
    // メンバー済みは足せない
    await userEvent.click(within(dialog).getByRole('button', { name: '山田 一郎を足す' }))
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await userEvent.click(within(dialog).getByRole('button', { name: '佐藤 三郎を足す' }))
    expect(
      await within(dialog).findByText('佐藤 三郎さんをメンバーにしました。'),
    ).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ userId: 3 })
    reply = { status: 409, body: { code: 'GROUP_NO_CHANGE' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '高橋 四郎を足す' }))
    expect(await within(dialog).findByText('すでにメンバーです。')).toBeInTheDocument()
    reply = { status: 404, body: { code: 'USER_NOT_FOUND' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '田中 五郎を足す' }))
    expect(await within(dialog).findByText('この利用者はいません。')).toBeInTheDocument()
    reply = { status: 500, body: {} }
    await userEvent.click(within(dialog).getByRole('button', { name: '伊藤 六郎を足す' }))
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    // 足せなかった候補は済みにならず、もう一度足せる
    expect(within(dialog).getByRole('button', { name: '伊藤 六郎を足す' })).not.toHaveAttribute(
      'aria-disabled',
      'true',
    )
    reply = { status: 409, body: { code: 'GROUP_BUSY' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '伊藤 六郎を足す' }))
    expect(
      await within(dialog).findByText(
        'ほかの操作と重なりました。少し待ってからもう一度お試しください。',
      ),
    ).toBeInTheDocument()
    // 足せた候補・すでにメンバーの候補は済み
    expect(within(dialog).getByRole('button', { name: '佐藤 三郎を足す' })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
    expect(within(dialog).getByRole('button', { name: '高橋 四郎を足す' })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
    const loads = calls.filter((c) => c.path === '/api/admin/groups/7').length
    await userEvent.click(within(dialog).getAllByRole('button', { name: '閉じる' }).at(-1)!)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/groups/7').length).toBe(loads + 1),
    )
  })

  it('メンバー・ロールが無い／ロールを読み込めない', async () => {
    const first = renderApp('/admin/groups/7', {
      routes: {
        'GET /api/admin/groups/7': { body: { groupId: 7, name: '空部', members: [] } },
        'GET /api/admin/groups/7/roles': { body: [] },
      },
    })
    await findHeading('グループ: 空部')
    expect(screen.getByText('メンバーはいません。')).toBeInTheDocument()
    expect(await screen.findByText('ありません。')).toBeInTheDocument()
    first.unmount()
    renderApp('/admin/groups/7', {
      routes: {
        'GET /api/admin/groups/7': { body: { groupId: 7, name: '空部', members: [] } },
        'GET /api/admin/groups/7/roles': 'network',
      },
    })
    expect(await screen.findByText('割り当てたロールを読み込めませんでした。')).toBeInTheDocument()
  })

  it('無い・正しくない番号・読み込めない', async () => {
    const first = renderApp('/admin/groups/8', {
      routes: { 'GET /api/admin/groups/8': { status: 404, body: { code: 'GROUP_NOT_FOUND' } } },
    })
    expect(await findHeading('このグループはありません。')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '← グループの一覧' })).toHaveAttribute(
      'href',
      '/admin/groups',
    )
    first.unmount()
    const second = renderApp('/admin/groups/abc')
    expect(await findHeading('このグループはありません。')).toBeInTheDocument()
    second.unmount()
    let reply: Reply = { status: 500, body: {} }
    renderApp('/admin/groups/7', {
      routes: groupDetail({ 'GET /api/admin/groups/7': () => reply }),
    })
    expect(await screen.findByText('グループを読み込めませんでした。')).toBeInTheDocument()
    reply = { body: { groupId: 7, name: '営業部', members: [] } }
    await userEvent.click(screen.getByRole('button', { name: 'もう一度' }))
    expect(await findHeading('グループ: 営業部')).toBeInTheDocument()
  })
})
