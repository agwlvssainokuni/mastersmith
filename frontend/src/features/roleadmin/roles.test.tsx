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

const node = (over: Record<string, unknown>) => ({
  schemaName: 'sales',
  tableName: null,
  columnName: null,
  displayName: '販売',
  explicit: { main: null, create: null, delete: null },
  effective: { main: 'NONE', create: false, delete: false },
  inheritedFrom: 'DEFAULT',
  inMenu: true,
  inCurrentDsl: true,
  hasChildren: true,
  ...over,
})

const salesSchema = node({})
const oldSchema = node({ schemaName: 'old', displayName: '旧', inCurrentDsl: false })
const itemsTable = node({
  tableName: 'items',
  displayName: '品目',
  explicit: { main: 'READ', create: true, delete: null },
  effective: { main: 'READ', create: true, delete: false },
  inheritedFrom: 'EXPLICIT',
  inMenu: false,
})
const ordersTable = node({
  tableName: 'orders',
  displayName: '注文',
  effective: { main: 'NONE', create: false, delete: false },
  inheritedFrom: 'SCHEMA',
})
const goneTable = node({ tableName: 'gone', displayName: '消えた表', inCurrentDsl: false })
const priceColumn = node({
  tableName: 'items',
  columnName: 'price',
  displayName: '単価',
  effective: { main: 'READ', create: false, delete: false },
  inheritedFrom: 'TABLE',
  hasChildren: false,
})
const memoColumn = node({
  tableName: 'items',
  columnName: 'memo',
  displayName: 'メモ',
  inCurrentDsl: false,
  hasChildren: false,
})

const P = '/api/admin/roles/1/permissions'

/** 管理の API の権限が無い応答（シェルが権限の無い表示にし、ログイン状態を読み直す。UI-041）。 */
const accessDenied: Reply = { status: 403, body: { code: 'ACCESS_DENIED' } }
/** ログイン状態の読み直し（管理者のまま）。 */
const refreshed: Reply = { body: session() }

const refreshCalls = (calls: Call[]) =>
  calls.filter((c) => c.method === 'POST' && c.path === '/api/auth/session/refresh')

/** シェルは 403 を受けた画面（window.location.pathname）が今の道と同じときだけ権限の無い表示に替えるため、ブラウザの道を合わせる。 */
const openAt = (path: string) => window.history.replaceState(null, '', path)
afterEach(() => window.history.replaceState(null, '', '/'))

function roleRoutes(extra: Record<string, Handler> = {}): Record<string, Handler> {
  return {
    'GET /api/admin/roles/1': { body: { roleId: 1, name: '営業' } },
    [`GET ${P}/schemas`]: { body: { items: [salesSchema, oldSchema] } },
    [`GET ${P}/tables`]: (c) =>
      c.path.includes('schema=sales')
        ? { body: { items: [itemsTable, ordersTable, goneTable] } }
        : { status: 500, body: {} },
    [`GET ${P}/columns`]: (c) =>
      c.path.includes('table=items')
        ? { body: { items: [priceColumn, memoColumn] } }
        : { body: { items: [] } },
    ...extra,
  }
}

