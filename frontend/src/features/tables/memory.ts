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

import type { Key } from './tablesApi'

/** 主キーの受け渡しの印（意味の無い乱数。作った順に最大 100 件。UI-403）。 */
const rowTokens = new Map<string, { schema: string; table: string; key: Key }>()

export function putRowToken(schema: string, table: string, key: Key): string {
  const bytes = new Uint8Array(16)
  crypto.getRandomValues(bytes)
  const token = [...bytes].map((b) => b.toString(16).padStart(2, '0')).join('')
  rowTokens.set(token, { schema, table, key })
  while (rowTokens.size > 100) {
    const oldest = rowTokens.keys().next().value
    if (oldest === undefined) break
    rowTokens.delete(oldest)
  }
  return token
}

export function getRowToken(token: unknown, schema: string, table: string): Key | null {
  if (typeof token !== 'string') return null
  const entry = rowTokens.get(token)
  return entry && entry.schema === schema && entry.table === table ? entry.key : null
}

export interface ListState {
  conditions: Record<
    string,
    { value?: string; from?: string; to?: string; values?: string[]; choice?: 'earlier' | 'later' }
  >
  sort: { column: string; direction: 'ASC' | 'DESC' } | null
  page: number
  size: number
  searchOpen: boolean | null
  focusRow: number | null
  focusKind: 'link' | 'actions' | null
}

/** テーブルごとの一覧の状態（使った順に最大 100。UI-404）。 */
const listStates = new Map<string, ListState>()
let epoch = ''

export function resetMemory(currentEpoch: string) {
  if (epoch !== currentEpoch) {
    epoch = currentEpoch
    listStates.clear()
    rowTokens.clear()
  }
}

export function getListState(schema: string, table: string): ListState | undefined {
  const key = JSON.stringify([schema, table])
  const state = listStates.get(key)
  if (state) {
    listStates.delete(key)
    listStates.set(key, state)
  }
  return state
}

export function setListState(schema: string, table: string, state: ListState) {
  const key = JSON.stringify([schema, table])
  listStates.delete(key)
  listStates.set(key, state)
  while (listStates.size > 100) {
    const oldest = listStates.keys().next().value
    if (oldest === undefined) break
    listStates.delete(oldest)
  }
}
