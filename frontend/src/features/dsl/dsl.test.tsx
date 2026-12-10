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

import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { axe } from 'vitest-axe'
import { findHeading, renderApp, session, type Handler, type Reply } from '../../test/harness'

const HASH_A = 'a'.repeat(64)
const HASH_B = 'b'.repeat(64)

const appliedRef = {
  revisionId: 'r1',
  dslHash: HASH_A,
  source: 'GENERATED',
  by: { userId: 'u1', email: 'admin@example.com' },
  at: '2026-12-01T00:00:00Z',
}
const previewRef = {
  previewId: 'p1',
  dslHash: HASH_B,
  source: 'UPLOAD',
  by: null,
  at: '2026-12-02T00:00:00Z',
}

const statusWithPreview = {
  applied: appliedRef,
  preview: previewRef,
  appliedUnreadable: false,
  prunedMenuItems: 0,
}
const statusEmpty = { applied: null, preview: null, appliedUnreadable: false, prunedMenuItems: 0 }

const previewData = {
  ...previewRef,
  summary: {
    schemaCount: 1,
    tableCount: 4,
    viewCount: 1,
    columnCount: 3,
    menuTree: [
      {
        label: { ja: '営業', en: 'Sales' },
        table: null,
        children: [
          {
            label: { ja: null, en: 'Employees' },
            table: { schema: 'sales', name: 'emp' },
            children: [],
          },
        ],
      },
    ],
    missingDisplayNames: [{ path: 'sales.emp.name', language: 'en' }],
    missingDisplayNameTotal: 3,
  },
  diff: {
    appliedExists: true,
    schemas: [
      {
        name: 'sales',
        change: 'CHANGED',
        label: { ja: '営業', en: null },
        tables: [
          {
            name: 'emp',
            change: 'CHANGED',
            columns: [
              { name: 'salary', change: 'CHANGED', changedItems: ['型', '桁'] },
              { name: 'id', change: 'UNCHANGED', changedItems: [] },
            ],
          },
          { name: 'dept', change: 'UNCHANGED', columns: [] },
          { name: 'old_t', change: 'REMOVED', columns: [] },
          { name: 'new_t', change: 'ADDED', columns: [] },
        ],
      },
    ],
  },
  warnings: [
    { kind: 'TABLE_MISSING', path: 'sales.new_t', message: 'テーブルが無い' },
    { kind: 'TARGET_UNAVAILABLE', path: 'target', message: '接続できない' },
  ],
}

const history = [
  { ...appliedRef, current: true },
  {
    revisionId: 'r 0',
    dslHash: HASH_B,
    source: 'UPLOAD',
    by: null,
    at: '2026-11-01T00:00:00Z',
    current: false,
  },
]

/** 管理の API の権限が無い応答（シェルが権限の無い表示にし、ログイン状態を読み直す。UI-041）。 */
const accessDenied: Reply = { status: 403, body: { code: 'ACCESS_DENIED' } }
/** ログイン状態の読み直し（管理者のまま）。 */
const refreshed: Reply = { body: session() }

const invalid = (errors: unknown[], total?: number) => ({
  status: 422,
  body: { code: 'DSL_INVALID', errors, ...(total === undefined ? {} : { total }) },
})

function routes(extra: Record<string, Handler> = {}): Record<string, Handler> {
  return {
    'GET /api/admin/dsl/status': { body: statusWithPreview },
    'GET /api/admin/dsl/preview': { body: previewData },
    'GET /api/admin/dsl/history': { body: history },
    ...extra,
  }
}

const tab = (name: string) => screen.getByRole('tab', { name })
const button = (name: string | RegExp) => screen.getByRole('button', { name })

let clickSpy: ReturnType<typeof vi.spyOn>
const createObjectURL = vi.fn(() => 'blob:dsl')
const revokeObjectURL = vi.fn()

beforeEach(() => {
  clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  Object.assign(URL, { createObjectURL, revokeObjectURL })
  createObjectURL.mockClear()
  revokeObjectURL.mockClear()
})

afterEach(() => {
  clickSpy.mockRestore()
  window.history.replaceState(null, '', '/')
})

