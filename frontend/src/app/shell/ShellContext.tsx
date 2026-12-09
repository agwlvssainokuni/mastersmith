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
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { useLocation } from 'react-router'
import { api } from '../../shared/api/apiClient'
import { useAppState } from '../session/AppStateContext'
import type { Navigation } from './navigation'

export type Loadable<T> =
  { status: 'loading'; data?: T } | { status: 'ready'; data: T } | { status: 'failed'; data?: T }

export interface WorkRoleData {
  roles: { roleId: number; name: string }[]
  current: { roleId: number; name: string } | null
}

export type WorkRoleOutcome = 'switched' | 'rejected' | 'failed'

interface ShellValue {
  navigation: Loadable<Navigation>
  workRole: Loadable<WorkRoleData>
  reloadAll: () => void
  /** 作業ロールの切り替えが成功した回数（成功したときだけ移る画面が見る。UI-447）。 */
  switchedCount: number
  /**
   * 作業ロールの切り替えを送った後（UI-123）。
   * - switched: 作業ロール・業務のメニュー・結び付く画面を読み直す（業務のメニューの失敗は木を捨てる）。
   * - rejected: switched と同じく読み直す（割り当てが変わった可能性があるため）。
   * - failed: 作業ロールだけを読み直す（業務の記憶は消さない）。
   */
  afterWorkRoleChange: (outcome: WorkRoleOutcome) => void
}

const ShellContext = createContext<ShellValue | null>(null)

/** 業務のメニューと作業ロールを読む（UI-103・UI-120）。 */
export function ShellDataProvider({ children }: { children: ReactNode }) {
  const { auth, bumpWorkRole } = useAppState()
  const location = useLocation()
  const [navigation, setNavigation] = useState<Loadable<Navigation>>({ status: 'loading' })
  const [workRole, setWorkRole] = useState<Loadable<WorkRoleData>>({ status: 'loading' })
  const [trigger, setTrigger] = useState(0)
  // 作業ロールだけを読み直すきっかけ
  const [roleTrigger, setRoleTrigger] = useState(0)
  const [switchedCount, setSwitchedCount] = useState(0)
  const navSeq = useRef(0)
  const roleSeq = useRef(0)
  const dropOnFailure = useRef(true)
  const onLogout = location.pathname.toLowerCase().replace(/\/+$/, '') === '/logout'

  useEffect(() => {
    if (auth.status !== 'loggedIn' || onLogout) return
    const navId = ++navSeq.current
    setNavigation((prev) => ({ status: 'loading', data: prev.data }))
    void api<Navigation>('GET', '/api/me/navigation').then((r) => {
      if (navId !== navSeq.current) return
      if (r.ok) {
        dropOnFailure.current = false
        setNavigation({ status: 'ready', data: r.data })
      } else {
        const drop = dropOnFailure.current
        setNavigation((prev) =>
          drop || !prev.data ? { status: 'failed' } : { status: 'ready', data: prev.data },
        )
      }
    })
  }, [auth, location.pathname, location.search, trigger, onLogout])

  useEffect(() => {
    if (auth.status !== 'loggedIn' || onLogout) return
    const roleId = ++roleSeq.current
    void api<WorkRoleData>('GET', '/api/me/work-role').then((r) => {
      if (roleId !== roleSeq.current) return
      if (r.ok) setWorkRole({ status: 'ready', data: r.data })
      else
        setWorkRole((prev) =>
          prev.data ? { status: 'ready', data: prev.data } : { status: 'failed' },
        )
    })
  }, [auth, location.pathname, location.search, trigger, roleTrigger, onLogout])

  useEffect(() => {
    if (auth.status !== 'loggedIn') {
      dropOnFailure.current = true
      setNavigation({ status: 'loading' })
      setWorkRole({ status: 'loading' })
    }
  }, [auth.status])

  const reloadAll = useCallback(() => setTrigger((n) => n + 1), [])
  const afterWorkRoleChange = useCallback(
    (outcome: WorkRoleOutcome) => {
      if (outcome === 'failed') {
        setRoleTrigger((n) => n + 1)
        return
      }
      dropOnFailure.current = true
      bumpWorkRole()
      setTrigger((n) => n + 1)
      if (outcome === 'switched') setSwitchedCount((n) => n + 1)
    },
    [bumpWorkRole],
  )
  const value = useMemo(
    () => ({ navigation, workRole, reloadAll, switchedCount, afterWorkRoleChange }),
    [navigation, workRole, reloadAll, switchedCount, afterWorkRoleChange],
  )
  return <ShellContext.Provider value={value}>{children}</ShellContext.Provider>
}

export function useShell(): ShellValue {
  const value = useContext(ShellContext)
  if (!value) throw new Error('ShellDataProvider がありません')
  return value
}
