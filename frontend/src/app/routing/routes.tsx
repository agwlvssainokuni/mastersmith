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

import { lazy, type ComponentType } from 'react'
import { LoginPage } from '../../features/auth/LoginPage'
import { LogoutPage } from '../../features/auth/LogoutPage'
import { HomePage } from '../../features/home/HomePage'
import type { RouteSpec } from './decideRoute'

// 業務データと管理の画面は、開いたときに読む（初回の読み込みを軽くする）
const MyPermissionsPage = lazy(() =>
  import('../../features/mypermissions/MyPermissionsPage').then((m) => ({
    default: m.MyPermissionsPage,
  })),
)
const PasswordPage = lazy(() =>
  import('../../features/preferences/PasswordPage').then((m) => ({ default: m.PasswordPage })),
)
const PreferencesPage = lazy(() =>
  import('../../features/preferences/PreferencesPage').then((m) => ({
    default: m.PreferencesPage,
  })),
)
const RegistrationPage = lazy(() =>
  import('../../features/registration/RegistrationPage').then((m) => ({
    default: m.RegistrationPage,
  })),
)
const TableListPage = lazy(() =>
  import('../../features/tables/TableListPage').then((m) => ({ default: m.TableListPage })),
)
const TableDetailPage = lazy(() =>
  import('../../features/tables/TableDetailPage').then((m) => ({ default: m.TableDetailPage })),
)
const TableCreatePage = lazy(() =>
  import('../../features/tables/TableFormPage').then((m) => ({ default: m.TableCreatePage })),
)
const TableEditPage = lazy(() =>
  import('../../features/tables/TableFormPage').then((m) => ({ default: m.TableEditPage })),
)
const UserAdminPage = lazy(() =>
  import('../../features/useradmin/UserAdminPage').then((m) => ({ default: m.UserAdminPage })),
)
const InvitationPage = lazy(() =>
  import('../../features/invitation/InvitationPage').then((m) => ({ default: m.InvitationPage })),
)
const GroupListPage = lazy(() =>
  import('../../features/roleadmin/GroupPages').then((m) => ({ default: m.GroupListPage })),
)
const GroupDetailPage = lazy(() =>
  import('../../features/roleadmin/GroupPages').then((m) => ({ default: m.GroupDetailPage })),
)
const RoleListPage = lazy(() =>
  import('../../features/roleadmin/GroupPages').then((m) => ({ default: m.RoleListPage })),
)
const RoleDetailPage = lazy(() =>
  import('../../features/roleadmin/RoleDetailPage').then((m) => ({ default: m.RoleDetailPage })),
)
const RoleTransferPage = lazy(() =>
  import('../../features/roletransfer/RoleTransferPage').then((m) => ({
    default: m.RoleTransferPage,
  })),
)
const DslPage = lazy(() =>
  import('../../features/dsl/DslPage').then((m) => ({ default: m.DslPage })),
)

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
  {
    pattern: '/admin/groups/:groupId',
    access: 'admin',
    placement: 'shell',
    component: GroupDetailPage,
  },
  { pattern: '/admin/roles', access: 'admin', placement: 'shell', component: RoleListPage },
  {
    pattern: '/admin/roles/:roleId',
    access: 'admin',
    placement: 'shell',
    component: RoleDetailPage,
  },
  {
    pattern: '/admin/roles/:roleId/assignments',
    access: 'admin',
    placement: 'shell',
    component: RoleDetailPage,
  },
  {
    pattern: '/admin/role-transfer',
    access: 'admin',
    placement: 'shell',
    component: RoleTransferPage,
  },
  { pattern: '/admin/dsl', access: 'admin', placement: 'shell', component: DslPage },
]

export function addRoutes(more: AppRoute[]) {
  routes.push(...more)
}