/** シェルは 403 を受けた画面（window.location.pathname）が今の道と同じときだけ権限の無い表示に替えるため、ブラウザの道を合わせる。 */
const openAtDsl = () => window.history.replaceState(null, '', '/admin/dsl')

describe('DSL の状態とプレビュー', () => {
  it('状態・要約・違い・警告・メニューを示し、開け閉めできる', async () => {
    const { container } = renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/status': {
          body: { ...statusWithPreview, appliedUnreadable: true, prunedMenuItems: 2 },
        },
      }),
    })
    await findHeading('DSL')
    expect(await screen.findByText(/検証を通りました/)).toBeInTheDocument()
    expect(await screen.findByText('適用中の DSL は使われていません')).toBeInTheDocument()
    expect(
      screen.getByText('深すぎるメニューの項目を 2 件表示していません（上限 8 段）。'),
    ).toBeInTheDocument()
    expect(screen.getByText('生成')).toBeInTheDocument()
    expect(screen.getByText('アップロード')).toBeInTheDocument()
    expect(screen.getByText('不明')).toBeInTheDocument()
    expect(screen.getAllByText(HASH_A).length).toBeGreaterThan(0)
    expect(screen.getByText(/対象DB と照合できませんでした/)).toBeInTheDocument()
    expect(screen.getByText(/対象DB との食い違いが 1件あります/)).toBeInTheDocument()
    expect(screen.getByText('テーブル 4（うちビュー 1）')).toBeInTheDocument()
    expect(screen.getByText('増えた 1・減った 1・変わった 1')).toBeInTheDocument()
    expect(screen.getByText('スキーマ sales（営業）')).toBeInTheDocument()
    expect(screen.getByText('対象DB に無いテーブル', { exact: false })).toBeInTheDocument()
    expect(screen.getByText('テーブルが無い', { exact: false })).toBeInTheDocument()
    expect(screen.getByText('Employees（sales.emp）', { exact: false })).toBeInTheDocument()
    expect(screen.queryByText('dept')).not.toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()

    // 表示名の未設定の場所（残りがあれば残りの件数を添える）
    await userEvent.click(button('場所を見る'))
    expect(screen.getByText('sales.emp.name')).toBeInTheDocument()
    expect(screen.getByText('先頭の 1件を表示しています（残り 2件）。')).toBeInTheDocument()

    // すべて表示とカラムの違い
    await userEvent.click(screen.getByRole('switch', { name: 'すべて表示' }))
    expect(screen.getByText('dept', { exact: false })).toBeInTheDocument()
    await userEvent.click(button('emp のカラムの違いを開く'))
    expect(screen.getByText('salary: 変わった (型・桁)')).toBeInTheDocument()
    expect(screen.getByText('id: 変わらない')).toBeInTheDocument()
    await userEvent.click(button('emp のカラムの違いを閉じる'))
    expect(screen.queryByText('salary: 変わった (型・桁)')).not.toBeInTheDocument()

    // メニューの木
    await userEvent.click(button('営業を閉じる'))
    expect(screen.queryByText('Employees（sales.emp）', { exact: false })).not.toBeInTheDocument()
    await userEvent.click(button('営業を開く'))
    expect(screen.getByText('Employees（sales.emp）', { exact: false })).toBeInTheDocument()
  })

  it('適用中が無い・違いが無い・警告とメニューが無い', async () => {
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/preview': {
          body: {
            ...previewData,
            summary: { ...previewData.summary, menuTree: [], missingDisplayNameTotal: 0 },
            diff: {
              appliedExists: true,
              schemas: [
                {
                  name: 'sales',
                  change: 'UNCHANGED',
                  label: { ja: null, en: null },
                  tables: [{ name: 'dept', change: 'UNCHANGED', columns: [] }],
                },
              ],
            },
            warnings: [],
          },
        },
      }),
    })
    expect(await screen.findByText(/適用中の DSL との違いはありません/)).toBeInTheDocument()
    expect(screen.getByText('対象DB との食い違いはありません')).toBeInTheDocument()
    expect(screen.getByText('メニューはありません')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '場所を見る' })).not.toBeInTheDocument()
  })

  it('適用中の DSL がまだ無い', async () => {
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/status': { body: { ...statusWithPreview, applied: null } },
        'GET /api/admin/dsl/preview': {
          body: { ...previewData, diff: { ...previewData.diff, appliedExists: false } },
        },
      }),
    })
    expect(await screen.findByText(/すべてのテーブルとカラムを「増えた」/)).toBeInTheDocument()
    expect(screen.getByText('まだ適用していません')).toBeInTheDocument()
  })

  it('読めないプレビューの誤りを示し、ダウンロードと破棄ができる', async () => {
    let download: Reply = {
      status: 200,
      body: 'version: 1\n',
      headers: {
        'Content-Type': 'application/yaml',
        'Content-Disposition': 'attachment; filename="dsl.yaml"; filename*=UTF-8\'\'%E3%81%82.yaml',
      },
    }
    const { container, calls } = renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/preview': invalid(
          [
            { kind: 'SYNTAX', line: 3, column: 5, path: 'schemas[0]', message: '構文の誤り' },
            { kind: 'WHATEVER', line: null, column: null, path: null, message: '別の誤り' },
          ],
          5,
        ),
        'GET /api/admin/dsl/preview/download': () => download,
        'DELETE /api/admin/dsl/preview': { status: 204 },
      }),
    })
    expect(await screen.findByText('このプレビューは今の書式で読めません')).toBeInTheDocument()
    expect(screen.getByText('DSL に誤りが 5件あります。受け付けていません。')).toBeInTheDocument()
    expect(screen.getByText('構文')).toBeInTheDocument()
    expect(screen.getByText('WHATEVER')).toBeInTheDocument()
    expect(screen.getByText('先頭の 2件を表示しています（残り 3件）。')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()

    await userEvent.click(button('ダウンロード'))
    await waitFor(() => expect(clickSpy).toHaveBeenCalled())
    const anchor = clickSpy.mock.contexts[0] as HTMLAnchorElement
    expect(anchor.download).toBe('あ.yaml')
    expect(createObjectURL).toHaveBeenCalled()

    // 失敗は通信・サーバー・受け付けない・無いで文を分ける（UI-759）
    download = { status: 500, body: {} }
    await userEvent.click(button('ダウンロード'))
    expect(await screen.findByText(/サーバーで問題が起きました/)).toBeInTheDocument()

    download = 'network'
    await userEvent.click(button('ダウンロード'))
    expect(await screen.findByText(/サーバーにつながりませんでした/)).toBeInTheDocument()

    download = { status: 400, body: 'not json', headers: { 'Content-Type': 'text/plain' } }
    await userEvent.click(button('ダウンロード'))
    expect(await screen.findByText(/操作を受け付けられませんでした/)).toBeInTheDocument()

    // 無い（404）の後は今の状態とプレビューを読み直す
    download = { status: 404, body: { code: 'DSL_PREVIEW_NOT_FOUND' } }
    const loads = calls.filter((c) => c.path === '/api/admin/dsl/status').length
    await userEvent.click(button('ダウンロード'))
    expect(
      await screen.findByText(/別の管理者が適用・破棄した可能性があります/),
    ).toBeInTheDocument()
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/dsl/status').length).toBe(loads + 1),
    )
    expect(calls.filter((c) => c.path === '/api/admin/dsl/preview/download')).toHaveLength(5)

    await userEvent.click(button('破棄する'))
    const dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText(/破棄したプレビューは元に戻せません/)).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '破棄する' }))
    expect(await screen.findByText('プレビューを破棄しました')).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'DELETE' && c.path === '/api/admin/dsl/preview')).toBe(
      true,
    )
  })
})

