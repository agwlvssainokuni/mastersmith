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

import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useEffect } from 'react'
import { useNavigate } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'
import { refreshSession } from '../../shared/api/apiClient'
import { findHeading, renderApp, session, type Call, type Handler } from '../../test/harness'
import { addRoutes } from '../routing/routes'
import { useUnsavedGuard } from '../unsaved/UnsavedGuard'

/** 変更がある状態を作る試しの画面（業務データの作成・更新ではない画面の代わり）。 */
function DirtyPage() {
  const guard = useUnsavedGuard()
  const navigate = useNavigate()
  useEffect(() => {
    guard.setDirty(true)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])
  return (
    <section className="ms-page">
      <h1>試しの編集</h1>
      <button type="button" onClick={() => navigate('/')}>
        ホームへ移る
      </button>
    </section>
  )
}
addRoutes([{ pattern: '/test/dirty', access: 'auth', placement: 'shell', component: DirtyPage }])

const count = (calls: Call[], method: string, path: string) =>
  calls.filter((c) => c.method === method && c.path === path).length

const switchBodies = (calls: Call[]) =>
  calls.filter((c) => c.method === 'PUT' && c.path === '/api/me/work-role').map((c) => c.body)

async function chooseRole() {
  await userEvent.click(await screen.findByRole('button', { name: '作業ロール: 営業' }))
  await userEvent.click(await screen.findByText('閲覧'))
}

describe('作業ロールの切り替え', () => {
  it('トリガーは「作業ロール: <名前>▼」（UI-121）', async () => {
    renderApp('/')
    const trigger = await screen.findByRole('button', { name: '作業ロール: 営業' })
    expect(trigger.textContent).toBe('作業ロール: 営業▼')
  })

  it.each<[string, Handler]>([
    ['500', { status: 500, body: {} }],
    ['通信の失敗', 'network'],
    ['409・拒否でない code（CONFLICT）', { status: 409, body: { code: 'CONFLICT' } }],
  ])(
    '拒否でない失敗（%s）は作業ロールだけを読み直し、業務のメニューは読み直さない（UI-123）',
    async (_name, reply) => {
      const { calls } = renderApp('/', { routes: { 'PUT /api/me/work-role': reply } })
      await findHeading('ホーム')
      await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(1))
      await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(1))
      await chooseRole()
      expect(await screen.findByText(/作業ロールを切り替えられませんでした/)).toBeInTheDocument()
      expect(switchBodies(calls)).toEqual([{ roleId: 2 }])
      await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
      expect(count(calls, 'GET', '/api/me/navigation')).toBe(1)
    },
  )

  it.each([
    ['ROLE_NOT_ASSIGNED', 409],
    ['ROLE_BUSY', 409],
    ['VALIDATION_FAILED', 400],
  ])('拒否（%s）では業務のメニューも読み直す（UI-123）', async (code, status) => {
    const { calls } = renderApp('/', {
      routes: { 'PUT /api/me/work-role': { status, body: { code } } },
    })
    await findHeading('ホーム')
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(1))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(1))
    await chooseRole()
    expect(await screen.findByText(/作業ロールを切り替えられませんでした/)).toBeInTheDocument()
    expect(switchBodies(calls)).toEqual([{ roleId: 2 }])
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    expect(count(calls, 'GET', '/api/me/work-role')).toBe(2)
    // 拒否は成功ではないので、切り替えの知らせは出さない
    expect(screen.queryByText('作業ロールを閲覧に切り替えました')).toBeNull()
  })

  it('成功すると作業ロールと業務のメニューを読み直す（UI-123）', async () => {
    const { calls } = renderApp('/', { routes: { 'PUT /api/me/work-role': { status: 204 } } })
    await findHeading('ホーム')
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(1))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(1))
    await chooseRole()
    expect(await screen.findByText('作業ロールを閲覧に切り替えました')).toBeInTheDocument()
    expect(switchBodies(calls)).toEqual([{ roleId: 2 }])
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
  })

  it('業務データの作成・更新でない画面では確かめず、変更の印も残す（UI-049・UI-124）', async () => {
    const { calls } = renderApp('/test/dirty', {
      routes: { 'PUT /api/me/work-role': { status: 204 } },
    })
    await findHeading('試しの編集')
    await chooseRole()
    expect(await screen.findByText('作業ロールを閲覧に切り替えました')).toBeInTheDocument()
    expect(switchBodies(calls)).toEqual([{ roleId: 2 }])
    // 変更の印が残っているため、道の移動は止まる
    await userEvent.click(screen.getByRole('button', { name: 'ホームへ移る' }))
    expect(await screen.findByRole('alertdialog')).toBeInTheDocument()
  })
})

describe('未ログインになったとき', () => {
  it('サイドバーの開閉の保存を消す（UI-108）', async () => {
    sessionStorage.setItem('mastersmith.nav.expanded', JSON.stringify(['biz:0']))
    renderApp('/')
    await findHeading('ホーム')
    expect(sessionStorage.getItem('mastersmith.nav.expanded')).not.toBeNull()
    // 更新に失敗すると未ログインになる
    await act(async () => {
      await refreshSession()
    })
    expect(await findHeading('ログイン')).toBeInTheDocument()
    expect(sessionStorage.getItem('mastersmith.nav.expanded')).toBeNull()
  })
})

