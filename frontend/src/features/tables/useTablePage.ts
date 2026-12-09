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

import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { useAppState } from '../../app/session/AppStateContext'
import { useShell } from '../../app/shell/ShellContext'
import { useDisplayTimeZone } from '../../app/time/DisplayTimeZone'
import { failureOf, type Failure } from './ErrorView'
import { resetMemory } from './memory'
import { call, labelText, type Definition } from './tablesApi'

export interface TableRef {
  schema: string
  table: string
  item: string | null
}

/** 道の問い合わせからテーブルを読む（無ければ null）。 */
export function useTableRef(): TableRef | null {
  const location = useLocation()
  const params = new URLSearchParams(location.search)
  const schema = params.get('schema')
  const table = params.get('table')
  if (!schema || !table) return null
  return { schema, table, item: params.get('item') }
}

export type DefState =
  | { status: 'loading' }
  | { status: 'failed'; failure: Failure }
  | { status: 'ready'; def: Definition }

/**
 * 定義を読む（用途つき）。403 では業務のメニューと作業ロールを読み直す（UI-406）。
 * reload（定義が変わったときの読み直し。UI-407）は、読めている定義を残したまま読み直し、
 * 画面の入力・一覧の状態を捨てない。
 */
export function useDefinition(ref: TableRef | null, purpose: 'VIEW' | 'CREATE' | 'UPDATE') {
  const { authEpoch, workRoleEpoch } = useAppState()
  const { reloadAll } = useShell()
  const [state, setState] = useState<DefState>({ status: 'loading' })
  const [counter, setCounter] = useState(0)
  const soft = useRef(false)
  resetMemory(`${authEpoch}:${workRoleEpoch}`)
  useEffect(() => {
    if (!ref) {
      setState({
        status: 'failed',
        failure: { status: 404, code: 'BUSINESS_TABLE_NOT_FOUND', networkError: false },
      })
      return
    }
    let alive = true
    const keep = soft.current
    soft.current = false
    setState((prev) => (keep && prev.status === 'ready' ? prev : { status: 'loading' }))
    void call<Definition>('POST', '/api/tables/definition', {
      schema: ref.schema,
      table: ref.table,
      purpose,
    }).then((r) => {
      if (!alive) return
      if (r.ok) {
        setState({ status: 'ready', def: r.data })
      } else {
        if (r.status === 403) reloadAll()
        setState({ status: 'failed', failure: failureOf(r) })
      }
    })
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ref?.schema, ref?.table, purpose, counter, workRoleEpoch])
  const reload = useCallback(() => {
    soft.current = true
    setCounter((n) => n + 1)
  }, [])
  return { state, reload }
}

/** 403 を受けたら業務のメニューと作業ロールを読み直す（UI-406）。 */
export function useForbiddenReload(): (status: number) => void {
  const { reloadAll } = useShell()
  return useCallback(
    (status: number) => {
      if (status === 403) reloadAll()
    },
    [reloadAll],
  )
}

/** 時点の型を持つときは、表示のタイムゾーンを待つ（UI-410）。 */
export function useZoneFor(needsZone: boolean): { wait: boolean; zone: string | null } {
  const { state } = useDisplayTimeZone()
  if (!needsZone) return { wait: false, zone: state.status === 'ready' ? state.zone : null }
  if (state.status === 'loading') return { wait: true, zone: null }
  return { wait: false, zone: state.status === 'ready' ? state.zone : null }
}

export function useTableName(def: Definition | null): string {
  const { language } = useI18n()
  return def ? labelText(def.displayName, language, def.table) : ''
}