describe('適用と破棄', () => {
  it('確かめてから適用し、やめることもできる', async () => {
    const { container, calls } = renderApp('/admin/dsl', {
      routes: routes({ 'POST /api/admin/dsl/apply': { status: 204 } }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('適用する'))
    let dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText('スキーマ: 増えた 0・減った 0・変わった 1')).toBeInTheDocument()
    expect(within(dialog).getByText('テーブル: 増えた 1・減った 1・変わった 1')).toBeInTheDocument()
    expect(within(dialog).getByText('カラム: 増えた 0・減った 0・変わった 1')).toBeInTheDocument()
    expect(within(dialog).getByText('対象DB との食い違い 1件')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(calls.some((c) => c.path === '/api/admin/dsl/apply')).toBe(false)

    await userEvent.click(button('適用する'))
    dialog = await screen.findByRole('alertdialog')
    const statusCalls = calls.filter((c) => c.path === '/api/admin/dsl/status').length
    await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
    expect(await screen.findByText('DSL を適用しました')).toBeInTheDocument()
    expect(calls.find((c) => c.path === '/api/admin/dsl/apply')?.body).toEqual({ previewId: 'p1' })
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/dsl/status').length).toBeGreaterThan(
        statusCalls,
      ),
    )
  })

  it('警告が無いときの適用の確かめ', async () => {
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/preview': { body: { ...previewData, warnings: [] } },
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('適用する'))
    const dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText('ありません')).toBeInTheDocument()
    expect(within(dialog).queryByText(/対象DB との食い違い \d+件/)).not.toBeInTheDocument()
  })

  it('対象DB と照合できない旨（TARGET_）だけなら、適用の確かめの食い違いは数えない', async () => {
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/preview': {
          body: { ...previewData, warnings: [previewData.warnings[1]] },
        },
      }),
    })
    await screen.findByText(/検証を通りました/)
    // プレビューの側では照合できなかった旨を出す
    expect(screen.getByText(/対象DB と照合できませんでした/)).toBeInTheDocument()
    await userEvent.click(button('適用する'))
    const dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText('ありません')).toBeInTheDocument()
    expect(within(dialog).queryByText(/対象DB との食い違い \d+件/)).not.toBeInTheDocument()
  })

  it('適用の失敗（置き換え・破棄・サーバー・ACCESS_DENIED でない 403）', async () => {
    // 道を合わせても、ACCESS_DENIED でない 403 ではシェルが権限の無い表示にしないことを見る
    openAtDsl()
    let applyReply: Reply = { status: 409, body: { code: 'DSL_PREVIEW_CHANGED' } }
    let status: unknown = statusWithPreview
    const { calls } = renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/status': () => ({ body: status }),
        'POST /api/admin/dsl/apply': () => applyReply,
      }),
    })
    await screen.findByText(/検証を通りました/)
    const applyOnce = async () => {
      await userEvent.click(button('適用する'))
      const dialog = await screen.findByRole('alertdialog')
      await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
      await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    }

    // 別の管理者に置き換えられた
    await applyOnce()
    expect(
      await screen.findByText(/プレビューが別の管理者によって置き換えられました/),
    ).toBeInTheDocument()
    const before = calls.filter((c) => c.path === '/api/admin/dsl/preview').length
    await userEvent.click(button('最新のプレビューを表示する'))
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/dsl/preview').length).toBeGreaterThan(
        before,
      ),
    )
    expect(
      screen.queryByRole('button', { name: '最新のプレビューを表示する' }),
    ).not.toBeInTheDocument()

    // 別の管理者に破棄された
    status = statusEmpty
    await applyOnce()
    expect(
      await screen.findByText('プレビューは別の管理者によって破棄されました'),
    ).toBeInTheDocument()
    status = statusWithPreview

    // サーバーの誤り
    applyReply = { status: 500, body: {} }
    await applyOnce()
    expect(await screen.findByText(/サーバーで問題が起きました/)).toBeInTheDocument()

    // ACCESS_DENIED でない 403（シェルは扱わない）は、ほかの失敗と同じく画面が知らせる
    applyReply = { status: 403, body: {} }
    await userEvent.click(button('知らせを閉じる'))
    await applyOnce()
    expect(await screen.findByText(/操作を受け付けられませんでした/)).toBeInTheDocument()
    expect(screen.queryByText(/サーバーで問題が起きました/)).not.toBeInTheDocument()
    // シェルの権限の無い表示にはならず、ログイン状態も読み直さない
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
    expect(tab('プレビュー')).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/auth/session/refresh')).toHaveLength(0)
    expect(calls.filter((c) => c.path === '/api/admin/dsl/apply')).toHaveLength(4)
  })

  it('適用が権限なし（ACCESS_DENIED）なら、シェルが権限の無い表示にし、画面の知らせは出さない', async () => {
    openAtDsl()
    const { calls } = renderApp('/admin/dsl', {
      routes: routes({
        'POST /api/admin/dsl/apply': accessDenied,
        'POST /api/auth/session/refresh': refreshed,
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('適用する'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
    expect(await screen.findByText('この画面を使う権限がありません')).toBeInTheDocument()
    expect(await findHeading('DSL')).toBeInTheDocument()
    // DSL の画面は消え、確かめも知らせも残らない
    expect(screen.queryByRole('tab', { name: 'プレビュー' })).not.toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '知らせを閉じる' })).not.toBeInTheDocument()
    expect(screen.queryByText(/操作を受け付けられませんでした/)).not.toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/dsl/apply').map((c) => c.body)).toEqual([
      { previewId: 'p1' },
    ])
    // ログイン状態を読み直す
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/auth/session/refresh')).toHaveLength(1),
    )
  })

  it('適用でログインが切れていて更新もできなければ、ログインの画面へ移る', async () => {
    const { calls, router } = renderApp('/admin/dsl', {
      routes: routes({
        'POST /api/admin/dsl/apply': { status: 401, body: { code: 'AUTHENTICATION_REQUIRED' } },
        'POST /api/auth/session/refresh': { status: 401, body: {} },
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('適用する'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
    expect(await findHeading('ログイン')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/login')
    // 更新できなければ送り直さない
    expect(calls.filter((c) => c.path === '/api/admin/dsl/apply')).toHaveLength(1)
    expect(calls.filter((c) => c.path === '/api/auth/session/refresh')).toHaveLength(1)
  })

  it('破棄をやめる・破棄の失敗', async () => {
    let reply: Reply = { status: 404, body: { code: 'DSL_PREVIEW_NOT_FOUND' } }
    const { calls } = renderApp('/admin/dsl', {
      routes: routes({ 'DELETE /api/admin/dsl/preview': () => reply }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('破棄する'))
    let dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(calls.some((c) => c.method === 'DELETE')).toBe(false)

    await userEvent.click(button('破棄する'))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '破棄する' }))
    expect(
      await screen.findByText(/別の管理者が適用・破棄した可能性があります/),
    ).toBeInTheDocument()

    // ほかの処理中は読み直さない
    reply = { status: 409, body: { code: 'DSL_BUSY' } }
    const loads = calls.filter((c) => c.path === '/api/admin/dsl/status').length
    await userEvent.click(button('破棄する'))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '破棄する' }))
    expect(await screen.findByText(/ほかの処理中です/)).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/dsl/status').length).toBe(loads)

    // 知らせられていない誤りの番号（400）
    reply = { status: 400, body: { code: 'SOMETHING_ELSE' } }
    await userEvent.click(button('破棄する'))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '破棄する' }))
    expect(await screen.findByText(/操作を受け付けられませんでした/)).toBeInTheDocument()
  })
})

