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

import { describe, expect, it } from 'vitest'
import { translate } from '../../app/i18n/I18nContext'
import { formatInstant, instantToWall, wallToInstant } from './datetime'
import { formatValue, rowLabel } from './format'
import {
  getListState,
  getRowToken,
  putRowToken,
  resetMemory,
  setListState,
  type ListState,
} from './memory'
import type { ColumnDef } from './tablesApi'

const t = (key: string, params?: Record<string, string | number>) => translate('ja', key, params)

describe('datetime', () => {
  it('表示のタイムゾーンで表示する（BIZ-078）', () => {
    expect(formatInstant('2026-03-31T15:00:00+00:00', 'Asia/Tokyo')).toBe(
      '2026-04-01 00:00:00 +09:00',
    )
    expect(formatInstant('2026-12-31T15:00:00.123000+00:00', 'Asia/Tokyo')).toBe(
      '2027-01-01 00:00:00.123000 +09:00',
    )
    expect(formatInstant('2028-02-28T18:15:00+00:00', 'Asia/Kathmandu')).toBe(
      '2028-02-29 00:00:00 +05:45',
    )
    expect(formatInstant('2026-03-08T10:00:00+00:00', 'America/New_York')).toBe(
      '2026-03-08 06:00:00 -04:00',
    )
    expect(formatInstant('2026-01-01T00:00:00+00:00', 'America/St_Johns')).toBe(
      '2025-12-31 20:30:00 -03:30',
    )
    expect(formatInstant('0000-00-00 00:00:00', 'Asia/Tokyo')).toBe('0000-00-00 00:00:00')
    expect(instantToWall('2026-12-31T15:00:00.120000+00:00', 'Asia/Tokyo')).toBe(
      '2027-01-01 00:00:00.120000',
    )
  })
  it('入力を UTC の時点にする（BIZ-079）', () => {
    expect(wallToInstant('2026-04-01 00:00:00', 'Asia/Tokyo')).toEqual({
      kind: 'ok',
      value: '2026-03-31T15:00:00+00:00',
    })
    expect(wallToInstant('2026-03-08 02:30:00', 'America/New_York').kind).toBe('gap')
    expect(wallToInstant('2026-11-01 01:30:00', 'America/New_York')).toEqual({
      kind: 'overlap',
      earlier: '2026-11-01T05:30:00+00:00',
      later: '2026-11-01T06:30:00+00:00',
      earlierOffset: '-04:00',
      laterOffset: '-05:00',
    })
    expect(wallToInstant('2026-02-30 00:00:00', 'Asia/Tokyo').kind).toBe('format')
    expect(wallToInstant('2026-04-01T00:00:00', 'Asia/Tokyo').kind).toBe('format')
    expect(wallToInstant('2026-01-01 09:00:00.120000', 'Asia/Tokyo')).toEqual({
      kind: 'ok',
      value: '2026-01-01T00:00:00.120000+00:00',
    })
  })
  it('表示の年が 9999 を超える時点は元の文字のまま', () => {
    expect(formatInstant('9999-12-31T23:00:00+00:00', 'Asia/Tokyo')).toBe(
      '9999-12-31T23:00:00+00:00',
    )
    expect(instantToWall('9999-12-31T23:00:00+00:00', 'Asia/Tokyo')).toBe(
      '9999-12-31T23:00:00+00:00',
    )
  })
  it('壁時計の入力の境界', () => {
    // 端数は 6 桁まで（全体で 26 文字）
    expect(wallToInstant('2026-01-01 09:00:00.123456', 'Asia/Tokyo')).toEqual({
      kind: 'ok',
      value: '2026-01-01T00:00:00.123456+00:00',
    })
    expect(wallToInstant('2026-01-01 09:00:00.1234567', 'Asia/Tokyo').kind).toBe('format')
    // 時・分・秒の範囲
    expect(wallToInstant('2026-01-01 23:59:59', 'Asia/Tokyo')).toEqual({
      kind: 'ok',
      value: '2026-01-01T14:59:59+00:00',
    })
    expect(wallToInstant('2026-01-01 24:00:00', 'Asia/Tokyo').kind).toBe('format')
    expect(wallToInstant('2026-01-01 23:60:00', 'Asia/Tokyo').kind).toBe('format')
    expect(wallToInstant('2026-01-01 23:59:60', 'Asia/Tokyo').kind).toBe('format')
    // 年 0 は読めない。UTC にして年が 9999 を超えるものも読めない
    expect(wallToInstant('0000-01-01 00:00:00', 'UTC').kind).toBe('format')
    expect(wallToInstant('9999-12-31 23:59:59', 'Asia/Tokyo')).toEqual({
      kind: 'ok',
      value: '9999-12-31T14:59:59+00:00',
    })
    expect(wallToInstant('9999-12-31 23:59:59', 'America/New_York').kind).toBe('format')
  })

  it('年 1〜99 の日時も、その年のまま UTC の時点にする', () => {
    // 0〜99 年を 1900 年代とみなさない
    expect(wallToInstant('0050-06-01 12:00:00', 'UTC')).toEqual({
      kind: 'ok',
      value: '0050-06-01T12:00:00+00:00',
    })
    expect(wallToInstant('0001-01-01 00:00:00', 'UTC')).toEqual({
      kind: 'ok',
      value: '0001-01-01T00:00:00+00:00',
    })
    // UTC にすると紀元前になる時点は、飛ぶ時刻ではなく範囲の外（読めない）
    expect(wallToInstant('0001-01-01 00:00:00', 'Asia/Tokyo').kind).toBe('format')
    // 年 1 の中で、UTC にしても年 1 のままの時点は読める
    expect(wallToInstant('0001-01-02 12:00:00', 'Etc/GMT-9')).toEqual({
      kind: 'ok',
      value: '0001-01-02T03:00:00+00:00',
    })
  })
})