describe('ロールの詳細（権限の設定）', () => {
  it('木をたどり、テーブルとカラムの権限を保存する', async () => {
    let reply: Reply = { status: 204 }
    openAt('/admin/roles/1')
    const { container, calls } = renderApp('/admin/roles/1', {
      routes: roleRoutes({ [`PUT ${P}`]: () => reply }),
    })
    expect(await findHeading('ロール: 営業')).toBeInTheDocument()
    expect(await screen.findByText('左の一覧で対象を選んでください。')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: '権限の設定' })).toHaveAttribute('aria-selected', 'true')
    expect(await axe(container)).toHaveNoViolations()
    // 子が読めなければ「読み込めませんでした。」と［もう一度］（子の領域は「<名前>の子」）
    await userEvent.click(screen.getByRole('button', { name: '旧を開く' }))
    const oldChildren = await screen.findByRole('group', { name: '旧の子' })
    expect(await within(oldChildren).findByText(/読み込めませんでした。/)).toBeInTheDocument()
    await userEvent.click(within(oldChildren).getByRole('button', { name: 'もう一度' }))
    await waitFor(() =>
      expect(calls.filter((c) => c.path.includes('tables?schema=old')).length).toBe(2),
    )
    await userEvent.click(screen.getByRole('button', { name: '旧を閉じる' }))
    expect(screen.queryByRole('group', { name: '旧の子' })).not.toBeInTheDocument()
    // 開き直すと読めなかった子を読み直す
    await userEvent.click(screen.getByRole('button', { name: '旧を開く' }))
    await waitFor(() =>
      expect(calls.filter((c) => c.path.includes('tables?schema=old')).length).toBe(3),
    )
    await userEvent.click(screen.getByRole('button', { name: '旧を閉じる' }))

    await userEvent.click(screen.getByRole('button', { name: '販売を開く' }))
    await userEvent.click(await screen.findByRole('button', { name: '品目' }))
    expect(await screen.findByRole('heading', { name: 'テーブルの設定: 品目' })).toBeInTheDocument()
    expect(screen.getByText('業務のメニュー: 出ない')).toBeInTheDocument()
    expect(
      screen.getByText('READ（明示） / CREATE 可（明示） / DELETE 不可', { exact: false }),
    ).toBeInTheDocument()
    expect(await screen.findByText('READ（テーブル 品目 から継承）')).toBeInTheDocument()
    expect(screen.getByText('この設定は今の DSL に無いため使われていません。')).toBeInTheDocument()
    expect(screen.getByText('変更はありません')).toBeInTheDocument()
    // カラムは主権限だけ（CREATE・DELETE は無い）
    expect(screen.getByLabelText('単価の主権限')).toBeInTheDocument()
    expect(screen.queryByLabelText('単価の CREATE')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('単価の DELETE')).not.toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()

    await userEvent.selectOptions(screen.getByLabelText('品目の主権限'), 'FULL')
    await userEvent.selectOptions(screen.getByLabelText('品目の CREATE'), '')
    await userEvent.selectOptions(screen.getByLabelText('品目の DELETE'), 'false')
    await userEvent.selectOptions(screen.getByLabelText('単価の主権限'), 'NONE')
    expect(screen.getByText('保存していない変更: 2 件')).toBeInTheDocument()
    expect(screen.getAllByText('（未保存）').length).toBe(2)
    // 元に戻すと未保存から外れる
    await userEvent.selectOptions(screen.getByLabelText('単価の主権限'), '')
    expect(screen.getByText('保存していない変更: 1 件')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('単価の主権限'), 'NONE')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('保存しました。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({
      scope: { schemaName: 'sales', tableName: 'items' },
      entries: [
        {
          schemaName: 'sales',
          tableName: 'items',
          main: 'FULL',
          create: null,
          delete: false,
        },
        { schemaName: 'sales', tableName: 'items', columnName: 'price', main: 'NONE' },
      ],
    })
    expect(await screen.findByText('変更はありません')).toBeInTheDocument()
    // 変更が無ければ保存しない
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(calls.filter((c) => c.method === 'PUT').length).toBe(1)

    // 保存の失敗のいろいろ（変更を作り直しながら）
    const change = async () => {
      await userEvent.selectOptions(await screen.findByLabelText('品目の主権限'), 'NONE')
      await screen.findByText('保存していない変更: 1 件')
    }
    const saveAndSee = async (text: string) => {
      await userEvent.click(screen.getByRole('button', { name: '保存' }))
      expect(await screen.findByText(text)).toBeInTheDocument()
    }
    await change()
    reply = { status: 409, body: { code: 'PERMISSION_TARGET_NOT_IN_DSL' } }
    await saveAndSee('保存しようとした対象が今の DSL にありません。')
    reply = { status: 404, body: { code: 'ROLE_NOT_FOUND' } }
    await saveAndSee('このロールはありません。')
    reply = { status: 409, body: { code: 'ROLE_BUSY' } }
    await saveAndSee('ほかの操作と重なりました。少し待ってからもう一度お試しください。')
    reply = 'network'
    await saveAndSee('操作できませんでした。もう一度お試しください。')
    // ACCESS_DENIED でない 403（シェルは扱わない）は、ほかの失敗と同じく知らせ、未保存の変更を残す
    await userEvent.click(screen.getByRole('button', { name: '知らせを閉じる' }))
    reply = { status: 403, body: { code: 'FORBIDDEN' } }
    const puts = calls.filter((c) => c.method === 'PUT').length
    await saveAndSee('操作できませんでした。もう一度お試しください。')
    expect(calls.filter((c) => c.method === 'PUT').length).toBe(puts + 1)
    await waitFor(() => expect(screen.getByRole('button', { name: '保存' })).toHaveFocus())
    expect(screen.getByText('保存していない変更: 1 件')).toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
    reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    await saveAndSee('変わる点がありませんでした。')
    expect(await screen.findByText('変更はありません')).toBeInTheDocument()
    await change()
    await userEvent.click(screen.getByRole('button', { name: '変更を取り消す' }))
    expect(screen.getByText('変更はありません')).toBeInTheDocument()
    await change()
    reply = { status: 409, body: { code: 'DSL_NOT_APPLIED' } }
    await saveAndSee('権限を設定する対象がありません。DSL の管理の画面で DSL を適用してください。')
    expect(screen.getByRole('link', { name: 'DSL の管理へ' })).toHaveAttribute('href', '/admin/dsl')
  })

  it('子が空なら「ありません。」', async () => {
    renderApp('/admin/roles/1', {
      routes: roleRoutes({ [`GET ${P}/tables`]: { body: { items: [] } } }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '販売を開く' }))
    const children = await screen.findByRole('group', { name: '販売の子' })
    expect(await within(children).findByText('ありません。')).toBeInTheDocument()
  })

  it('今の DSL に無い対象があったら、読み直して残る対象の写しだけを残す', async () => {
    let gone = false
    renderApp('/admin/roles/1', {
      routes: roleRoutes({
        [`PUT ${P}`]: () => {
          gone = true
          return { status: 409, body: { code: 'PERMISSION_TARGET_NOT_IN_DSL' } }
        },
        // 保存の拒否の後は、単価が今の DSL に無くなる
        [`GET ${P}/columns`]: () => ({
          body: { items: gone ? [{ ...priceColumn, inCurrentDsl: false }] : [priceColumn] },
        }),
      }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '販売を開く' }))
    await userEvent.click(await screen.findByRole('button', { name: '品目' }))
    await userEvent.selectOptions(await screen.findByLabelText('品目の主権限'), 'FULL')
    await userEvent.selectOptions(await screen.findByLabelText('単価の主権限'), 'NONE')
    expect(screen.getByText('保存していない変更: 2 件')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(
      await screen.findByText('保存しようとした対象が今の DSL にありません。'),
    ).toBeInTheDocument()
    expect(await screen.findByText('保存していない変更: 1 件')).toBeInTheDocument()
    expect(screen.queryByLabelText('単価の主権限')).not.toBeInTheDocument()
    // 残る対象（品目）の変更はそのまま
    expect(screen.getByLabelText('品目の主権限')).toHaveValue('FULL')
  })

  it('CREATE を不可・DELETE を可にして保存する', async () => {
    const { calls } = renderApp('/admin/roles/1', {
      routes: roleRoutes({ [`PUT ${P}`]: { status: 204 } }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '販売' }))
    await screen.findByRole('heading', { name: 'スキーマの設定: 販売' })
    await userEvent.selectOptions(screen.getByLabelText('販売の CREATE'), 'false')
    await userEvent.selectOptions(screen.getByLabelText('販売の DELETE'), 'true')
    expect(screen.getByText('保存していない変更: 1 件')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('保存しました。')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toEqual([
      {
        scope: { schemaName: 'sales' },
        entries: [{ schemaName: 'sales', main: null, create: false, delete: true }],
      },
    ])
  })

  it('保存が権限なし（ACCESS_DENIED）なら、シェルが権限の無い表示にし、画面の知らせは出さない', async () => {
    openAt('/admin/roles/1')
    const { calls } = renderApp('/admin/roles/1', {
      routes: roleRoutes({
        [`PUT ${P}`]: accessDenied,
        'POST /api/auth/session/refresh': refreshed,
      }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '販売' }))
    await userEvent.selectOptions(await screen.findByLabelText('販売の主権限'), 'READ')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(screen.getAllByText('この画面を使う権限がありません')).toHaveLength(1)
    expect(await findHeading('ロール')).toBeInTheDocument()
    expect(screen.queryByRole('tab', { name: '権限の設定' })).not.toBeInTheDocument()
    expect(
      screen.queryByText('操作できませんでした。もう一度お試しください。'),
    ).not.toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toEqual([
      {
        scope: { schemaName: 'sales' },
        entries: [{ schemaName: 'sales', main: 'READ', create: null, delete: null }],
      },
    ])
    await waitFor(() => expect(refreshCalls(calls)).toHaveLength(1))
  })

  it('スキーマの権限を保存し、継承の表示を見る', async () => {
    const { calls } = renderApp('/admin/roles/1', {
      routes: roleRoutes({ [`PUT ${P}`]: { status: 204 } }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '販売' }))
    expect(await screen.findByRole('heading', { name: 'スキーマの設定: 販売' })).toBeInTheDocument()
    expect(screen.getByText(/NONE（既定）/)).toBeInTheDocument()
    expect(screen.queryByText(/業務のメニュー/)).not.toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('販売の主権限'), 'READ')
    await userEvent.selectOptions(screen.getByLabelText('販売の CREATE'), 'true')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('保存しました。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({
      scope: { schemaName: 'sales' },
      entries: [{ schemaName: 'sales', main: 'READ', create: true, delete: null }],
    })
    // 継承元がスキーマのテーブル、カラムの無いテーブル
    await userEvent.click(screen.getByRole('button', { name: '販売を開く' }))
    await userEvent.click(await screen.findByRole('button', { name: '注文' }))
    expect(await screen.findByText(/NONE（スキーマ 販売 から継承）/)).toBeInTheDocument()
    expect(screen.getByText('業務のメニュー: 出る')).toBeInTheDocument()
    expect(await screen.findByText('カラムがありません。')).toBeInTheDocument()
  })

  it('今の DSL に無い設定を消す', async () => {
    let reply: Reply = { status: 204 }
    const { calls } = renderApp('/admin/roles/1', {
      routes: roleRoutes({ [`POST ${P}/clear`]: () => reply }),
    })
    await userEvent.click(await screen.findByRole('button', { name: /^旧⚠/ }))
    expect(await screen.findByRole('heading', { name: 'スキーマの設定: 旧' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '設定を消す' }))
    expect(await screen.findByText('設定を消しました。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
      targets: [{ schemaName: 'old' }],
    })
    reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    await userEvent.click(await screen.findByRole('button', { name: '設定を消す' }))
    expect(await screen.findByText('消す設定はありませんでした。')).toBeInTheDocument()
    reply = { status: 500, body: {} }
    await userEvent.click(await screen.findByRole('button', { name: '設定を消す' }))
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()

    // テーブルとカラムの設定を消す
    reply = { status: 204 }
    await userEvent.click(screen.getByRole('button', { name: '販売を開く' }))
    await userEvent.click(await screen.findByRole('button', { name: /^消えた表⚠/ }))
    expect(
      await screen.findByRole('heading', { name: 'テーブルの設定: 消えた表' }),
    ).toBeInTheDocument()
    expect(await screen.findByText('カラムがありません。')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '設定を消す' }))
    await waitFor(() =>
      expect(calls.filter((c) => c.method === 'POST').at(-1)?.body).toEqual({
        targets: [{ schemaName: 'sales', tableName: 'gone' }],
      }),
    )
    await userEvent.click(screen.getByRole('button', { name: '品目' }))
    await screen.findByText('READ（テーブル 品目 から継承）')
    const columnLoads = calls.filter((c) => c.path.startsWith(`${P}/columns`)).length
    await userEvent.click(screen.getByRole('button', { name: '設定を消す' }))
    await waitFor(() =>
      expect(calls.filter((c) => c.method === 'POST').at(-1)?.body).toEqual({
        targets: [{ schemaName: 'sales', tableName: 'items', columnName: 'memo' }],
      }),
    )
    await waitFor(() =>
      expect(calls.filter((c) => c.path.startsWith(`${P}/columns`)).length).toBe(columnLoads + 1),
    )
  })

  it('未保存の変更があると対象やタブを替える前に確かめる', async () => {
    renderApp('/admin/roles/1', {
      routes: roleRoutes({
        'GET /api/admin/roles/1/assignments': { body: { users: [], groups: [] } },
      }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '販売' }))
    await userEvent.selectOptions(await screen.findByLabelText('販売の主権限'), 'FULL')
    expect(screen.getByText('保存していない変更: 1 件')).toBeInTheDocument()
    // 留まると変更が残る
    await userEvent.click(screen.getByRole('button', { name: /^旧⚠/ }))
    let dialog = await screen.findByRole('alertdialog', { name: '保存していない変更' })
    await userEvent.click(within(dialog).getByRole('button', { name: '留まる' }))
    expect(screen.getByLabelText('販売の主権限')).toHaveValue('FULL')
    // 移ると変更を捨てる
    await userEvent.click(screen.getByRole('button', { name: /^旧⚠/ }))
    dialog = await screen.findByRole('alertdialog', { name: '保存していない変更' })
    await userEvent.click(within(dialog).getByRole('button', { name: '移る' }))
    expect(await screen.findByRole('heading', { name: 'スキーマの設定: 旧' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '販売' }))
    expect(await screen.findByLabelText('販売の主権限')).toHaveValue('')
    expect(screen.getByText('変更はありません')).toBeInTheDocument()
    // 変更が無ければ確かめずにタブを替える
    await userEvent.click(screen.getByRole('tab', { name: '割り当て' }))
    expect(await screen.findByText('利用者の割り当てはありません。')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: '割り当て' })).toHaveAttribute('aria-selected', 'true')
    await userEvent.click(screen.getByRole('tab', { name: '権限の設定' }))
    expect(await screen.findByText('左の一覧で対象を選んでください。')).toBeInTheDocument()
  })

  it('スキーマが1つなら選んで開く・カラムを読めない', async () => {
    renderApp('/admin/roles/1', {
      routes: roleRoutes({
        [`GET ${P}/schemas`]: { body: { items: [salesSchema] } },
        [`GET ${P}/columns`]: { status: 500, body: {} },
      }),
    })
    expect(await screen.findByRole('heading', { name: 'スキーマの設定: 販売' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: '品目' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '販売を閉じる' })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
    await userEvent.click(screen.getByRole('button', { name: '品目' }))
    expect(await screen.findByText('カラムを読み込めませんでした。')).toBeInTheDocument()
  })

  it('対象が無い・DSL が未適用・読み込めない', async () => {
    const first = renderApp('/admin/roles/1', {
      routes: roleRoutes({ [`GET ${P}/schemas`]: { body: { items: [] } } }),
    })
    expect(await screen.findByText('ありません。')).toBeInTheDocument()
    first.unmount()
    const second = renderApp('/admin/roles/1', {
      routes: roleRoutes({
        [`GET ${P}/schemas`]: { status: 409, body: { code: 'DSL_NOT_APPLIED' } },
      }),
    })
    expect(
      await screen.findByText(
        /権限を設定する対象がありません。DSL の管理の画面で DSL を適用してください。/,
      ),
    ).toBeInTheDocument()
    second.unmount()
    let reply: Reply = { status: 500, body: {} }
    renderApp('/admin/roles/1', { routes: roleRoutes({ [`GET ${P}/schemas`]: () => reply }) })
    expect(await screen.findByText('読み込めませんでした。')).toBeInTheDocument()
    reply = { body: { items: [salesSchema] } }
    await userEvent.click(screen.getByRole('button', { name: 'もう一度' }))
    expect(await screen.findByRole('heading', { name: 'スキーマの設定: 販売' })).toBeInTheDocument()
  })

  it('ロールが無い・正しくない番号・読み込めない', async () => {
    const first = renderApp('/admin/roles/9', {
      routes: { 'GET /api/admin/roles/9': { status: 404, body: { code: 'ROLE_NOT_FOUND' } } },
    })
    expect(await findHeading('このロールはありません。')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'ロールの一覧へ' })).toHaveAttribute(
      'href',
      '/admin/roles',
    )
    first.unmount()
    const second = renderApp('/admin/roles/0')
    expect(await findHeading('このロールはありません。')).toBeInTheDocument()
    second.unmount()
    renderApp('/admin/roles/1', { routes: { 'GET /api/admin/roles/1': 'network' } })
    expect(await screen.findByText('読み込めませんでした。')).toBeInTheDocument()
  })
})