describe('プレビューの補い', () => {
  it('場所をすべて出したときは残りの件数を出さない', async () => {
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/preview': {
          body: {
            ...previewData,
            summary: { ...previewData.summary, missingDisplayNameTotal: 1 },
          },
        },
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('場所を見る'))
    expect(screen.getByText('sales.emp.name')).toBeInTheDocument()
    expect(screen.queryByText(/残り/)).not.toBeInTheDocument()
  })

  it('適用が DSL_INVALID なら、今の書式で読めない表示に切り替える', async () => {
    let previewReply: Reply = { body: previewData }
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/preview': () => previewReply,
        'POST /api/admin/dsl/apply': () => {
          previewReply = invalid([
            { kind: 'SEMANTIC', line: 1, column: 1, path: 'schemas', message: '意味の誤り' },
          ])
          return previewReply
        },
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('適用する'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '適用する' }))
    expect(await screen.findByText('このプレビューは今の書式で読めません')).toBeInTheDocument()
    expect(screen.getByText('意味の誤り')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '適用する' })).not.toBeInTheDocument()
  })

  it('投入の入力はタブを切り替えても残る', async () => {
    renderApp('/admin/dsl', { routes: routes() })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(tab('投入'))
    await userEvent.click(screen.getByLabelText('貼り付ける'))
    fireEvent.change(screen.getByLabelText('DSL（YAML、10MB まで）'), {
      target: { value: 'version: 2' },
    })
    await userEvent.click(tab('履歴'))
    await screen.findByRole('heading', { name: '適用の履歴' })
    await userEvent.click(tab('投入'))
    expect(screen.getByLabelText('貼り付ける')).toBeChecked()
    expect(screen.getByLabelText('DSL（YAML、10MB まで）')).toHaveValue('version: 2')
  })
})

