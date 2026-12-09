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

import type { ComponentType } from 'react'
import { LoginPage } from '../../features/auth/LoginPage'
import { LogoutPage } from '../../features/auth/LogoutPage'
import { HomePage } from '../../features/home/HomePage'
import type { RouteSpec } from './decideRoute'

export interface AppRoute extends RouteSpec {
  component: ComponentType<{ params: Record<string, string | undefined> }>
}

/** 道と画面の一覧（UI-020）。機能を足すときはここに足す。 */
export const routes: AppRoute[] = [
  { pattern: '/login', access: 'public', placement: 'standalone', component: LoginPage },
  { pattern: '/logout', access: 'auth', placement: 'standalone', component: LogoutPage },
  { pattern: '/', access: 'auth', placement: 'shell', component: HomePage },
]

export function addRoutes(more: AppRoute[]) {
  routes.push(...more)
}
