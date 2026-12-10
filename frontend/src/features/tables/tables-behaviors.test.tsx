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
import { describe, expect, it, vi } from 'vitest'
import { findHeading, renderApp, shellRoutes, type Call, type Handler } from '../../test/harness'
import { column, definition, detail, row } from './fixtures'
import { putRowToken, resetMemory } from './memory'
import type { Definition, SearchFieldDef } from './tablesApi'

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

const count = (calls: Call[], method: string, path: string) =>
  calls.filter((c) => c.method === method && c.path === path).length

const lastSearch = (calls: Call[]) =>
  calls.filter((c) => c.path === '/api/tables/rows/search').at(-1)?.body as Record<string, unknown>

const otherId = { dslHash: 'g'.repeat(64), workRoleId: 1 }

/** 印を作って更新・詳細の画面を開く（印はログインと作業ロールの世代 0:0 に結びつく）。 */
function openWithToken(path: string, extra: Record<string, Handler> = {}) {
  resetMemory('0:0')
  const token = putRowToken('s', 'items', { id: '1' })
  return renderApp(path, { state: { rowToken: token }, routes: routes(extra) })
}

/** 合う要求の答えを release まで止める。 */
function holdFetch(match: (url: string, init?: RequestInit) => boolean) {
  const original = globalThis.fetch
  let release: () => void = () => {}
  const gate = new Promise<void>((resolve) => (release = resolve))
  vi.stubGlobal('fetch', async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === 'string' ? input : input.toString()
    if (match(url, init)) await gate
    return original(input, init)
  })
  return () => release()
}

