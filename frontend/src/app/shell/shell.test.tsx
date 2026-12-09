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
import { describe, expect, it } from 'vitest'
import { refreshSession } from '../../shared/api/apiClient'
import { findHeading, renderApp, type Call } from '../../test/harness'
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

  it('拒否でない失敗は作業ロールだけを読み直し、業務のメニューは読み直さない（UI-123）', async () => {
    const { calls } = renderApp('/', {
      routes: { 'PUT /api/me/work-role': { status: 500, body: {} } },
    })
    await findHeading('ホーム')
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(1))
    const nav = count(calls, 'GET', '/api/me/navigation')
    await chooseRole()
    expect(await screen.findByText(/作業ロールを切り替えられませんでした/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
    expect(count(calls, 'GET', '/api/me/navigation')).toBe(nav)
  })

  it('拒否では業務のメニューも読み直す（UI-123）', async () => {
    const { calls } = renderApp('/', {
      routes: { 'PUT /api/me/work-role': { status: 409, body: { code: 'ROLE_BUSY' } } },
    })
    await findHeading('ホーム')
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(1))
    await chooseRole()
    expect(await screen.findByText(/作業ロールを切り替えられませんでした/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    expect(count(calls, 'GET', '/api/me/work-role')).toBe(2)
  })

  it('業務データの作成・更新でない画面では確かめず、変更の印も残す（UI-049・UI-124）', async () => {
    const { calls } = renderApp('/test/dirty', {
      routes: { 'PUT /api/me/work-role': { status: 204 } },
    })
    await findHeading('試しの編集')
    await chooseRole()
    expect(await screen.findByText('作業ロールを閲覧に切り替えました')).toBeInTheDocument()
    expect(count(calls, 'PUT', '/api/me/work-role')).toBe(1)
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
    renderApp('/admin/roles', {
      routes: { 'GET /api/me/preferences': { status: 500, body: {} } },
    })
    await findHeading('ロール')
    await waitFor(() =>
      expect(screen.queryByText(/表示のタイムゾーンを読み込めませんでした/)).toBeNull(),
    )
  })
})