describe('スキーマの読み込み', () => {
  it('プレビューが無いときにすぐ読み込み、失敗も示す', async () => {
    let reply: Reply = {
      status: 503,
      body: { code: 'TARGET_DB_UNCONFIGURED' },
    }
    const { container, calls } = renderApp('/admin/dsl', {
      routes: {
        'GET /api/admin/dsl/status': { body: statusEmpty },
        'GET /api/admin/dsl/preview': { status: 404, body: { code: 'DSL_PREVIEW_NOT_FOUND' } },
        'POST /api/admin/dsl/preview/generate': () => reply,
      },
    })
    expect(
      await screen.findByRole('heading', { name: 'プレビューはありません', level: 2 }),
    ).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    const generateInTab = () => screen.getAllByRole('button', { name: 'スキーマを読み込む' })[1]
    await userEvent.click(generateInTab())
    expect(await screen.findByText(/対象DB の接続先が設定されていません/)).toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()

    reply = 'network'
    await userEvent.click(generateInTab())
    expect(await screen.findByText(/サーバーにつながりませんでした/)).toBeInTheDocument()

    reply = { status: 204 }
    await userEvent.click(generateInTab())
    expect(
      await screen.findByText('スキーマを読み込み、DSL をプレビューに置きました'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/dsl/preview/generate')).toHaveLength(3)

    // 投入のタブへ移る
    await userEvent.click(button('投入のタブへ'))
    expect(tab('投入')).toHaveAttribute('aria-selected', 'true')
  })

  it('プレビューがあるときは置き換えを確かめる', async () => {
    const { calls } = renderApp('/admin/dsl', {
      routes: routes({ 'POST /api/admin/dsl/preview/generate': { status: 204 } }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(button('スキーマを読み込む'))
    let dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText(/スキーマを読み込むと、今のプレビューは/)).toBeInTheDocument()
    expect(
      within(dialog).getByText('今のプレビュー: アップロード・不明・2026-12-02 09:00 +09:00'),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(calls.some((c) => c.path === '/api/admin/dsl/preview/generate')).toBe(false)

    await userEvent.click(button('スキーマを読み込む'))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '置き換える' }))
    expect(
      await screen.findByText('スキーマを読み込み、DSL をプレビューに置きました'),
    ).toBeInTheDocument()
    expect(calls.filter((c) => c.path === '/api/admin/dsl/preview/generate')).toHaveLength(1)
  })
})

describe('DSL の投入', () => {
  it('ファイルを選んで投入し、誤りを示す', async () => {
    let reply: Reply = invalid([
      { kind: 'SIZE_LIMIT', line: null, column: null, path: '', message: '大きすぎる' },
    ])
    const { container, calls } = renderApp('/admin/dsl', {
      routes: {
        'GET /api/admin/dsl/status': { body: statusEmpty },
        'GET /api/admin/dsl/preview': { status: 404, body: { code: 'DSL_PREVIEW_NOT_FOUND' } },
        'POST /api/admin/dsl/preview': () => reply,
      },
    })
    await screen.findByText('プレビューはありません', { selector: 'h2' })
    await userEvent.click(tab('投入'))
    expect(await screen.findByRole('heading', { name: 'DSL の投入' })).toBeInTheDocument()
    expect(screen.getByText('ファイルが選ばれていません')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()

    const posts = () => calls.filter((c) => c.method === 'POST')

    // 選ばずに投入（送らない）
    await userEvent.click(button('投入する'))
    expect(screen.getByText('ファイルを選ぶか、貼り付けてください')).toBeInTheDocument()
    expect(posts()).toHaveLength(0)

    // 大きすぎるファイル
    const input = container.querySelector('input[type="file"]') as HTMLInputElement
    const big = new File(['x'], 'big.yaml', { type: 'application/yaml' })
    Object.defineProperty(big, 'size', { value: 10_485_761 })
    await userEvent.upload(input, big)
    await userEvent.click(button('投入する'))
    expect(screen.getByText(/ファイルが 10MB を超えています/)).toBeInTheDocument()
    expect(posts()).toHaveLength(0)

    // 読めないファイル
    const broken = new File(['x'], 'broken.yaml')
    broken.text = () => Promise.reject(new Error('broken'))
    await userEvent.upload(input, broken)
    await userEvent.click(button('投入する'))
    expect(await screen.findByText(/ファイルを読み込めませんでした/)).toBeInTheDocument()
    expect(posts()).toHaveLength(0)

    // サーバーが受け付けない（1件の制限の誤り）
    const file = new File(['version: 2\n'], 'dsl.yaml', { type: 'application/yaml' })
    await userEvent.upload(input, file)
    expect(screen.getByText('dsl.yaml（11）')).toBeInTheDocument()
    await userEvent.click(button('投入する'))
    expect(await screen.findByText('DSL を受け付けていません。')).toBeInTheDocument()
    expect(screen.getByText('大きさ')).toBeInTheDocument()
    expect(posts()).toHaveLength(1)
    const post = posts()[0]
    expect(post?.path).toBe('/api/admin/dsl/preview?source=UPLOAD')
    expect(post?.body).toBe('version: 2\n')
    expect(post?.headers['Content-Type']).toBe('application/yaml')
    expect(await axe(container)).toHaveNoViolations()

    // 受け付けた
    reply = { status: 201, body: {} }
    await userEvent.click(button('投入する'))
    expect(await screen.findByText('DSL をプレビューに置きました')).toBeInTheDocument()
    await waitFor(() => expect(tab('プレビュー')).toHaveAttribute('aria-selected', 'true'))
  })

  it('貼り付けて投入し、置き換えを確かめる', async () => {
    let reply: Reply = { status: 413, body: { code: 'DSL_TOO_LARGE' } }
    const { calls } = renderApp('/admin/dsl', {
      routes: routes({ 'POST /api/admin/dsl/preview': () => reply }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(tab('投入'))
    await userEvent.click(screen.getByLabelText('貼り付ける'))
    const area = screen.getByLabelText('DSL（YAML、10MB まで）')

    await userEvent.click(button('投入する'))
    expect(screen.getByText('ファイルを選ぶか、貼り付けてください')).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'POST')).toBe(false)

    fireEvent.change(area, { target: { value: 'a'.repeat(10_485_761) } })
    await userEvent.click(button('投入する'))
    expect(screen.getByText(/貼り付けた DSL が 10MB を超えています/)).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()

    fireEvent.change(area, { target: { value: 'version: 2' } })
    await userEvent.click(button('投入する'))
    let dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText(/投入すると、今のプレビューは/)).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '置き換える' }))
    expect(await screen.findByText('DSL が大きすぎます（10MB まで）')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.path).toBe('/api/admin/dsl/preview?source=PASTE')

    reply = { status: 201, body: {} }
    await userEvent.click(button('投入する'))
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '置き換える' }))
    expect(await screen.findByText('DSL をプレビューに置きました')).toBeInTheDocument()
  })
})

