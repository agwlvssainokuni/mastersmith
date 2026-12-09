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

import type { SearchFieldDef, ValueType } from './tablesApi'

export interface Draft {
  value?: string
  from?: string
  to?: string
  values?: string[]
  choice?: 'earlier' | 'later'
}

const INTEGER = /^[+-]?\d+$/
const DECIMAL = /^[+-]?(\d+(\.\d*)?|\.\d+)$/
const DATE = /^\d{4}-\d{2}-\d{2}$/
const TIME = /^\d{2}:\d{2}(:\d{2}(\.\d{1,9})?)?$/
const TIME_TZ = /^\d{2}:\d{2}(:\d{2}(\.\d{1,9})?)?(Z|z|[+-]\d{2}:\d{2})?$/

/** 型として読めるか（日時は別に確かめる）。 */
export function readable(type: ValueType, value: string): boolean {
  switch (type) {
    case 'INTEGER':
    case 'BIG_INTEGER':
      return INTEGER.test(value)
    case 'DECIMAL':
      return DECIMAL.test(value)
    case 'BOOLEAN':
      return value === 'true' || value === 'false'
    case 'DATE':
      return DATE.test(value) && !Number.isNaN(Date.parse(value))
    case 'TIME':
      return TIME.test(value)
    case 'TIME_TZ':
      return TIME_TZ.test(value)
    default:
      return true
  }
}

/** 数の大小（文字の 10 進のまま比べる）。 */
export function compareDecimal(a: string, b: string): number {
  const norm = (s: string) => {
    let neg = s.startsWith('-')
    const body = s.replace(/^[+-]/, '')
    let [int, frac = ''] = body.split('.')
    int = int.replace(/^0+/, '') || '0'
    frac = frac.replace(/0+$/, '')
    if (int === '0' && frac === '') neg = false
    return { neg, int, frac }
  }
  const x = norm(a)
  const y = norm(b)
  if (x.neg !== y.neg) return x.neg ? -1 : 1
  const sign = x.neg ? -1 : 1
  if (x.int.length !== y.int.length) return (x.int.length - y.int.length) * sign
  if (x.int !== y.int) return (x.int < y.int ? -1 : 1) * sign
  const len = Math.max(x.frac.length, y.frac.length)
  const fx = x.frac.padEnd(len, '0')
  const fy = y.frac.padEnd(len, '0')
  return fx === fy ? 0 : (fx < fy ? -1 : 1) * sign
}

export function compareValues(type: ValueType, a: string, b: string): number {
  if (type === 'INTEGER' || type === 'BIG_INTEGER' || type === 'DECIMAL')
    return compareDecimal(a, b)
  const pad = (s: string) =>
    s.replace(/(\d{2}:\d{2}:\d{2})(?:\.(\d+))?/, (_, hms, f = '') => `${hms}.${f.padEnd(9, '0')}`)
  const x = pad(a)
  const y = pad(b)
  return x === y ? 0 : x < y ? -1 : 1
}

/** 既定の検索の値（DSL の search の既定の値）。 */
export function defaultDrafts(fields: SearchFieldDef[]): Record<string, Draft> {
  const drafts: Record<string, Draft> = {}
  for (const f of fields) {
    if (f.defaultValue === null || f.defaultValue === '') continue
    if (f.operator === 'CHOICE') drafts[f.column] = { values: [f.defaultValue] }
    else if (f.operator === 'RANGE') drafts[f.column] = { from: f.defaultValue }
    else drafts[f.column] = { value: f.defaultValue }
  }
  return drafts
}

export function hasCondition(d: Draft | undefined): boolean {
  if (!d) return false
  return Boolean(d.value) || Boolean(d.from) || Boolean(d.to) || (d.values?.length ?? 0) > 0
}
