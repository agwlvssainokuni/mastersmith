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

import { adminApi } from './support/api'

/**
 * 準備: 対象DB のスキーマから DSL を作って適用し、見本のスキーマを全部扱えるロールを管理者に割り当て、作業ロールにする。
 * 2回目からは、すでにあるものを使う。
 */
export default async function globalSetup() {
  const { ctx, call } = await adminApi()
  try {
    const status = await call('GET', '/api/admin/dsl/status')
    if (!status.body?.applied) {
      const preview = await call('POST', '/api/admin/dsl/preview/generate')
      if (preview.status !== 201)
        throw new Error(`DSL を作れません: ${preview.status} ${JSON.stringify(preview.body)}`)
      const applied = await call('POST', '/api/admin/dsl/apply', {
        previewId: preview.body.previewId,
      })
      if (applied.status !== 200) throw new Error(`DSL を適用できません: ${applied.status}`)
    }
    const roles = await call('GET', '/api/admin/roles')
    let role = roles.body.items.find((r: { name: string }) => r.name === 'E2E 担当')
    if (!role) {
      role = (await call('POST', '/api/admin/roles', { name: 'E2E 担当' })).body
      const saved = await call('PUT', `/api/admin/roles/${role.roleId}/permissions`, {
        scope: { schemaName: 'sample' },
        entries: [{ schemaName: 'sample', main: 'FULL', create: true, delete: true }],
      })
      if (saved.status !== 204)
        throw new Error(`権限を設定できません: ${saved.status} ${JSON.stringify(saved.body)}`)
      const userId = await findAdminId(call)
      const assigned = await call('POST', `/api/admin/roles/${role.roleId}/assignments`, { userId })
      if (assigned.status !== 204) throw new Error(`割り当てられません: ${assigned.status}`)
    }
    const chosen = await call('PUT', '/api/me/work-role', { roleId: role.roleId })
    if (chosen.status !== 204) throw new Error(`作業ロールにできません: ${chosen.status}`)
  } finally {
    await ctx.dispose()
  }
}

async function findAdminId(call: import('./support/api').Call): Promise<number> {
  const users = await call('GET', '/api/admin/users')
  const admin = users.body.items.find((u: { admin: boolean }) => u.admin)
  return admin.userId
}
