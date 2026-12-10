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
import { compareDecimal, compareValues, defaultDrafts, hasCondition, readable } from './search'
import type { SearchFieldDef } from './tablesApi'

describe('検索の値', () => {
  it('型として読めるか', () => {
    expect(readable('INTEGER', '-12')).toBe(true)
    expect(readable('BIG_INTEGER', '1.5')).toBe(false)
    expect(readable('DECIMAL', '.5')).toBe(true)
    expect(readable('DECIMAL', '1.')).toBe(true)
    expect(readable('DECIMAL', 'x')).toBe(false)
    expect(readable('BOOLEAN', 'true')).toBe(true)
    expect(readable('BOOLEAN', 'yes')).toBe(false)
    expect(readable('DATE', '2026-02-28')).toBe(true)
    expect(readable('DATE', '2026-13-01')).toBe(false)
    expect(readable('TIME', '12:34:56.789')).toBe(true)
    expect(readable('TIME', '12:34Z')).toBe(false)
    expect(readable('TIME_TZ', '12:34+09:00')).toBe(true)
    expect(readable('TIME_TZ', '1:34')).toBe(false)
    expect(readable('STRING', 'なんでも')).toBe(true)
  })

  it('型として読めるか（符号・先頭の 0・秒なし・端数の桁・ほかの型）', () => {
    expect(readable('INTEGER', '+5')).toBe(true)
    expect(readable('INTEGER', '007')).toBe(true)
    expect(readable('INTEGER', '')).toBe(false)
    expect(readable('DECIMAL', '-0.5')).toBe(true)
    expect(readable('DECIMAL', '.')).toBe(false)
    expect(readable('DATE', '2026-1-01')).toBe(false)
    expect(readable('TIME', '12:34')).toBe(true)
    expect(readable('TIME', '12:34:56.123456789')).toBe(true)
    expect(readable('TIME', '12:34:56.1234567890')).toBe(false)
    expect(readable('TIME', '12:34:56+09:00')).toBe(false)
    expect(readable('TIME_TZ', '12:34:56z')).toBe(true)
    expect(readable('TIME_TZ', '12:34:56+0900')).toBe(false)
    // 日時・バイナリなどは画面で別に確かめるため、ここでは何でも読める
    expect(readable('DATETIME', 'x')).toBe(true)
    expect(readable('DATETIME_TZ', 'x')).toBe(true)
    expect(readable('BINARY', 'x')).toBe(true)
  })

  it('数の大小を文字のまま比べる', () => {
    expect(compareDecimal('10', '9')).toBeGreaterThan(0)
    expect(compareDecimal('-10', '-9')).toBeLessThan(0)
    expect(compareDecimal('-1', '1')).toBeLessThan(0)
    expect(compareDecimal('1', '-1')).toBeGreaterThan(0)
    expect(compareDecimal('-0', '+0.000')).toBe(0)
    expect(compareDecimal('007.50', '7.5')).toBe(0)
    expect(compareDecimal('12', '13')).toBeLessThan(0)
    expect(compareDecimal('-12', '-13')).toBeGreaterThan(0)
    expect(compareDecimal('1.25', '1.3')).toBeLessThan(0)
    expect(compareDecimal('1.3', '1.25')).toBeGreaterThan(0)
  })

  it('型ごとに比べる', () => {
    expect(compareValues('DECIMAL', '2', '10')).toBeLessThan(0)
    // 秒の端数は桁をそろえて比べる
    expect(compareValues('TIME', '12:00:00.5', '12:00:00.10')).toBeGreaterThan(0)
    expect(compareValues('TIME', '12:00:00', '12:00:00.000')).toBe(0)
    expect(compareValues('DATE', '2026-01-01', '2026-01-02')).toBeLessThan(0)
    expect(compareValues('STRING', 'b', 'a')).toBe(1)
  })

  it('型ごとに比べる（負・0 の戻り値と、時差の同じ TIME_TZ）', () => {
    expect(compareValues('STRING', 'a', 'b')).toBe(-1)
    expect(compareValues('STRING', 'a', 'a')).toBe(0)
    expect(compareValues('INTEGER', '-3', '2')).toBeLessThan(0)
    expect(
      compareValues('BIG_INTEGER', '100000000000000000000', '99999999999999999999'),
    ).toBeGreaterThan(0)
    // 時差が同じなら、秒の端数の桁をそろえて比べる
    expect(compareValues('TIME_TZ', '12:00:00.5+09:00', '12:00:00.10+09:00')).toBeGreaterThan(0)
    expect(compareValues('TIME_TZ', '12:00:00+09:00', '12:00:00.000+09:00')).toBe(0)
  })

  it('暦に無い日と範囲の外の時刻は読めない', () => {
    // 繰り上げて読まない（2026-02-30 を 3 月 2 日にしない）
    expect(readable('DATE', '2026-02-30')).toBe(false)
    expect(readable('DATE', '2026-04-31')).toBe(false)
    expect(readable('DATE', '2026-13-01')).toBe(false)
    expect(readable('DATE', '2026-00-10')).toBe(false)
    expect(readable('DATE', '0000-01-01')).toBe(false)
    // うるう年（4 で割れる・100 で割れる年は除く・400 で割れる年は含む）
    expect(readable('DATE', '2024-02-29')).toBe(true)
    expect(readable('DATE', '2025-02-29')).toBe(false)
    expect(readable('DATE', '1900-02-29')).toBe(false)
    expect(readable('DATE', '2000-02-29')).toBe(true)
    expect(readable('DATE', '2026-12-31')).toBe(true)
    // 時は 00〜23、分・秒は 00〜59
    expect(readable('TIME', '23:59:59')).toBe(true)
    expect(readable('TIME', '24:00')).toBe(false)
    expect(readable('TIME', '12:60')).toBe(false)
    expect(readable('TIME', '12:00:60')).toBe(false)
    expect(readable('TIME_TZ', '25:00+09:00')).toBe(false)
    // 時差は ±18:00 まで
    expect(readable('TIME_TZ', '12:00+18:00')).toBe(true)
    expect(readable('TIME_TZ', '12:00-18:00')).toBe(true)
    expect(readable('TIME_TZ', '12:00+18:01')).toBe(false)
    expect(readable('TIME_TZ', '12:00+09:60')).toBe(false)
  })

  it('時差の違う TIME_TZ は、時差を引いた UTC の時刻で比べる', () => {
    // 10:00+09:00 は UTC の 01:00 なので、02:00Z より前
    expect(compareValues('TIME_TZ', '10:00+09:00', '02:00Z')).toBeLessThan(0)
    expect(compareValues('TIME_TZ', '02:00Z', '10:00+09:00')).toBeGreaterThan(0)
    // 同じ時点は 0
    expect(compareValues('TIME_TZ', '09:00:00+09:00', '00:00:00Z')).toBe(0)
    expect(compareValues('TIME_TZ', '00:00:00-05:00', '05:00:00+00:00')).toBe(0)
    // 日をまたいでも巻き戻さない（01:00+09:00 は前の日の 16:00Z として 16:30Z より前）
    expect(compareValues('TIME_TZ', '01:00:00+09:00', '16:30:00Z')).toBeLessThan(0)
    // 同じ時点なら秒の端数で比べる
    expect(compareValues('TIME_TZ', '09:00:00.5+09:00', '00:00:00.4Z')).toBeGreaterThan(0)
    // 時差の無い TIME も時刻として比べる
    expect(compareValues('TIME', '09:30', '10:00:00')).toBeLessThan(0)
  })

  it('既定の検索の値と条件の有無', () => {
    const field = (column: string, operator: string, defaultValue: string | null) =>
      ({ column, operator, defaultValue }) as unknown as SearchFieldDef
    expect(
      defaultDrafts([
        field('a', 'CHOICE', 'X'),
        field('b', 'RANGE', '1'),
        field('c', 'PARTIAL', 'y'),
        field('d', 'EXACT', null),
        field('e', 'EXACT', ''),
      ]),
    ).toEqual({ a: { values: ['X'] }, b: { from: '1' }, c: { value: 'y' } })
    expect(hasCondition(undefined)).toBe(false)
    expect(hasCondition({})).toBe(false)
    expect(hasCondition({ values: [] })).toBe(false)
    expect(hasCondition({ to: '1' })).toBe(true)
    expect(hasCondition({ values: ['a'] })).toBe(true)
    expect(hasCondition({ value: 'a' })).toBe(true)
    expect(hasCondition({ from: '1' })).toBe(true)
    expect(hasCondition({ value: '' })).toBe(false)
    expect(hasCondition({ from: '', to: '' })).toBe(false)
  })
})