describe('表示のタイムゾーンの読み込みの失敗（UI-082）', () => {
  it('時刻を出す管理の画面の上に帯を1か所だけ出し、読み直せば消す', async () => {
    let n = 0
    renderApp('/admin/users', {
      routes: {
        'GET /api/me/preferences': () =>
          n++ === 0
            ? { status: 500, body: {} }
            : { body: { displayName: 'x', displayTimeZone: 'Asia/Tokyo' } },
      },
    })
    expect(
      await screen.findByText('表示のタイムゾーンを読み込めませんでした。時刻を表示できません。'),
    ).toBeInTheDocument()
    expect(
      screen.getAllByText('表示のタイムゾーンを読み込めませんでした。時刻を表示できません。'),
    ).toHaveLength(1)
    await userEvent.click(screen.getByRole('button', { name: 'もう一度読み込む' }))
    await waitFor(() =>
      expect(
        screen.queryByText('表示のタイムゾーンを読み込めませんでした。時刻を表示できません。'),
      ).toBeNull(),
    )
  })

  it('時刻を出さない管理の画面には出さない', async () => {
    const { calls, router } = renderApp('/admin/roles', {
      routes: { 'GET /api/me/preferences': { status: 500, body: {} } },
    })
    await findHeading('ロール')
    await waitFor(() => expect(count(calls, 'GET', '/api/me/preferences')).toBe(1))
    expect(screen.queryByText(/表示のタイムゾーンを読み込めませんでした/)).toBeNull()
    // 読み込みの失敗はもう反映されている（時刻を出す画面へ移ると、読み直さずに帯が出る）
    await act(async () => {
      await router.navigate('/admin/users')
    })
    expect(await screen.findByText(/表示のタイムゾーンを読み込めませんでした/)).toBeInTheDocument()
    expect(count(calls, 'GET', '/api/me/preferences')).toBe(1)
  })
})

describe('管理の API の 403（UI-040・UI-041）', () => {
  // apiClient は知らせに window.location の道を渡し、シェルは今の画面の道と同じときだけ表示する。
  // テストの振り分けはメモリの中の道なので、ブラウザの道も同じにそろえる
  afterEach(() => window.history.pushState({}, '', '/'))

  it('今の画面の管理の API が 403・ACCESS_DENIED なら、画面の代わりに権限が無い表示を1つだけ出し、ログインの状態を読み直す', async () => {
    window.history.pushState({}, '', '/admin/users')
    const { calls } = renderApp('/admin/users', {
      routes: {
        'GET /api/admin/users': { status: 403, body: { code: 'ACCESS_DENIED' } },
        // 読み直しても管理者のまま（権限が無い表示は振り分けではなく、シェルが出している）
        'POST /api/auth/session/refresh': { body: session() },
      },
    })
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(await findHeading('利用者の管理')).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/auth/session/refresh')).toBe(1))
    expect(count(calls, 'GET', '/api/admin/users?page=1')).toBe(1)
    expect(screen.getAllByText('この画面を使う権限がありません')).toHaveLength(1)
    // 画面の側の読み込み中・失敗の表示を重ねて出さない
    expect(screen.queryByText('利用者を読み込んでいます…')).toBeNull()
    expect(screen.queryByText(/利用者の一覧を読み込めませんでした/)).toBeNull()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    // ホームへ戻ると権限が無い表示は消える
    await userEvent.click(screen.getByRole('link', { name: 'ホームへ戻る' }))
    expect(await findHeading('ホーム')).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).toBeNull()
  })

  it('知らせの道が今の画面の道と違えば（移った後に届いた 403 など）、権限が無い表示を出さない', async () => {
    window.history.pushState({}, '', '/admin/dsl')
    const { calls } = renderApp('/admin/users', {
      routes: {
        'GET /api/admin/users': { status: 403, body: { code: 'ACCESS_DENIED' } },
        'POST /api/auth/session/refresh': { body: session() },
      },
    })
    await findHeading('利用者の管理')
    // 知らせは出ている（ログインの状態は読み直す）が、表示は今の画面のまま
    await waitFor(() => expect(count(calls, 'POST', '/api/auth/session/refresh')).toBe(1))
    expect(screen.queryByText('この画面を使う権限がありません')).toBeNull()
  })

  it('管理の道でも code が ACCESS_DENIED でない 403 では、権限が無い表示を出さず読み直さない', async () => {
    window.history.pushState({}, '', '/admin/roles')
    const { calls } = renderApp('/admin/roles', {
      routes: { 'GET /api/admin/roles': { status: 403, body: { code: 'FORBIDDEN' } } },
    })
    await findHeading('ロール')
    await waitFor(() =>
      expect(calls.some((c) => c.method === 'GET' && c.path.startsWith('/api/admin/roles'))).toBe(
        true,
      ),
    )
    await act(async () => {})
    expect(screen.queryByText('この画面を使う権限がありません')).toBeNull()
    expect(count(calls, 'POST', '/api/auth/session/refresh')).toBe(0)
  })
})
