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

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { api } from '../../shared/api/apiClient'

export type TimeZoneState =
  | { status: 'loading' }
  | { status: 'failed' }
  | { status: 'ready'; zone: string; storedUnusable: boolean; usesBrowser: boolean }

interface TimeZoneValue {
  state: TimeZoneState
  reload: () => void
  /** プリファレンスの読み込み・保存で知らせる（読み直しなしで切り替える）。 */
  apply: (stored: string | null) => void
}

const TimeZoneContext = createContext<TimeZoneValue>({
  state: { status: 'loading' },
  reload: () => {},
  apply: () => {},
})

export function isValidZone(zone: string): boolean {
  try {
    new Intl.DateTimeFormat('en-US', { timeZone: zone })
    return true
  } catch {
    return false
  }
}

export function browserZone(): string {
  try {
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
    return zone && isValidZone(zone) ? zone : 'UTC'
  } catch {
    return 'UTC'
  }
}

/** 保存の値から表示のタイムゾーンを決める（UI-081）。 */
export function resolveZone(stored: string | null | undefined): {
  zone: string
  storedUnusable: boolean
  /** 保存の値が無く、ブラウザのタイムゾーンを使う（UI-410 の案内の出し分け）。 */
  usesBrowser: boolean
} {
  if (stored && isValidZone(stored))
    return { zone: stored, storedUnusable: false, usesBrowser: false }
  return { zone: browserZone(), storedUnusable: Boolean(stored), usesBrowser: !stored }
}

/** ログイン中になったときに1回だけプリファレンスを読む。 */
export function DisplayTimeZoneProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<TimeZoneState>({ status: 'loading' })
  const [counter, setCounter] = useState(0)
  useEffect(() => {
    let alive = true
    void api<{ displayTimeZone: string | null }>('GET', '/api/me/preferences').then((r) => {
      if (!alive) return
      if (r.ok) {
        setState({ status: 'ready', ...resolveZone(r.data.displayTimeZone) })
      } else {
        setState((prev) => (prev.status === 'ready' ? prev : { status: 'failed' }))
      }
    })
    return () => {
      alive = false
    }
  }, [counter])
  const reload = useCallback(() => setCounter((n) => n + 1), [])
  const apply = useCallback(
    (stored: string | null) => setState({ status: 'ready', ...resolveZone(stored) }),
    [],
  )
  const value = useMemo(() => ({ state, reload, apply }), [state, reload, apply])
  return <TimeZoneContext.Provider value={value}>{children}</TimeZoneContext.Provider>
}

export function useDisplayTimeZone(): TimeZoneValue {
  return useContext(TimeZoneContext)
}

function pad(n: number): string {
  return String(n).padStart(2, '0')
}

/** 時差（±HH:mm）。 */
export function offsetOf(date: Date, zone: string): string {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).formatToParts(date)
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value)
  const asUtc = Date.UTC(
    get('year'),
    get('month') - 1,
    get('day'),
    get('hour'),
    get('minute'),
    get('second'),
  )
  const diff = Math.round((asUtc - Math.floor(date.getTime() / 1000) * 1000) / 60000)
  const sign = diff < 0 ? '-' : '+'
  const abs = Math.abs(diff)
  return `${sign}${pad(Math.floor(abs / 60))}:${pad(abs % 60)}`
}

/** 管理の画面の時刻の文字（分まで。UI-080）。 */
export function formatMinute(iso: string, zone: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).formatToParts(date)
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? ''
  return `${get('year')}-${get('month')}-${get('day')} ${get('hour')}:${get('minute')} ${offsetOf(date, zone)}`
}
