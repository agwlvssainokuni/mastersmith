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
import { DslPage } from '../../features/dsl/DslPage'
import { HomePage } from '../../features/home/HomePage'
import { InvitationPage } from '../../features/invitation/InvitationPage'
import { MyPermissionsPage } from '../../features/mypermissions/MyPermissionsPage'
import { PasswordPage } from '../../features/preferences/PasswordPage'
import { PreferencesPage } from '../../features/preferences/PreferencesPage'
import { RegistrationPage } from '../../features/registration/RegistrationPage'
import { GroupDetailPage, GroupListPage, RoleListPage } from '../../features/roleadmin/GroupPages'
import { RoleDetailPage } from '../../features/roleadmin/RoleDetailPage'
import { RoleTransferPage } from '../../features/roletransfer/RoleTransferPage'
import { TableDetailPage } from '../../features/tables/TableDetailPage'
import { TableCreatePage, TableEditPage } from '../../features/tables/TableFormPage'
import { TableListPage } from '../../features/tables/TableListPage'
import { UserAdminPage } from '../../features/useradmin/UserAdminPage'
import type { RouteSpec } from './decideRoute'

export interface AppRoute extends RouteSpec {
  component: ComponentType<{ params: Record<string, string | undefined> }>
}

/** 道と画面の一覧（UI-020）。機能を足すときはここに足す。 */
export const routes: AppRoute[] = [
  { pattern: '/login', access: 'public', placement: 'standalone', component: LoginPage },
  { pattern: '/logout', access: 'auth', placement: 'standalone', component: LogoutPage },
  { pattern: '/register', access: 'public', placement: 'standalone', component: RegistrationPage },
  { pattern: '/', access: 'auth', placement: 'shell', component: HomePage },
  { pattern: '/me/preferences', access: 'auth', placement: 'shell', component: PreferencesPage },
  { pattern: '/me/password', access: 'auth', placement: 'shell', component: PasswordPage },
  { pattern: '/me/permissions', access: 'auth', placement: 'shell', component: MyPermissionsPage },
  { pattern: '/tables', access: 'auth', placement: 'shell', component: TableListPage },
  { pattern: '/tables/row', access: 'auth', placement: 'shell', component: TableDetailPage },
  { pattern: '/tables/new', access: 'auth', placement: 'shell', component: TableCreatePage },
  { pattern: '/tables/edit', access: 'auth', placement: 'shell', component: TableEditPage },
  { pattern: '/admin/users', access: 'admin', placement: 'shell', component: UserAdminPage },
  { pattern: '/admin/invitations', access: 'admin', placement: 'shell', component: InvitationPage },
  { pattern: '/admin/groups', access: 'admin', placement: 'shell', component: GroupListPage },
  { pattern: '/admin/groups/:groupId', access: 'admin', placement: 'shell', component: GroupDetailPage },
  { pattern: '/admin/roles', access: 'admin', placement: 'shell', component: RoleListPage },
  { pattern: '/admin/roles/:roleId', access: 'admin', placement: 'shell', component: RoleDetailPage },
  { pattern: '/admin/roles/:roleId/assignments', access: 'admin', placement: 'shell', component: RoleDetailPage },
  { pattern: '/admin/role-transfer', access: 'admin', placement: 'shell', component: RoleTransferPage },
  { pattern: '/admin/dsl', access: 'admin', placement: 'shell', component: DslPage },
]

export function addRoutes(more: AppRoute[]) {
  routes.push(...more)
}
