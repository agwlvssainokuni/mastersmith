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

import type { Translate } from '../../app/i18n/I18nContext'
import { formatInstant } from './datetime'
import type { ColumnDef, ValueType } from './tablesApi'

export type FormatCtx = { t: Translate; zone: string | null }

/** 値の書式（UI-408）。null は NULL（呼び出し側で「（値なし）」を描く）。 */
export function formatValue(
  column: Pick<ColumnDef, 'valueType' | 'listFormat' | 'masked'>,
  value: string | null,
  ctx: FormatCtx,
): string | null {
  if (column.masked) return '••••••'
  if (column.valueType === 'BINARY') return ctx.t('tables.value.binary')
  if (value === null) return null
  const bool =
    column.valueType === 'BOOLEAN' ||
    column.listFormat === 'BOOLEAN_YES_NO' ||
    column.listFormat === 'BOOLEAN_ON_OFF'
  if (bool && (value === 'true' || value === 'false')) {
    const onOff = column.listFormat === 'BOOLEAN_ON_OFF'
    if (value === 'true') return ctx.t(onOff ? 'tables.value.on' : 'tables.value.yes')
    return ctx.t(onOff ? 'tables.value.off' : 'tables.value.no')
  }
  switch (column.valueType) {
    case 'DATETIME_TZ':
      return ctx.zone ? formatInstant(value, ctx.zone) : ctx.t('displayTime.unavailable')
    case 'DATETIME':
    case 'DATE':
    case 'TIME':
      return value.replace('T', ' ')
    case 'TIME_TZ':
      return value.endsWith('Z') ? value.substring(0, value.length - 1) + '+00:00' : value
    default:
      break
  }
  if (column.listFormat === 'NUMBER_GROUPED' && /^-?\d+(\.\d+)?$/.test(value)) {
    const [int, frac] = value.split('.')
    const sign = int.startsWith('-') ? '-' : ''
    const digits = sign ? int.substring(1) : int
    return (
      sign + digits.replace(/\B(?=(\d{3})+(?!\d))/g, ',') + (frac !== undefined ? '.' + frac : '')
    )
  }
  return value
}

/** 行のラベル（UI-409）。 */
export function rowLabel(
  columns: ColumnDef[],
  names: string[],
  values: Record<string, string | null>,
  ctx: FormatCtx,
): string {
  const parts: string[] = []
  for (const name of names) {
    const column = columns.find((c) => c.column === name)
    const raw = values[name] ?? null
    const formatted = column ? formatValue(column, raw, ctx) : raw
    const text = (formatted ?? ctx.t('app.noValue')).replace(/\s+/g, ' ').trim()
    parts.push(text === '' ? ctx.t('tables.value.blankLabel') : text)
  }
  return parts.join(' ')
}

/** 参照のラベル・ピッカーの列の書式（UI-408。日時は表示のタイムゾーンで）。null は NULL。 */
export function formatRefLabel(
  label: string | null,
  valueType: ValueType | undefined,
  ctx: FormatCtx,
): string | null {
  if (label === null) return null
  return formatValue(
    { valueType: valueType ?? 'STRING', listFormat: null, masked: false },
    label,
    ctx,
  )
}