describe('format', () => {
  const col = (extra: Partial<ColumnDef>): ColumnDef =>
    ({ column: 'c', valueType: 'STRING', listFormat: null, masked: false, ...extra }) as ColumnDef
  it('値を書式にする（UI-408）', () => {
    const ctx = { t, zone: 'Asia/Tokyo' }
    expect(formatValue(col({ masked: true }), null, ctx)).toBe('••••••')
    expect(formatValue(col({ valueType: 'BOOLEAN' }), 'true', ctx)).toBe('はい')
    expect(
      formatValue(col({ valueType: 'BOOLEAN', listFormat: 'BOOLEAN_ON_OFF' }), 'false', ctx),
    ).toBe('オフ')
    expect(
      formatValue(col({ valueType: 'DECIMAL', listFormat: 'NUMBER_GROUPED' }), '-1234567.50', ctx),
    ).toBe('-1,234,567.50')
    expect(formatValue(col({ valueType: 'DATETIME' }), '2026-03-31T15:00:00', ctx)).toBe(
      '2026-03-31 15:00:00',
    )
    expect(formatValue(col({ valueType: 'TIME_TZ' }), '10:00:00Z', ctx)).toBe('10:00:00+00:00')
    expect(formatValue(col({}), '', ctx)).toBe('')
    expect(formatValue(col({}), null, ctx)).toBeNull()
    expect(
      rowLabel(
        [col({ column: 'a' }), col({ column: 'b' })],
        ['a', 'b'],
        { a: '  x  y ', b: ' ' },
        ctx,
      ),
    ).toBe('x y （空）')
  })
  it('日時・バイナリ・日付・時刻・真偽値・数の書式（UI-408）', () => {
    const ctx = { t, zone: 'Asia/Tokyo' }
    // DATETIME_TZ は表示のタイムゾーンで書式にする。タイムゾーンが無ければ表示できない
    expect(formatValue(col({ valueType: 'DATETIME_TZ' }), '2026-03-31T15:00:00+00:00', ctx)).toBe(
      '2026-04-01 00:00:00 +09:00',
    )
    expect(
      formatValue(col({ valueType: 'DATETIME_TZ' }), '2026-03-31T15:00:00+00:00', {
        t,
        zone: null,
      }),
    ).toBe('時刻を表示できません')
    // BINARY は値（NULL でも）によらず決まった文字
    expect(formatValue(col({ valueType: 'BINARY' }), 'AAEC', ctx)).toBe('（バイナリ）')
    expect(formatValue(col({ valueType: 'BINARY' }), null, ctx)).toBe('（バイナリ）')
    expect(formatValue(col({ valueType: 'DATE' }), '2026-03-31', ctx)).toBe('2026-03-31')
    expect(formatValue(col({ valueType: 'TIME' }), '10:00:00.5', ctx)).toBe('10:00:00.5')
    expect(formatValue(col({ valueType: 'TIME_TZ' }), '10:00:00+09:00', ctx)).toBe('10:00:00+09:00')
    // BOOLEAN_YES_NO は型が真偽値でなくても true/false を はい/いいえ にする
    expect(formatValue(col({ listFormat: 'BOOLEAN_YES_NO' }), 'false', ctx)).toBe('いいえ')
    expect(formatValue(col({ listFormat: 'BOOLEAN_YES_NO' }), 'true', ctx)).toBe('はい')
    expect(
      formatValue(col({ valueType: 'BOOLEAN', listFormat: 'BOOLEAN_ON_OFF' }), 'true', ctx),
    ).toBe('オン')
    expect(formatValue(col({ valueType: 'BOOLEAN' }), 'false', ctx)).toBe('いいえ')
    // true/false 以外はそのまま
    expect(formatValue(col({ valueType: 'BOOLEAN' }), 'TRUE', ctx)).toBe('TRUE')
    // 3 桁ごとの区切り: 整数・正の数・3 桁以下・数でないもの
    const grouped = col({ valueType: 'DECIMAL', listFormat: 'NUMBER_GROUPED' })
    expect(formatValue(grouped, '1234567', ctx)).toBe('1,234,567')
    expect(formatValue(grouped, '1234.5678', ctx)).toBe('1,234.5678')
    expect(formatValue(grouped, '123', ctx)).toBe('123')
    expect(formatValue(grouped, '1e5', ctx)).toBe('1e5')
  })
})

