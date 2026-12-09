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

import { matchPath } from 'react-router'

export type Access = 'public' | 'auth' | 'admin'
export type Placement = 'shell' | 'standalone'

export interface RouteSpec {
  pattern: string
  access: Access
  placement: Placement
}

export type Decision<T extends RouteSpec> =
  | { kind: 'redirect'; to: string }
  | { kind: 'page'; route: T; params: Record<string, string | undefined> }
  | { kind: 'notFound' }
  | { kind: 'forbidden'; route: T }

/** 開いた道とログイン状態から表示を決める（UI-023）。パスの全体で一致を見る。 */
export function decideRoute<T extends RouteSpec>(
  routes: readonly T[],
  pathname: string,
  loggedIn: boolean,
  admin: boolean,
): Decision<T> {
  for (const route of routes) {
    const match = matchPath({ path: route.pattern, end: true, caseSensitive: false }, pathname)
    if (!match) continue
    if (route.access === 'public') return { kind: 'page', route, params: match.params }
    if (!loggedIn) return { kind: 'redirect', to: '/login' }
    if (route.access === 'admin' && !admin) return { kind: 'forbidden', route }
    return { kind: 'page', route, params: match.params }
  }
  return loggedIn ? { kind: 'notFound' } : { kind: 'redirect', to: '/login' }
}
