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
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { findHeading, renderApp, type Handler } from '../../test/harness'
import { definition, detail, row } from './fixtures'
import { putRowToken, resetMemory } from './memory'

const searchResult = (page = 1) => ({
  definitionId: definition.definitionId,
  definitionChanged: false,
  items: [row(1), row(2)],
  page,
  size: 20,
  total: 25,
})

const routes = (extra: Record<string, Handler> = {}): Record<string, Handler> => ({
  'POST /api/tables/definition': { body: definition },
  'POST /api/tables/rows/search': (c) => ({
    body: searchResult((c.body as { page: number }).page),
  }),
  'POST /api/tables/rows/get': { body: detail },
  'POST /api/tables/reference/rows': (c) =>
    (c.body as { value?: string }).value
      ? { body: { rows: [{ value: '7', label: '山田', cells: [] }], page: null, hasNext: false } }
      : {
          body: { rows: [{ value: '8', label: '佐藤', cells: ['佐藤'] }], page: 1, hasNext: true },
        },
  ...extra,
})

const searches = (calls: { path: string }[]) =>
  calls.filter((c) => c.path === '/api/tables/rows/search').length

const rowWrites = (calls: { method: string; path: string }[]) =>
  calls.filter((c) => c.path === '/api/tables/rows' && c.method !== 'GET').length