describe('適用の履歴', () => {
  it('履歴を示し、適用中をダウンロードし、版を戻す', async () => {
    let restore: Reply = invalid([
      { kind: 'UNSUPPORTED_VERSION', line: 1, column: 1, path: 'version', message: '版が古い' },
    ])
    const { container, calls } = renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/applied/download': {
          body: 'version: 2\n',
          headers: {
            'Content-Type': 'application/yaml',
            'Content-Disposition': 'attachment; filename="applied.yaml"',
          },
        },
        'POST /api/admin/dsl/history/r%200/restore': () => restore,
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(tab('履歴'))
    expect(await screen.findByRole('heading', { name: '適用の履歴' })).toBeInTheDocument()
    expect(await screen.findByRole('table', { name: /適用の履歴/ })).toBeInTheDocument()
    expect(screen.getAllByText('admin@example.com').length).toBeGreaterThan(0)
    expect(await axe(container)).toHaveNoViolations()

    await userEvent.click(button('適用中の DSL をダウンロード'))
    await waitFor(() => expect(clickSpy).toHaveBeenCalled())
    expect((clickSpy.mock.contexts[0] as HTMLAnchorElement).download).toBe('applied.yaml')

    const restoreButton = () => button('2026-11-01 09:00 +09:00 の版をプレビューに戻す')
    await userEvent.click(restoreButton())
    let dialog = await screen.findByRole('alertdialog')
    expect(within(dialog).getByText(/戻すと、今のプレビューは履歴の版に/)).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '置き換える' }))
    expect(await screen.findByText('DSL を受け付けていません。')).toBeInTheDocument()
    expect(screen.getByText('書式の版')).toBeInTheDocument()

    restore = { status: 404, body: { code: 'DSL_REVISION_NOT_FOUND' } }
    await userEvent.click(restoreButton())
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '置き換える' }))
    expect(await screen.findByText(/その版は履歴にありません/)).toBeInTheDocument()
    // 戻しの失敗の後は開いている履歴のタブも読み直す（はじめ・誤りの一覧・無い版の後）
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/dsl/history')).toHaveLength(3),
    )

    restore = { status: 201, body: {} }
    await userEvent.click(restoreButton())
    dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '置き換える' }))
    expect(await screen.findByText('履歴の版をプレビューに置きました')).toBeInTheDocument()
    await waitFor(() => expect(tab('プレビュー')).toHaveAttribute('aria-selected', 'true'))
    expect(calls.filter((c) => c.path === '/api/admin/dsl/history/r%200/restore')).toHaveLength(3)
  })

  it('適用中の DSL が無いときのダウンロードの失敗', async () => {
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/applied/download': { status: 404, body: { code: 'NOT_FOUND' } },
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(tab('履歴'))
    await userEvent.click(
      await screen.findByRole('button', { name: '適用中の DSL をダウンロード' }),
    )
    expect(await screen.findByText(/操作を受け付けられませんでした/)).toBeInTheDocument()
    expect(clickSpy).not.toHaveBeenCalled()
  })

  it('適用中の DSL が無い（404）なら知らせて、状態と履歴を読み直す', async () => {
    const { calls } = renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/applied/download': {
          status: 404,
          body: { code: 'DSL_APPLIED_NOT_FOUND' },
        },
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(tab('履歴'))
    await userEvent.click(
      await screen.findByRole('button', { name: '適用中の DSL をダウンロード' }),
    )
    expect(await screen.findByText('適用中の DSL はありません')).toBeInTheDocument()
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/admin/dsl/history')).toHaveLength(2),
    )
    expect(calls.filter((c) => c.path === '/api/admin/dsl/status')).toHaveLength(2)
  })

  it('履歴を読めない・まだ無い', async () => {
    let fail = true
    renderApp('/admin/dsl', {
      routes: routes({
        'GET /api/admin/dsl/history': () => (fail ? { status: 500, body: {} } : { body: [] }),
      }),
    })
    await screen.findByText(/検証を通りました/)
    await userEvent.click(tab('履歴'))
    expect(await screen.findByText('履歴を読み込めませんでした')).toBeInTheDocument()
    fail = false
    await userEvent.click(button('もう一度読み込む'))
    expect(await screen.findByText(/まだ一度も適用していません/)).toBeInTheDocument()
  })
})