describe('定義が変わったとき（UI-407・UI-446）', () => {
  it('作成の 409 は入力を残し、入力できなくなった項目だけを捨てて文を出す', async () => {
    let definitions = 0
    const changed: Definition = {
      ...definition,
      definitionId: otherId,
      detailColumns: definition.detailColumns.map((c) =>
        c.column === 'memo' ? { ...c, editableOnCreate: false } : c,
      ),
    }
    let reply: unknown = { status: 409, body: { code: 'BUSINESS_DEFINITION_CHANGED' } }
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/definition': () => ({ body: definitions++ === 0 ? definition : changed }),
        'POST /api/tables/rows': () => reply as never,
      }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.type(screen.getByLabelText(/^MEMO/), 'メモ')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(
      await screen.findByText(/表示の設定が変わりました。入力できなくなった項目の変更は捨てました/),
    ).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByLabelText(/^MEMO/)).not.toBeInTheDocument())
    expect(screen.getByLabelText(/^NAME/)).toHaveValue('abc')
    expect(screen.getByLabelText(/^ID/)).toHaveValue(5)
    // 今の定義で送り直す
    reply = { status: 201, body: { definitionId: otherId, key: { id: '5' } } }
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('作成しました。')).toBeInTheDocument()
    const sent = calls.filter((c) => c.method === 'POST' && c.path === '/api/tables/rows')
    expect(sent.at(-1)?.body).toMatchObject({ definitionId: otherId, values: { name: 'abc' } })
    expect(sent.at(-1)?.body).not.toHaveProperty('values.memo')
  })

  it('今の定義に無い項目の 400 も定義を読み直して文を出す', async () => {
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows': {
          status: 400,
          body: { code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'gone', reason: 'REQUIRED' }] },
        },
      }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText(/表示の設定が変わりました。/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    expect(screen.getByLabelText(/^NAME/)).toHaveValue('abc')
  })

  it('一覧は読み直し、使えなくなった条件と並べ替えを外して1ページ目から読む', async () => {
    let definitions = 0
    const changed: Definition = {
      ...definition,
      definitionId: otherId,
      sortableColumns: ['name'],
      searchFields: definition.searchFields.filter((f) => f.column !== 'id'),
    }
    let conflict = false
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/definition': () => ({ body: definitions++ === 0 ? definition : changed }),
        'POST /api/tables/rows/search': (c) =>
          conflict &&
          (c.body as { definitionId: { dslHash: string } }).definitionId.dslHash !== 'g'.repeat(64)
            ? { status: 409, body: { code: 'BUSINESS_DEFINITION_CHANGED' } }
            : { body: searchResult((c.body as { page: number }).page) },
      }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.click(screen.getByRole('button', { name: /ID/ }))
    await userEvent.click(screen.getByRole('button', { name: '次へ' }))
    await waitFor(() => expect(lastSearch(calls)).toMatchObject({ page: 2 }))
    conflict = true
    await userEvent.type(screen.getByLabelText('IDの下限'), '3')
    await userEvent.type(screen.getByLabelText('NAME（部分一致）'), 'x')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    expect(await screen.findByText('表示の設定が変わりました。')).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    await waitFor(() => expect(lastSearch(calls)).toMatchObject({ definitionId: otherId, page: 1 }))
    const body = lastSearch(calls)
    expect(body).not.toHaveProperty('sort')
    expect(body.conditions).toEqual(
      expect.arrayContaining([expect.objectContaining({ column: 'name', value: 'x' })]),
    )
    expect((body.conditions as { column: string }[]).some((c) => c.column === 'id')).toBe(false)
    // 一覧は作り直さない（表を残す）
    expect(screen.getByText('全 25 件（1〜2 件を表示）')).toBeInTheDocument()
    expect(screen.queryByLabelText('IDの下限')).not.toBeInTheDocument()
  })

  it('一覧の応答の definitionChanged でも読み直す', async () => {
    let searches = 0
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows/search': (c) => ({
          body: {
            ...searchResult((c.body as { page: number }).page),
            definitionChanged: searches++ === 0,
          },
        }),
      }),
    })
    expect(await screen.findByText('表示の設定が変わりました。')).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    await waitFor(() => expect(searches).toBe(2))
  })

  it('詳細の応答の definitionChanged と削除の 409 で定義を読み直す', async () => {
    let gets = 0
    const { calls } = openWithToken('/tables/row?schema=s&table=items', {
      'POST /api/tables/rows/get': () => ({
        body: { ...detail, definitionChanged: gets++ === 0 },
      }),
      'POST /api/tables/rows/delete': {
        status: 409,
        body: { code: 'BUSINESS_DEFINITION_CHANGED' },
      },
    })
    expect(await findHeading('品目: 1')).toBeInTheDocument()
    expect(await screen.findByText('表示の設定が変わりました。')).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    await waitFor(() => expect(gets).toBe(2))
    await userEvent.click(screen.getByRole('button', { name: '削除' }))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(3))
    expect(await findHeading('品目: 1')).toBeInTheDocument()
  })

  it('詳細の削除の 409 はダイアログを閉じ、定義と行を読み直して文を出す', async () => {
    const { calls } = openWithToken('/tables/row?schema=s&table=items', {
      'POST /api/tables/rows/delete': {
        status: 409,
        body: { code: 'BUSINESS_DEFINITION_CHANGED' },
      },
    })
    expect(await findHeading('品目: 1')).toBeInTheDocument()
    expect(screen.queryByText('表示の設定が変わりました。')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '削除' }))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(await screen.findByText('表示の設定が変わりました。')).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/rows/get')).toBe(2))
    // 詳細の画面にとどまり、誤りの知らせは出さない
    expect(await findHeading('品目: 1')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(count(calls, 'POST', '/api/tables/rows/delete')).toBe(1)
  })

  it('一覧の削除の 409 はダイアログを閉じ、定義を読み直して文を出す', async () => {
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows/delete': {
          status: 409,
          body: { code: 'BUSINESS_DEFINITION_CHANGED' },
        },
      }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.click(screen.getAllByRole('button', { name: /^操作:/ })[0])
    await userEvent.click(await screen.findByText('削除'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
    expect(await screen.findByText('表示の設定が変わりました。')).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByText('全 25 件（1〜2 件を表示）')).toBeInTheDocument()
  })

  it('更新の 409 は入力を残し、入力できなくなった項目だけを捨てて文を出す', async () => {
    let definitions = 0
    const changed: Definition = {
      ...definition,
      definitionId: otherId,
      detailColumns: definition.detailColumns.map((c) =>
        c.column === 'price' ? { ...c, editableOnUpdate: false } : c,
      ),
    }
    let reply: unknown = { status: 409, body: { code: 'BUSINESS_DEFINITION_CHANGED' } }
    const { calls } = openWithToken('/tables/edit?schema=s&table=items', {
      'POST /api/tables/definition': () => ({ body: definitions++ === 0 ? definition : changed }),
      'PATCH /api/tables/rows': () => reply as never,
    })
    expect(await findHeading('品目を更新: 1')).toBeInTheDocument()
    await userEvent.clear(screen.getByLabelText(/^NAME/))
    await userEvent.type(screen.getByLabelText(/^NAME/), '新しい')
    await userEvent.clear(screen.getByLabelText(/^PRICE/))
    await userEvent.type(screen.getByLabelText(/^PRICE/), '9.99')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(
      await screen.findByText(/表示の設定が変わりました。入力できなくなった項目の変更は捨てました/),
    ).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/definition')).toBe(2))
    await waitFor(() => expect(screen.queryByLabelText(/^PRICE/)).not.toBeInTheDocument())
    expect(screen.getByLabelText(/^NAME/)).toHaveValue('新しい')
    expect(count(calls, 'PATCH', '/api/tables/rows')).toBe(1)
    // 今の定義で、残した変更だけを送り直す
    reply = { body: { definitionId: otherId } }
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('更新しました。')).toBeInTheDocument()
    const sent = calls.filter((c) => c.method === 'PATCH' && c.path === '/api/tables/rows')
    expect(sent.length).toBe(2)
    expect(sent.at(-1)?.body).toEqual({
      schema: 's',
      table: 'items',
      definitionId: otherId,
      key: { id: '1' },
      values: { name: '新しい' },
    })
  })
})

