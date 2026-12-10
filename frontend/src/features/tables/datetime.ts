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

import { offsetOf } from '../../app/time/DisplayTimeZone'

const WALL =
  /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?(Z|[+-]\d{2}:\d{2})?$/

function pad(n: number, w = 2): string {
  return String(n).padStart(w, '0')
}

function zoneParts(date: Date, zone: string) {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    era: 'short',
  }).formatToParts(date)
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value)
  // 紀元前は「1 年」から数え直して返されるので、0 年・負の年（天文学の数え方）にする
  const bc = /^B/i.test(parts.find((p) => p.type === 'era')?.value ?? '')
  return {
    year: bc ? 1 - get('year') : get('year'),
    month: get('month'),
    day: get('day'),
    hour: get('hour'),
    minute: get('minute'),
    second: get('second'),
  }
}

/** サーバーの DATETIME_TZ の値を表示のタイムゾーンの壁時計と時差にする（UI-408・BIZ-078）。読めなければ元の文字。 */
export function formatInstant(value: string, zone: string): string {
  const m = WALL.exec(value)
  if (!m || !m[8]) return value
  const fraction = m[7] ? '.' + m[7] : ''
  const base = Date.parse(
    `${m[1]}-${m[2]}-${m[3]}T${m[4]}:${m[5]}:${m[6] ?? '00'}${m[8] === 'Z' ? 'Z' : m[8]}`,
  )
  if (Number.isNaN(base)) return value
  const date = new Date(base)
  const p = zoneParts(date, zone)
  if (p.year < 1 || p.year > 9999) return value
  return `${pad(p.year, 4)}-${pad(p.month)}-${pad(p.day)} ${pad(p.hour)}:${pad(p.minute)}:${pad(p.second)}${fraction} ${offsetOf(date, zone)}`
}

/** サーバーの値を編集の初めの値（壁時計・時差なし）にする。 */
export function instantToWall(value: string, zone: string): string {
  const formatted = formatInstant(value, zone)
  const i = formatted.lastIndexOf(' ')
  return formatted === value || i < 0 ? value : formatted.substring(0, i)
}

const INPUT = /^(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,6}))?$/

export type WallResult =
  | { kind: 'ok'; value: string }
  | { kind: 'format' }
  | { kind: 'gap' }
  | { kind: 'overlap'; earlier: string; later: string; earlierOffset: string; laterOffset: string }

function validDate(y: number, mo: number, d: number): boolean {
  const date = new Date(Date.UTC(y, mo - 1, d))
  date.setUTCFullYear(y)
  return date.getUTCFullYear() === y && date.getUTCMonth() === mo - 1 && date.getUTCDate() === d
}

function utcString(ms: number, fraction: string): string {
  const d = new Date(ms)
  return `${pad(d.getUTCFullYear(), 4)}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}T${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())}:${pad(d.getUTCSeconds())}${fraction}+00:00`
}

function offsetMinutes(ms: number, zone: string): number {
  const p = zoneParts(new Date(ms), zone)
  // Date.UTC は 0〜99 年を 1900 年代とみなすため、年を設定し直す
  const local = new Date(Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second))
  local.setUTCFullYear(p.year)
  const asUtc = local.getTime()
  return Math.round((asUtc - Math.floor(ms / 1000) * 1000) / 60000)
}

/** 表示のタイムゾーンの壁時計の入力を UTC の時点にする（BIZ-079）。 */
export function wallToInstant(input: string, zone: string): WallResult {
  if (input.length > 26) return { kind: 'format' }
  const m = INPUT.exec(input)
  if (!m) return { kind: 'format' }
  const [y, mo, d, h, mi, s] = m.slice(1, 7).map(Number)
  if (y < 1 || !validDate(y, mo, d) || h > 23 || mi > 59 || s > 59) return { kind: 'format' }
  const fraction = m[7] ? '.' + m[7] : ''
  // Date.UTC は 0〜99 年を 1900 年代とみなすため、年を設定し直す
  const wallDate = new Date(Date.UTC(y, mo - 1, d, h, mi, s))
  wallDate.setUTCFullYear(y)
  const wallFixed = wallDate.getTime()
  const offsets = new Set(
    [-1440, 0, 1440].map((delta) => offsetMinutes(wallFixed + delta * 60000, zone)),
  )
  const candidates = [...offsets]
    .map((o) => wallFixed - o * 60000)
    .filter((t) => offsetMinutes(t, zone) * 60000 === wallFixed - t)
    .sort((a, b) => a - b)
  const unique = [...new Set(candidates)]
  const inRange = (t: number) => {
    const year = new Date(t).getUTCFullYear()
    return year >= 1 && year <= 9999
  }
  if (unique.length === 0) return { kind: 'gap' }
  if (!unique.every(inRange)) return { kind: 'format' }
  if (unique.length === 1) return { kind: 'ok', value: utcString(unique[0], fraction) }
  const off = (t: number) => {
    const minutes = offsetMinutes(t, zone)
    const sign = minutes < 0 ? '-' : '+'
    const abs = Math.abs(minutes)
    return `${sign}${pad(Math.floor(abs / 60))}:${pad(abs % 60)}`
  }
  return {
    kind: 'overlap',
    earlier: utcString(unique[0], fraction),
    later: utcString(unique[unique.length - 1], fraction),
    earlierOffset: off(unique[0]),
    laterOffset: off(unique[unique.length - 1]),
  }
}

/** 時差の無い日時の入力（区切りの空白を T にして送る）。 */
export function localWallToValue(input: string): string | null {
  const m = INPUT.exec(input)
  if (!m) return null
  const [y, mo, d, h, mi, s] = m.slice(1, 7).map(Number)
  if (y < 1 || !validDate(y, mo, d) || h > 23 || mi > 59 || s > 59) return null
  return input.replace(' ', 'T')
}