describe('業務データの一覧', () => {
  it('表・件数・並べ替え・ページ・検索', async () => {
    const { container, calls } = renderApp('/tables?schema=s&table=items', { routes: routes() })
    await findHeading('品目')
    expect(await screen.findByText('全 25 件（1〜2 件を表示）')).toBeInTheDocument()
    expect(screen.getAllByText('1,234.50').length).toBe(2)
    expect(screen.getAllByText('（省略）').length).toBe(1)
    expect(screen.getByText(/表示のタイムゾーン/)).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    // 既定の検索の値（KIND の A）を送る
    expect(calls.find((c) => c.path === '/api/tables/rows/search')?.body).toMatchObject({
      conditions: [{ column: 'kind', values: ['A'] }],
    })
    await userEvent.click(screen.getByRole('button', { name: /ID/ }))
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/tables/rows/search').at(-1)?.body).toMatchObject({
        sort: { column: 'id', direction: 'ASC' },
      }),
    )
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/tables/rows/search').at(-1)?.body).toMatchObject({
        page: 2,
      }),
    )
    await userEvent.selectOptions(screen.getByLabelText('1ページの件数'), '50')
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/tables/rows/search').at(-1)?.body).toMatchObject({
        size: 50,
        page: 1,
      }),
    )
    // 検索の確かめ（誤りがあれば一覧の要求を送らない）
    await waitFor(() => expect(searches(calls)).toBe(4))
    await userEvent.type(screen.getByLabelText('IDの下限'), '10')
    await userEvent.type(screen.getByLabelText('IDの上限'), '5')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    expect(await screen.findByText('下限が上限より大きくなっています。')).toBeInTheDocument()
    expect(searches(calls)).toBe(4)
    await userEvent.clear(screen.getByLabelText('IDの上限'))
    await userEvent.type(screen.getByLabelText('IDの上限'), 'x')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    expect(
      await screen.findByText('値を読めませんでした。形を確かめてください。'),
    ).toBeInTheDocument()
    expect(searches(calls)).toBe(4)
    await userEvent.clear(screen.getByLabelText('IDの上限'))
    await userEvent.type(screen.getByLabelText('IDの上限'), '20')
    await userEvent.type(screen.getByLabelText('ATの下限'), '2026-04-01 00:00:00')
    await userEvent.type(screen.getByLabelText('NAME（部分一致）'), '50%')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/tables/rows/search').at(-1)?.body).toMatchObject({
        conditions: expect.arrayContaining([
          { column: 'id', from: '10', to: '20' },
          { column: 'name', value: '50%' },
          { column: 'at', from: '2026-03-31T15:00:00+00:00' },
        ]),
      }),
    )
    await userEvent.click(screen.getAllByRole('button', { name: '条件をクリア' })[0])
    await waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/tables/rows/search').at(-1)?.body).toMatchObject({
        conditions: [],
      }),
    )
  })

  it('行を開いて詳細・削除', async () => {
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows/delete': { body: { definitionId: definition.definitionId } },
      }),
    })
    await userEvent.click(await screen.findByRole('link', { name: '詳細: 品目 1' }))
    expect(await findHeading('品目: 1')).toBeInTheDocument()
    expect(searches(calls)).toBe(1)
    expect(screen.getByText('長いため先頭だけを表示しています')).toBeInTheDocument()
    expect(screen.getByText('はい')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '削除' }))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(await screen.findByText('削除しました。')).toBeInTheDocument()
    expect(calls.find((c) => c.path === '/api/tables/rows/delete')?.body).toEqual({
      schema: 's',
      table: 'items',
      definitionId: definition.definitionId,
      key: { id: '1' },
    })
    expect(await findHeading('品目')).toBeInTheDocument()
    // 一覧へ戻って読み直す
    await waitFor(() => expect(searches(calls)).toBe(2))
  })

  it('削除の拒否と分からない結果', async () => {
    let reply: unknown = { status: 409, body: { code: 'BUSINESS_SAVE_REJECTED' } }
    renderApp('/tables?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/rows/delete': () => reply as never }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.click(screen.getAllByRole('button', { name: /^操作:/ })[0])
    await userEvent.click(await screen.findByText('削除'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await within(dialog).findByText('ほかのデータから使われているため削除できません。'),
    ).toBeInTheDocument()
    reply = 'network'
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(await within(dialog).findByText('削除されたか分かりません。')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await within(dialog).findByText(/前の削除が済んだかどうか分かりません/),
    ).toBeInTheDocument()
    reply = { status: 503, body: { code: 'BUSINESS_TARGET_DB_UNAVAILABLE' } }
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(
      await within(dialog).findByText('削除されていません。時間をおいてやり直してください。'),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  })

  it('開けないときの表示', async () => {
    for (const [code, status, text] of [
      ['BUSINESS_TABLE_NOT_FOUND', 404, 'テーブルが見つかりません。'],
      [
        'BUSINESS_DSL_NOT_APPLIED',
        404,
        'いまは業務データを使える状態ではありません。管理者に確かめてください。',
      ],
      [
        'BUSINESS_TARGET_DB_UNAVAILABLE',
        503,
        '業務データのデータベースとつながりません。時間をおいてやり直してください。',
      ],
      [
        'BUSINESS_TARGET_DB_MISMATCH',
        409,
        'テーブルの定義とデータベースが食い違っています。管理者に確かめてください。',
      ],
      ['PAYLOAD_TOO_LARGE', 413, '入力が大きすぎるため送れませんでした。値を短くしてください。'],
      ['X', 418, '要求を受け付けられませんでした。'],
      ['Y', 500, 'サーバーで問題が起きました。時間をおいてやり直してください。'],
    ] as const) {
      const { unmount } = renderApp('/tables?schema=s&table=items', {
        routes: routes({ 'POST /api/tables/rows/search': { status, body: { code } } }),
      })
      expect(await findHeading(text)).toBeInTheDocument()
      unmount()
    }
    const { unmount } = renderApp('/tables', { routes: routes() })
    expect(await findHeading('テーブルが見つかりません。')).toBeInTheDocument()
    unmount()
    renderApp('/tables?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/definition': 'network' }),
    })
    expect(await findHeading('読み込めませんでした。')).toBeInTheDocument()
  })

  it('空の表示と行えない操作の理由', async () => {
    renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/definition': {
          body: {
            ...definition,
            restrictionReason: 'VIEW',
            view: true,
            writeConfigured: false,
            operations: ['LIST'],
            searchFields: [],
          },
        },
        'POST /api/tables/rows/search': { body: { ...searchResult(), items: [], total: 0 } },
      }),
    })
    expect(await screen.findByText('このビューは読み取りだけです。')).toBeInTheDocument()
    expect(await screen.findByText('このテーブルには行がありません。')).toBeInTheDocument()
  })
})

