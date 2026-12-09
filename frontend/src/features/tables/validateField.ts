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

import { compareDecimal, readable } from './search'
import type { ColumnDef } from './tablesApi'

/** 画面の検証（UI-442。サーバーと同じ順で最初の誤りの理由）。text は入力の文字（空は空）。 */
export function fieldReason(c: ColumnDef, text: string, update: boolean): string | null {
  const empty = text === ''
  const isBool = c.formPart === 'checkbox' || c.formPart === 'switch'
  // 任意の真偽値は空（触っていない）で始まる（UI-444）
  if (isBool && !(empty && !c.required))
    return text === 'true' || text === 'false' ? null : 'INVALID_VALUE'
  if (empty) {
    if (c.required) return 'REQUIRED'
    // 更新で空にした文字以外の項目は NULL になる
    if (update && c.valueType !== 'STRING' && !c.nullable) return 'NOT_NULL'
    return null
  }
  if (c.valueType === 'STRING') {
    const length = [...text].length
    const max = Math.min(c.maxLength ?? 10_000, 10_000)
    if (length > max) return 'TOO_LONG'
    if (c.minLength !== null && length < c.minLength) return 'TOO_SHORT'
  }
  if (c.choices.length > 0 && !c.choices.some((o) => o.value === text)) return 'NOT_A_CHOICE'
  if (c.valueType !== 'DATETIME_TZ' && c.valueType !== 'DATETIME' && !readable(c.valueType, text))
    return 'INVALID_VALUE'
  if (c.valueType === 'DECIMAL' && c.precision !== null) {
    const body = text.replace(/^[+-]/, '')
    const [int, frac = ''] = body.split('.')
    const intDigits = int.replace(/^0+/, '').length
    const fracDigits = frac.replace(/0+$/, '').length
    if (fracDigits > (c.scale ?? 0) || intDigits > c.precision - (c.scale ?? 0))
      return 'TOO_MANY_DIGITS'
  }
  if (c.valueType === 'INTEGER' || c.valueType === 'BIG_INTEGER' || c.valueType === 'DECIMAL') {
    if (c.min !== null && compareDecimal(text, c.min) < 0) return 'OUT_OF_RANGE'
    if (c.max !== null && compareDecimal(text, c.max) > 0) return 'OUT_OF_RANGE'
  }
  return null
}
