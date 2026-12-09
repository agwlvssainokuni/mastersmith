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
import { getRowToken, putRowToken } from './memory'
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
})