describe('業務データの作成・更新', () => {
  it('作成の確かめと保存', async () => {
    const { calls, container } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows': {
          status: 201,
          body: { definitionId: definition.definitionId, key: { id: '5' } },
        },
      }),
    })
    expect(await findHeading('品目を作成')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('2 件の入力を確かめてください')).toBeInTheDocument()
    expect(rowWrites(calls)).toBe(0)
    await userEvent.type(screen.getByLabelText(/^ID/), '5000')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'a')
    await userEvent.type(screen.getByLabelText(/^PRICE/), '123456.7')
    await userEvent.type(screen.getByLabelText(/^AT/), '2026-02-30 00:00:00')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('範囲の外の値です。')).toBeInTheDocument()
    expect(screen.getByText('短すぎます。')).toBeInTheDocument()
    expect(screen.getByText('桁が多すぎます。')).toBeInTheDocument()
    expect(screen.getByText('日時を YYYY-MM-DD HH:mm:ss の形で入れてください')).toBeInTheDocument()
    expect(rowWrites(calls)).toBe(0)
    await userEvent.clear(screen.getByLabelText(/^ID/))
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'bc')
    await userEvent.clear(screen.getByLabelText(/^PRICE/))
    await userEvent.type(screen.getByLabelText(/^PRICE/), '1.5')
    await userEvent.clear(screen.getByLabelText(/^AT/))
    await userEvent.type(screen.getByLabelText(/^AT/), '2026-04-01 00:00:00')
    await userEvent.selectOptions(screen.getByLabelText(/^KIND/), 'B')
    await userEvent.selectOptions(screen.getByLabelText(/^CAT/), 'C1')
    await userEvent.click(screen.getByLabelText(/^FLAG/))
    // ピッカー
    await userEvent.click(screen.getByRole('button', { name: '選ぶ…（OWNER）' }))
    const picker = await screen.findByRole('dialog', { name: 'OWNERを選ぶ' })
    await userEvent.click(within(picker).getByRole('button', { name: '検索' }))
    expect(within(picker).getByText('条件を入れてください')).toBeInTheDocument()
    await userEvent.type(within(picker).getByLabelText('番号（一致）'), 'x')
    await userEvent.click(within(picker).getByRole('button', { name: '検索' }))
    expect(within(picker).getByText('この条件には、この形の値を入れられません')).toBeInTheDocument()
    await userEvent.clear(within(picker).getByLabelText('番号（一致）'))
    await userEvent.type(within(picker).getByLabelText('名前（部分一致）'), '佐')
    await userEvent.click(within(picker).getByRole('button', { name: '検索' }))
    expect(await within(picker).findByText('1 ページ目（続きがあります）')).toBeInTheDocument()
    await userEvent.click(within(picker).getByRole('button', { name: '佐藤を選ぶ' }))
    expect(await screen.findByDisplayValue('佐藤 (8)')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('作成しました。')).toBeInTheDocument()
    // 入れていない項目（memo・secret・day）は送らない
    expect(calls.find((c) => c.method === 'POST' && c.path === '/api/tables/rows')?.body).toEqual({
      schema: 's',
      table: 'items',
      definitionId: definition.definitionId,
      values: {
        id: '5',
        name: 'abc',
        price: '1.5',
        at: '2026-03-31T15:00:00+00:00',
        kind: 'B',
        cat: 'C1',
        flag: 'true',
        owner: '8',
      },
    })
    expect(await findHeading(/^品目: /)).toBeInTheDocument()
  })

  it('作成の失敗の出し分け', async () => {
    let reply: unknown = {
      status: 409,
      body: {
        code: 'BUSINESS_DUPLICATE_VALUE',
        fieldErrors: [{ field: 'name', reason: 'DUPLICATE' }],
      },
    }
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/rows': () => reply as never }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    const save = () => userEvent.click(screen.getByRole('button', { name: '保存' }))
    await save()
    expect((await screen.findAllByText('同じ値がすでにあります。')).length).toBeGreaterThan(0)
    for (const [code, status, text] of [
      ['BUSINESS_REFERENCE_NOT_FOUND', 409, '選べない値です。選び直してください'],
      ['BUSINESS_SAVE_REJECTED', 409, /保存できませんでした（保存はされていません）/],
      [
        'BUSINESS_TARGET_DB_UNAVAILABLE',
        503,
        '保存されていません。時間をおいてやり直してください。',
      ],
      ['BUSINESS_WRITE_NOT_CONFIGURED', 409, /いまは業務データを変えられません/],
    ] as const) {
      reply = { status, body: { code } }
      await save()
      expect(await screen.findByText(text)).toBeInTheDocument()
    }
    reply = {
      status: 400,
      body: {
        code: 'VALIDATION_FAILED',
        fieldErrors: [
          { field: 'name', reason: 'PATTERN_MISMATCH', message: { ja: '形の誤り', en: 'bad' } },
        ],
      },
    }
    await save()
    expect(await screen.findByText('形の誤り')).toBeInTheDocument()
    reply = 'network'
    await save()
    expect(await screen.findByText('保存されたか分かりません。')).toBeInTheDocument()
    await save()
    const resend = await screen.findByRole('alertdialog', { name: '保存済みかもしれません' })
    const sentBefore = rowWrites(calls)
    await userEvent.click(within(resend).getByRole('button', { name: 'やめる' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(rowWrites(calls)).toBe(sentBefore)
    reply = { status: 403, body: { code: 'ACCESS_DENIED' } }
    await save()
    await userEvent.click(await screen.findByRole('button', { name: 'もう一度送る' }))
    expect(
      await findHeading('権限が変わったため、保存できませんでした。作業ロールを確かめてください。'),
    ).toBeInTheDocument()
  })

  it('更新は変えた項目だけを送る', async () => {
    // 印はログインと作業ロールの世代（最初は 0:0）に結びつく
    resetMemory('0:0')
    const token = putRowToken('s', 'items', { id: '1' })
    const { calls, container } = renderApp('/tables/edit?schema=s&table=items', {
      state: { rowToken: token },
      routes: routes({
        'PATCH /api/tables/rows': { body: { definitionId: definition.definitionId } },
      }),
    })
    expect(await findHeading('品目を更新: 1')).toBeInTheDocument()
    expect(await screen.findByDisplayValue('山田 (7)')).toBeInTheDocument()
    expect(screen.getByText('参照先を読む権限がないため変更できません')).toBeInTheDocument()
    expect(await axe(container)).toHaveNoViolations()
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('変えた項目がありません。')).toBeInTheDocument()
    expect(rowWrites(calls)).toBe(0)
    await userEvent.clear(screen.getByLabelText(/^NAME/))
    await userEvent.type(screen.getByLabelText(/^NAME/), '新しい')
    await userEvent.click(screen.getByRole('button', { name: 'クリア（OWNER）' }))
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('更新しました。')).toBeInTheDocument()
    // 変えていない項目（price・kind など）は送らない
    expect(calls.find((c) => c.method === 'PATCH')?.body).toEqual({
      schema: 's',
      table: 'items',
      definitionId: definition.definitionId,
      key: { id: '1' },
      values: { name: '新しい', owner: null },
    })
  })

  it('印が無ければ一覧へ戻る', async () => {
    renderApp('/tables/row?schema=s&table=items', { routes: routes() })
    expect(await findHeading('品目')).toBeInTheDocument()
  })
})