describe('403 でメニューと作業ロールを読み直す（UI-406）', () => {
  const forbidden = { status: 403, body: { code: 'ACCESS_DENIED' } }

  it('一覧', async () => {
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/rows/search': forbidden }),
    })
    expect(await findHeading(/このテーブルを見る権限がありません/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
    // 業務の 403 は管理の権限が無い表示（シェル）にしない
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
  })

  it('詳細', async () => {
    const { calls } = openWithToken('/tables/row?schema=s&table=items', {
      'POST /api/tables/rows/get': forbidden,
    })
    expect(await findHeading(/このテーブルを見る権限がありません/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
    // 業務の 403 は管理の権限が無い表示（シェル）にしない
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
  })

  it('更新の今の値', async () => {
    const { calls } = openWithToken('/tables/edit?schema=s&table=items', {
      'POST /api/tables/rows/get': forbidden,
    })
    expect(await findHeading(/このテーブルを見る権限がありません/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
    // 業務の 403 は管理の権限が無い表示（シェル）にしない
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
  })

  it('保存', async () => {
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/rows': forbidden }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await findHeading(/権限が変わったため、保存できませんでした/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
    // 業務の 403 は管理の権限が無い表示（シェル）にしない
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
  })

  it('削除', async () => {
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/rows/delete': forbidden }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.click(screen.getAllByRole('button', { name: /^操作:/ })[0])
    await userEvent.click(await screen.findByText('削除'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(await findHeading(/このテーブルを見る権限がありません/)).toBeInTheDocument()
    await waitFor(() => expect(count(calls, 'GET', '/api/me/navigation')).toBe(2))
    await waitFor(() => expect(count(calls, 'GET', '/api/me/work-role')).toBe(2))
    // 業務の 403 は管理の権限が無い表示（シェル）にしない
    expect(screen.queryByText('この画面を使う権限がありません')).not.toBeInTheDocument()
  })
})

describe('表示のタイムゾーンを読めないとき（UI-410・BIZ-077）', () => {
  const failed = { 'GET /api/me/preferences': { status: 500, body: {} } }

  it('作成は時点の欄に入力させず送らない。任意の真偽値は触らなければ送らない（UI-444）', async () => {
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        ...failed,
        'POST /api/tables/rows': {
          status: 201,
          body: { definitionId: definition.definitionId, key: { id: '5' } },
        },
      }),
    })
    await findHeading('品目を作成')
    expect(
      screen.getByText('表示のタイムゾーンを読み込めませんでした。時刻を表示できません。'),
    ).toBeInTheDocument()
    const at = screen.getByLabelText(/^AT/)
    expect(at).toHaveAttribute('readonly')
    expect(screen.getByText('時刻を表示できません')).toBeInTheDocument()
    expect(screen.getByLabelText(/^FLAG/)).not.toBeChecked()
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('作成しました。')).toBeInTheDocument()
    const sent = calls.find((c) => c.method === 'POST' && c.path === '/api/tables/rows')
    expect(sent?.body).toMatchObject({ values: { id: '5', name: 'abc' } })
    expect(Object.keys((sent?.body as { values: object } | undefined)?.values ?? {})).toEqual([
      'id',
      'name',
    ])
  })

  it('必須の時点の欄があれば作成で保存させない', async () => {
    const required: Definition = {
      ...definition,
      detailColumns: definition.detailColumns.map((c) =>
        c.column === 'at' ? { ...c, required: true, nullable: false } : c,
      ),
    }
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({ ...failed, 'POST /api/tables/definition': { body: required } }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('1 件の入力を確かめてください')).toBeInTheDocument()
    expect(count(calls, 'POST', '/api/tables/rows')).toBe(0)
  })

  it('検索の時点の欄にも入力させず、条件を送らない', async () => {
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes(failed),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    expect(screen.getByLabelText('ATの下限')).toHaveAttribute('readonly')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    await waitFor(() => expect(count(calls, 'POST', '/api/tables/rows/search')).toBe(2))
    expect(
      (lastSearch(calls).conditions as { column: string }[]).some((c) => c.column === 'at'),
    ).toBe(false)
  })
})

describe('日時の欄（UI-443）', () => {
  const newYork = {
    'GET /api/me/preferences': {
      body: {
        ...(shellRoutes['GET /api/me/preferences'] as { body: object }).body,
        displayTimeZone: 'America/New_York',
      },
    },
  }
  const atEquals: SearchFieldDef = {
    column: 'at',
    displayName: { ja: 'AT', en: 'at' },
    operator: 'EQUALS',
    valueType: 'DATETIME_TZ',
    defaultValue: null,
    collapsed: false,
    options: [],
  }

  it('検索の日時は日時の欄で、2回ある時刻は2択を選ぶまで検索させない', async () => {
    const { calls } = renderApp('/tables?schema=s&table=items', {
      routes: routes({
        ...newYork,
        'POST /api/tables/definition': { body: { ...definition, searchFields: [atEquals] } },
      }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    const input = screen.getByLabelText('AT（完全一致）')
    expect(screen.getByText(/America\/New_York \(.+\) で入力。例:/)).toBeInTheDocument()
    // 欄を離れたときに確かめる
    await userEvent.type(input, '2026-13-01')
    await userEvent.tab()
    expect(
      await screen.findByText('日時を YYYY-MM-DD HH:mm:ss の形で入れてください'),
    ).toBeInTheDocument()
    expect(input).toHaveAttribute('aria-invalid', 'true')
    await userEvent.clear(input)
    await userEvent.type(input, '2026-11-01 01:30:00')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    const group = await screen.findByRole('group', {
      name: 'America/New_York では、この時刻は2回あります。どちらですか',
    })
    expect(count(calls, 'POST', '/api/tables/rows/search')).toBe(1)
    await userEvent.click(within(group).getByLabelText('後（-05:00）'))
    await waitFor(() => expect(input).not.toHaveAttribute('aria-invalid'))
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    await waitFor(() =>
      expect(lastSearch(calls)).toMatchObject({
        conditions: [{ column: 'at', value: '2026-11-01T06:30:00+00:00' }],
      }),
    )
  })

  it('フォームの日時の欄は必須を伝え、欄を離れたときに確かめる', async () => {
    const required: Definition = {
      ...definition,
      detailColumns: definition.detailColumns.map((c) =>
        c.column === 'at' ? { ...c, required: true, nullable: false } : c,
      ),
    }
    renderApp('/tables/new?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/definition': { body: required } }),
    })
    await findHeading('品目を作成')
    const at = screen.getByLabelText(/^AT/)
    expect(at).toHaveAttribute('aria-required', 'true')
    await userEvent.type(at, '2026-02-30 00:00:00')
    await userEvent.tab()
    expect(
      await screen.findByText('日時を YYYY-MM-DD HH:mm:ss の形で入れてください'),
    ).toBeInTheDocument()
    await userEvent.clear(at)
    await userEvent.type(at, '2026-04-01 00:00:00')
    await userEvent.tab()
    await waitFor(() =>
      expect(
        screen.queryByText('日時を YYYY-MM-DD HH:mm:ss の形で入れてください'),
      ).not.toBeInTheDocument(),
    )
  })
})

describe('作業ロールの切り替え（UI-447）', () => {
  it('作成の画面で切り替えたら同じテーブルの一覧へ移る', async () => {
    const { router } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({ 'PUT /api/me/work-role': { status: 204 } }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(await screen.findByRole('button', { name: '作業ロール: 営業' }))
    await userEvent.click(await screen.findByText('閲覧'))
    const confirm = await screen.findByRole('alertdialog', { name: '保存していない変更があります' })
    await userEvent.click(within(confirm).getByRole('button', { name: '離れる' }))
    expect(await findHeading('品目')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/tables')
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  })
})

describe('更新の画面', () => {
  it('今の値を読めなければ［もう一度］で読み直す（UI-405）', async () => {
    let gets = 0
    openWithToken('/tables/edit?schema=s&table=items', {
      'POST /api/tables/rows/get': () =>
        gets++ === 0 ? { status: 500, body: { code: 'X' } } : { body: detail },
    })
    expect(
      await findHeading('サーバーで問題が起きました。時間をおいてやり直してください。'),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'もう一度' }))
    expect(await findHeading('品目を更新: 1')).toBeInTheDocument()
  })

  it('LOOKUP のラベルを読む間は aria-busy、［クリア］で欄へフォーカス（UI-445）', async () => {
    resetMemory('0:0')
    const token = putRowToken('s', 'items', { id: '1' })
    renderApp('/tables/edit?schema=s&table=items', {
      state: { rowToken: token },
      routes: routes(),
    })
    const release = holdFetch(
      (url, init) =>
        url.endsWith('/api/tables/reference/rows') &&
        typeof init?.body === 'string' &&
        init.body.includes('"value"'),
    )
    await findHeading('品目を更新: 1')
    const lookup = await screen.findByLabelText(/^OWNER/)
    expect(lookup).toHaveAttribute('aria-busy', 'true')
    release()
    expect(await screen.findByDisplayValue('山田 (7)')).toBeInTheDocument()
    expect(lookup).not.toHaveAttribute('aria-busy')
    await userEvent.click(screen.getByRole('button', { name: 'クリア（OWNER）' }))
    expect(lookup).toHaveValue('')
    expect(lookup).toHaveFocus()
  })
})

describe('誤りの結び付け（UI-423・UI-442・UI-906）', () => {
  it('範囲の上限の誤りは上限だけに、向きの誤りは両方に結び、最初の誤りへフォーカス', async () => {
    renderApp('/tables?schema=s&table=items', { routes: routes() })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    const lower = screen.getByLabelText('IDの下限')
    const upper = screen.getByLabelText('IDの上限')
    await userEvent.type(upper, 'x')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    await waitFor(() => expect(upper).toHaveAttribute('aria-invalid', 'true'))
    expect(lower).not.toHaveAttribute('aria-invalid')
    await waitFor(() => expect(upper).toHaveFocus())
    await userEvent.clear(upper)
    await userEvent.type(upper, '1')
    await userEvent.type(lower, '5')
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    const message = await screen.findByText('下限が上限より大きくなっています。')
    expect(lower).toHaveAttribute('aria-invalid', 'true')
    expect(upper).toHaveAttribute('aria-invalid', 'true')
    expect(lower.getAttribute('aria-describedby')).toBe(message.id)
    expect(upper.getAttribute('aria-describedby')).toBe(message.id)
    await waitFor(() => expect(lower).toHaveFocus())
  })

  it('選択肢の検索のサーバーの誤りをチェックボックスに結ぶ', async () => {
    let searches = 0
    renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows/search': () =>
          searches++ === 0
            ? { body: searchResult() }
            : {
                status: 400,
                body: {
                  code: 'VALIDATION_FAILED',
                  fieldErrors: [{ field: 'flag', reason: 'NOT_A_CHOICE' }],
                },
              },
      }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.click(screen.getByLabelText('はい'))
    await userEvent.click(screen.getByRole('button', { name: '検索' }))
    const message = await screen.findByText('選択肢に無い値です。')
    const box = screen.getByLabelText('はい')
    expect(box).toHaveAttribute('aria-invalid', 'true')
    expect(box.getAttribute('aria-describedby')).toBe(message.id)
  })

  it('フォームのチェックボックス・ラジオの誤りと必須', async () => {
    const withRadio: Definition = {
      ...definition,
      detailColumns: [
        ...definition.detailColumns,
        column('size', {
          formPart: 'radio',
          required: true,
          nullable: false,
          choices: [
            { value: 'S', label: { ja: '小', en: 'S' } },
            { value: 'L', label: { ja: '大', en: 'L' } },
          ],
        }),
      ],
    }
    renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/definition': { body: withRadio },
        'POST /api/tables/rows': {
          status: 400,
          body: {
            code: 'VALIDATION_FAILED',
            fieldErrors: [{ field: 'flag', reason: 'INVALID_VALUE' }],
          },
        },
      }),
    })
    await findHeading('品目を作成')
    const group = screen.getByRole('radiogroup', { name: /SIZE/ })
    expect(group).toHaveAttribute('aria-required', 'true')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('入力してください。')).toBeInTheDocument()
    expect(group).toHaveAttribute('aria-invalid', 'true')
    await userEvent.click(within(group).getByLabelText('大'))
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    const message = await screen.findByText('値を読めませんでした。形を確かめてください。')
    const flag = screen.getByLabelText(/^FLAG/)
    expect(flag).toHaveAttribute('aria-invalid', 'true')
    expect(flag.getAttribute('aria-describedby')).toBe(message.id)
  })
})