describe('memory', () => {
  it('印は乱数で、最大 100 件', () => {
    const first = putRowToken('s', 't', { id: '1' })
    expect(first).toMatch(/^[0-9a-f]{32}$/)
    expect(getRowToken(first, 's', 't')).toEqual({ id: '1' })
    expect(getRowToken(first, 's', 'other')).toBeNull()
    for (let i = 0; i < 100; i++) putRowToken('s', 't', { id: String(i) })
    expect(getRowToken(first, 's', 't')).toBeNull()
  })
  it('印は 100 件目までは残り、101 件目で最も古いものが消える', () => {
    resetMemory('memory-boundary')
    const first = putRowToken('s', 't', { id: 'first' })
    const second = putRowToken('s', 't', { id: 'second' })
    // 乱数のため、同じ表・同じ道でも印は違う
    expect(second).not.toBe(first)
    for (let i = 0; i < 98; i++) putRowToken('s', 't', { id: String(i) })
    // ちょうど 100 件
    expect(getRowToken(first, 's', 't')).toEqual({ id: 'first' })
    putRowToken('s', 't', { id: '101' })
    expect(getRowToken(first, 's', 't')).toBeNull()
    expect(getRowToken(second, 's', 't')).toEqual({ id: 'second' })
    // 違うスキーマでは読めない。文字でない印も読めない
    expect(getRowToken(second, 'other', 't')).toBeNull()
    expect(getRowToken(undefined, 's', 't')).toBeNull()
  })
  it('世代が変わると印と一覧の状態を消す（同じ世代では消さない）', () => {
    resetMemory('epoch-a')
    const token = putRowToken('s', 't', { id: '1' })
    setListState('s', 't', listState(3))
    resetMemory('epoch-a')
    expect(getRowToken(token, 's', 't')).toEqual({ id: '1' })
    expect(getListState('s', 't')).toEqual(listState(3))
    resetMemory('epoch-b')
    expect(getRowToken(token, 's', 't')).toBeNull()
    expect(getListState('s', 't')).toBeUndefined()
  })
  it('一覧の状態はテーブルごとで、使った順に最大 100 件（UI-404）', () => {
    resetMemory('list-states')
    expect(getListState('s', 't0')).toBeUndefined()
    for (let i = 0; i < 100; i++) setListState('s', `t${i}`, listState(i))
    // スキーマとテーブルの組で分ける
    expect(getListState('other', 't0')).toBeUndefined()
    // t0 を読むと「使った」ことになり、最も古いのは t1 になる
    expect(getListState('s', 't0')).toEqual(listState(0))
    setListState('s', 't100', listState(100))
    expect(getListState('s', 't1')).toBeUndefined()
    expect(getListState('s', 't0')).toEqual(listState(0))
    expect(getListState('s', 't100')).toEqual(listState(100))
    // 同じテーブルに入れ直すと置き換わり、件数は増えない
    setListState('s', 't2', listState(200))
    expect(getListState('s', 't2')).toEqual(listState(200))
    expect(getListState('s', 't3')).toEqual(listState(3))
  })
})

function listState(page: number): ListState {
  return {
    conditions: {},
    sort: null,
    page,
    size: 20,
    searchOpen: null,
    focusRow: null,
    focusKind: null,
  }
}