const user = (
  userId: number,
  displayName: string,
  sources: { type: string; groupId: number | null; name: string | null }[],
  suspended = false,
) => ({ userId, displayName, email: `u${userId}@example.com`, suspended, sources })

const DIRECT = { type: 'DIRECT', groupId: null, name: null }
const viaGroup = { type: 'GROUP', groupId: 7, name: '営業部' }

function assignRoutes(extra: Record<string, Handler> = {}): Record<string, Handler> {
  return {
    'GET /api/admin/roles/1': { body: { roleId: 1, name: '営業' } },
    'GET /api/admin/roles/1/assignments': {
      body: {
        users: [
          user(1, '山田 一郎', [DIRECT]),
          user(2, '鈴木 次郎', [DIRECT, viaGroup], true),
          user(3, '佐藤 三郎', [viaGroup]),
        ],
        groups: [{ groupId: 7, name: '営業部' }],
      },
    },
    ...extra,
  }
}

describe('ロールの詳細（割り当て）', () => {
  it('利用者を外す（作業ロールの案内・やめる・結果のいろいろ）', async () => {
    let roles: Reply = {
      body: [
        { roleId: 3, name: '閲覧', sources: [DIRECT] },
        { roleId: 1, name: '営業', sources: [DIRECT] },
        { roleId: 2, name: '経理', sources: [DIRECT] },
      ],
    }
    let reply: Reply = { status: 204 }
    const { container, calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({
        'GET /api/admin/users/1/roles': () => roles,
        'DELETE /api/admin/roles/1/assignments/users/1': () => reply,
      }),
    })
    expect(await findHeading('ロール: 営業')).toBeInTheDocument()
    expect(await screen.findByText('山田 一郎')).toBeInTheDocument()
    expect(screen.getByText('鈴木 次郎 （利用停止）')).toBeInTheDocument()
    expect(screen.getByText('直接・グループ 営業部', { exact: false })).toBeInTheDocument()
    // グループ経由だけの利用者は外せない
    expect(screen.queryByRole('button', { name: '佐藤 三郎を外す' })).not.toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()

    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    let dialog = await screen.findByRole('alertdialog', { name: '割り当てを外す' })
    expect(
      within(dialog).getByText(
        '山田 一郎さんの作業ロールがこのロールなら、外した後は 経理 に変わります。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    expect(calls.some((c) => c.method === 'DELETE')).toBe(false)

    await userEvent.click(screen.getByRole('button', { name: '山田 一郎を外す' }))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '外す' }))
    expect(await screen.findByText('山田 一郎さんから営業を外しました。')).toBeInTheDocument()

    roles = { body: [{ roleId: 1, name: '営業', sources: [DIRECT] }] }
    reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    await userEvent.click(await screen.findByRole('button', { name: '山田 一郎を外す' }))
    dialog = await screen.findByRole('alertdialog')
    expect(
      within(dialog).getByText(
        '山田 一郎さんの作業ロールがこのロールなら、外した後は作業ロールが無くなります。',
      ),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '外す' }))
    expect(await screen.findByText('すでに外れています。')).toBeInTheDocument()

    roles = { status: 500, body: {} }
    reply = 'network'
    await userEvent.click(await screen.findByRole('button', { name: '山田 一郎を外す' }))
    dialog = await screen.findByRole('alertdialog')
    expect(
      within(dialog).getByText(/別のロールに変わるか、作業ロールが無くなります/),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '外す' }))
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE').length).toBe(3)
  })

  it('グループ経由もある利用者は確かめずに外す', async () => {
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({
        'GET /api/admin/users/2/roles': {
          body: [{ roleId: 1, name: '営業', sources: [DIRECT, { type: 'GROUP' }] }],
        },
        'DELETE /api/admin/roles/1/assignments/users/2': { status: 204 },
      }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '鈴木 次郎を外す' }))
    expect(await screen.findByText('鈴木 次郎さんから営業を外しました。')).toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE').map((c) => c.path)).toEqual([
      '/api/admin/roles/1/assignments/users/2',
    ])
  })

  it('利用者を外すのが ACCESS_DENIED でない 403 なら、ほかの失敗と同じく知らせる', async () => {
    openAt('/admin/roles/1/assignments')
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({
        'GET /api/admin/users/2/roles': {
          body: [{ roleId: 1, name: '営業', sources: [DIRECT, { type: 'GROUP' }] }],
        },
        'DELETE /api/admin/roles/1/assignments/users/2': { status: 403, body: { code: 'X' } },
      }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '鈴木 次郎を外す' }))
    await waitFor(() =>
      expect(calls.some((c) => c.path === '/api/admin/roles/1/assignments/users/2')).toBe(true),
    )
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    // 外した後は割り当てを読み直す。シェルは扱わず、ログイン状態も読み直さない
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/roles/1/assignments')).toHaveLength(2),
    )
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(refreshCalls(calls)).toHaveLength(0)
  })

  it('グループを外す', async () => {
    let reply: Reply = { status: 204 }
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({ 'DELETE /api/admin/roles/1/assignments/groups/7': () => reply }),
    })
    await userEvent.click(await screen.findByRole('button', { name: '営業部を外す' }))
    expect(await screen.findByText('営業部から営業を外しました。')).toBeInTheDocument()
    reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    await userEvent.click(await screen.findByRole('button', { name: '営業部を外す' }))
    expect(await screen.findByText('すでに外れています。')).toBeInTheDocument()
    reply = { status: 500, body: {} }
    await userEvent.click(await screen.findByRole('button', { name: '営業部を外す' }))
    expect(
      await screen.findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    reply = { status: 409, body: { code: 'ROLE_BUSY' } }
    await userEvent.click(await screen.findByRole('button', { name: '営業部を外す' }))
    expect(
      await screen.findByText('ほかの操作と重なりました。少し待ってからもう一度お試しください。'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE').length).toBe(4)
  })

  it('確かめなしで外す待ちが 5 秒を超えたら案内し、最中の押下は捨てる', async () => {
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({ 'DELETE /api/admin/roles/1/assignments/groups/7': { status: 204 } }),
    })
    await screen.findByRole('button', { name: '営業部を外す' })
    const release = holdFetch((_url, method) => method === 'DELETE')
    const restore = hurrySlow()
    await userEvent.click(screen.getByRole('button', { name: '営業部を外す' }))
    await userEvent.click(screen.getByRole('button', { name: '営業部を外す' }))
    expect(
      await screen.findByText('時間がかかっています。そのままお待ちください。'),
    ).toBeInTheDocument()
    restore()
    release()
    expect(await screen.findByText('営業部から営業を外しました。')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'DELETE').length).toBe(1)
  })

  it('利用者を足す', async () => {
    let reply: Reply = { status: 201, body: {} }
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({
        'GET /api/admin/users': {
          body: {
            items: [
              { userId: 1, displayName: '山田 一郎', email: 'u1@example.com', suspended: false },
              { userId: 3, displayName: '佐藤 三郎', email: 'u3@example.com', suspended: false },
              { userId: 4, displayName: '高橋 四郎', email: 'u4@example.com', suspended: false },
              { userId: 5, displayName: '田中 五郎', email: 'u5@example.com', suspended: false },
            ],
            total: 4,
          },
        },
        'POST /api/admin/roles/1/assignments': () => reply,
      }),
    })
    await screen.findByText('山田 一郎')
    await userEvent.click(screen.getByRole('button', { name: '利用者を足す' }))
    const dialog = await screen.findByRole('dialog', { name: '利用者を足す' })
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('4 件見つかりました。')).toBeInTheDocument()
    // 直接の割り当てがある利用者だけが済み（グループ経由の佐藤さんは足せる）
    expect(within(dialog).getAllByText('割り当て済み').length).toBe(1)
    await userEvent.click(within(dialog).getByRole('button', { name: '佐藤 三郎を足す' }))
    expect(await within(dialog).findByText('佐藤 三郎さんに割り当てました。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ userId: 3 })
    reply = { status: 409, body: { code: 'ROLE_NO_CHANGE' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '高橋 四郎を足す' }))
    expect(await within(dialog).findByText('すでに割り当てられています。')).toBeInTheDocument()
    reply = { status: 500, body: {} }
    await userEvent.click(within(dialog).getByRole('button', { name: '田中 五郎を足す' }))
    expect(
      await within(dialog).findByText('操作できませんでした。もう一度お試しください。'),
    ).toBeInTheDocument()
    reply = { status: 409, body: { code: 'ROLE_BUSY' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '田中 五郎を足す' }))
    expect(
      await within(dialog).findByText(
        'ほかの操作と重なりました。少し待ってからもう一度お試しください。',
      ),
    ).toBeInTheDocument()
    await userEvent.keyboard('{Escape}')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('利用者を足すの検索（長すぎる・読めない・見つからない）', async () => {
    let users: Reply = { status: 500, body: {} }
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({ 'GET /api/admin/users': () => users }),
    })
    await screen.findByText('山田 一郎')
    await userEvent.click(screen.getByRole('button', { name: '利用者を足す' }))
    const dialog = await screen.findByRole('dialog', { name: '利用者を足す' })
    const searches = () => calls.filter((c) => c.path.startsWith('/api/admin/users?'))
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('読み込めませんでした。')).toBeInTheDocument()
    const query = within(dialog).getByLabelText('氏名かメールアドレス')
    await userEvent.click(query)
    await userEvent.paste('x'.repeat(255))
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(
      within(dialog).getByText('検索の文字は 254 文字以内で入れてください。'),
    ).toBeInTheDocument()
    expect(searches()).toHaveLength(1)
    users = { body: { items: [], total: 0 } }
    await userEvent.clear(query)
    await userEvent.type(query, 'none')
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('見つかりませんでした。')).toBeInTheDocument()
    expect(searches().map((c) => c.path)).toEqual([
      '/api/admin/users?page=1',
      '/api/admin/users?page=1&q=none',
    ])
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
  })

  it('グループを足す（ページを送る）', async () => {
    const groups = (from: number, count: number) =>
      Array.from({ length: count }, (_, i) => ({ groupId: from + i, name: `G${from + i}` }))
    const { calls } = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({
        'GET /api/admin/roles/1/assignments': {
          body: { users: [], groups: [{ groupId: 1, name: 'G1' }] },
        },
        'GET /api/admin/groups': (c) =>
          c.path.endsWith('page=2')
            ? { body: { items: groups(21, 5), total: 25 } }
            : { body: { items: groups(1, 20), total: 25 } },
        'POST /api/admin/roles/1/assignments': { status: 201, body: {} },
      }),
    })
    expect(await screen.findByText('利用者の割り当てはありません。')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'グループを足す' }))
    const dialog = await screen.findByRole('dialog', { name: 'グループを足す' })
    expect(await within(dialog).findByText('25 件見つかりました。')).toBeInTheDocument()
    expect(within(dialog).getByText('割り当て済み')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '前へ' }))
    await userEvent.click(within(dialog).getByRole('button', { name: '次へ' }))
    expect(await within(dialog).findByText('G25')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '次へ' }))
    await userEvent.click(within(dialog).getByRole('button', { name: 'G22を足す' }))
    expect(await within(dialog).findByText('G22に割り当てました。')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ groupId: 22 })
    await userEvent.click(within(dialog).getByRole('button', { name: '前へ' }))
    expect(await within(dialog).findByText('G20')).toBeInTheDocument()
    expect(calls.filter((c) => c.path.startsWith('/api/admin/groups?')).map((c) => c.path)).toEqual(
      ['/api/admin/groups?page=1', '/api/admin/groups?page=2', '/api/admin/groups?page=1'],
    )
  })

  it('割り当てが無い・読み込めない', async () => {
    const first = renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({
        'GET /api/admin/roles/1/assignments': { body: { users: [], groups: [] } },
      }),
    })
    expect(await screen.findByText('グループの割り当てはありません。')).toBeInTheDocument()
    first.unmount()
    renderApp('/admin/roles/1/assignments', {
      routes: assignRoutes({ 'GET /api/admin/roles/1/assignments': { status: 500, body: {} } }),
    })
    expect(await screen.findByText('割り当てを読み込めませんでした。')).toBeInTheDocument()
  })
})