describe('表のセルと行の操作（UI-425）', () => {
  it('セルとリンクの全体を書式を当てた値の Tooltip で読める', async () => {
    renderApp('/tables?schema=s&table=items', { routes: routes() })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.hover(screen.getAllByText('1,234.50')[0])
    expect(await screen.findByRole('tooltip')).toHaveTextContent('1,234.50')
    await userEvent.unhover(screen.getAllByText('1,234.50')[0])
    await userEvent.hover(screen.getByRole('link', { name: '詳細: 品目 1' }))
    expect(await screen.findByRole('tooltip')).toHaveTextContent(/^1$/)
  })

  it('削除の送信の間は行の「操作」に「（処理中）」を足す', async () => {
    const { container } = renderApp('/tables?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows/delete': { body: { definitionId: definition.definitionId } },
      }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    const release = holdFetch((url) => url.endsWith('/api/tables/rows/delete'))
    await userEvent.click(screen.getAllByRole('button', { name: /^操作:/ })[0])
    await userEvent.click(await screen.findByText('削除'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    await waitFor(() =>
      expect(container.querySelector('[data-row-actions="0"] button')).toHaveTextContent(
        '操作（処理中）',
      ),
    )
    expect(container.querySelector('[data-row-actions="0"] button')).toHaveAttribute(
      'aria-disabled',
      'true',
    )
    release()
    expect(await screen.findByText('削除しました。')).toBeInTheDocument()
    await waitFor(() =>
      expect(container.querySelector('[data-row-actions="0"] button')).toHaveTextContent(/^操作$/),
    )
  })
})

describe('結果が分からないとき（UI-446・UI-460）', () => {
  it('作成で 201 でない 2xx は保存されたか分からない', async () => {
    renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/rows': { status: 200, body: { definitionId: definition.definitionId } },
      }),
    })
    await findHeading('品目を作成')
    await userEvent.type(screen.getByLabelText(/^ID/), '5')
    await userEvent.type(screen.getByLabelText(/^NAME/), 'abc')
    await userEvent.click(screen.getByRole('button', { name: '保存' }))
    expect(await screen.findByText('保存されたか分かりません。')).toBeInTheDocument()
  })

  it('削除で表に無い 4xx は削除されたか分からない', async () => {
    renderApp('/tables?schema=s&table=items', {
      routes: routes({ 'POST /api/tables/rows/delete': { status: 418, body: { code: 'X' } } }),
    })
    await screen.findByText('全 25 件（1〜2 件を表示）')
    await userEvent.click(screen.getAllByRole('button', { name: /^操作:/ })[0])
    await userEvent.click(await screen.findByText('削除'))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: '削除する' }))
    expect(await within(dialog).findByText('削除されたか分かりません。')).toBeInTheDocument()
  })
})

describe('参照ピッカー（UI-445）', () => {
  it('列を書式にし、日時の条件を時点に直し、ページ送りは最後に検索した条件で送る', async () => {
    const picker = definition.detailColumns.map((c) =>
      c.column === 'owner'
        ? {
            ...c,
            reference: {
              ...c.reference!,
              picker: {
                searchFields: [
                  ...c.reference!.picker!.searchFields,
                  {
                    column: 'born',
                    displayName: { ja: '日時', en: 'Born' },
                    operator: 'EQUALS' as const,
                    valueType: 'DATETIME_TZ' as const,
                  },
                ],
                listColumns: [
                  ...c.reference!.picker!.listColumns,
                  {
                    column: 'born',
                    displayName: { ja: '日時', en: 'Born' },
                    valueType: 'DATETIME_TZ' as const,
                  },
                  {
                    column: 'ok',
                    displayName: { ja: '可', en: 'OK' },
                    valueType: 'BOOLEAN' as const,
                  },
                ],
              },
            },
          }
        : c,
    )
    const { calls } = renderApp('/tables/new?schema=s&table=items', {
      routes: routes({
        'POST /api/tables/definition': { body: { ...definition, detailColumns: picker } },
        'POST /api/tables/reference/rows': (c) => ({
          body: {
            rows: [
              { value: '8', label: '佐藤', cells: ['佐藤', '2026-03-31T15:00:00+00:00', 'true'] },
            ],
            page: (c.body as { page: number }).page,
            hasNext: true,
          },
        }),
      }),
    })
    await findHeading('品目を作成')
    await userEvent.click(screen.getByRole('button', { name: '選ぶ…（OWNER）' }))
    const dialog = await screen.findByRole('dialog', { name: 'OWNERを選ぶ' })
    await userEvent.type(within(dialog).getByLabelText('名前（部分一致）'), '佐')
    await userEvent.type(within(dialog).getByLabelText('日時（一致）'), '2026-04-01 00:00:00')
    await userEvent.click(within(dialog).getByRole('button', { name: '検索' }))
    expect(await within(dialog).findByText('2026-04-01 00:00:00 +09:00')).toBeInTheDocument()
    expect(within(dialog).getByText('はい')).toBeInTheDocument()
    const searches = () =>
      calls.filter(
        (c) =>
          c.path === '/api/tables/reference/rows' &&
          (c.body as { conditions?: unknown }).conditions !== undefined,
      )
    expect(searches().at(-1)?.body).toMatchObject({
      conditions: [
        { column: 'name', value: '佐' },
        { column: 'id', value: '' },
        { column: 'born', value: '2026-03-31T15:00:00+00:00' },
      ],
      page: 1,
    })
    await userEvent.clear(within(dialog).getByLabelText('名前（部分一致）'))
    await userEvent.type(within(dialog).getByLabelText('名前（部分一致）'), '別')
    await userEvent.click(within(dialog).getByRole('button', { name: '次へ' }))
    await waitFor(() => expect(searches().at(-1)?.body).toMatchObject({ page: 2 }))
    expect(searches().at(-1)?.body).toMatchObject({
      conditions: [
        { column: 'name', value: '佐' },
        { column: 'id', value: '' },
        { column: 'born' },
      ],
    })
  })
})
