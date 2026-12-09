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

import { randomUUID } from 'node:crypto'
import { adminApi } from './support/api'
import { userEmail } from './support/env'
import { registrationLink } from './support/mail'

/**
 * 準備: 対象DB のスキーマから DSL を作って適用し、見本のスキーマを全部扱えるロールを管理者に割り当て、作業ロールにする。
 * 2回目からは、すでにあるものを使う。
 */
export default async function globalSetup() {
  const { ctx, call, token } = await adminApi()
  const download = async (path: string) =>
    (await ctx.get(path, { headers: { Authorization: `Bearer ${token}` } })).text()
  const upload = async (yaml: string) => {
    const r = await ctx.post('/api/admin/dsl/preview?source=UPLOAD', {
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/yaml' },
      data: yaml,
    })
    return { status: r.status(), text: await r.text() }
  }
  try {
    const status = await call('GET', '/api/admin/dsl/status')
    if (!status.body?.applied) {
      const generated = await call('POST', '/api/admin/dsl/preview/generate')
      if (generated.status !== 201)
        throw new Error(`DSL を作れません: ${generated.status} ${JSON.stringify(generated.body)}`)
      // 社員の部署を参照ピッカー（lookup）にした DSL を投入する（生成は外部キーを select にするため）
      const yaml = await download('/api/admin/dsl/preview/download')
      const uploaded = await upload(withLookup(yaml))
      if (uploaded.status !== 201)
        throw new Error(`DSL を投入できません: ${uploaded.status} ${uploaded.text}`)
      const applied = await call('POST', '/api/admin/dsl/apply', {
        previewId: JSON.parse(uploaded.text).previewId,
      })
      if (applied.status !== 200) throw new Error(`DSL を適用できません: ${applied.status}`)
    }
    const groups = await call('GET', '/api/admin/groups')
    if (!groups.body.items.some((g: { name: string }) => g.name === 'E2E グループ')) {
      await call('POST', '/api/admin/groups', { name: 'E2E グループ' })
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
    // 管理者でない利用者（招待 → メール → 登録）
    const users = await call('GET', '/api/admin/users')
    if (!users.body.items.some((u: { email: string }) => u.email === userEmail)) {
      const invited = await call('POST', '/api/admin/invitations', {
        email: userEmail,
        language: 'ja',
      })
      if (invited.status !== 201)
        throw new Error(`招待できません: ${invited.status} ${JSON.stringify(invited.body)}`)
      const token = new URL(await registrationLink(userEmail)).hash.replace(/^#token=/, '')
      const password = 'E2e-' + randomUUID()
      const done = await call('POST', '/api/registration/complete', {
        token,
        displayName: '一般 花子',
        password,
        passwordConfirmation: password,
        language: 'ja',
        theme: 'light',
        fontSize: 'md',
      })
      if (done.status !== 204)
        throw new Error(`登録できません: ${done.status} ${JSON.stringify(done.body)}`)
      process.env.E2E_USER_PASSWORD = password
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

/** 生成した DSL の sample.emp.dept_code を参照ピッカー（部署を名前で探す）にする。 */
export function withLookup(yaml: string): string {
  const lines = yaml.split('\n')
  const tableAt = lines.findIndex((l) => /^\s+emp:\s*$/.test(l))
  const start = lines.findIndex((l, i) => i > tableAt && /^\s+dept_code:\s*$/.test(l))
  if (tableAt < 0 || start < 0) throw new Error('DSL に sample.emp.dept_code が見つかりません')
  const indent = lines[start].search(/\S/)
  let end = start + 1
  while (end < lines.length && (lines[end].trim() === '' || lines[end].search(/\S/) > indent)) end++
  const pad = ' '.repeat(indent + 2)
  const body = lines.slice(start + 1, end)
  const kept: string[] = []
  let skipping = false
  for (const line of body) {
    const depth = line.search(/\S/)
    if (skipping && depth > indent + 2) continue
    skipping = false
    if (line.startsWith(pad + 'options:')) {
      skipping = true
      continue
    }
    kept.push(line.startsWith(pad + 'formPart:') ? `${pad}formPart: lookup` : line)
  }
  kept.push(
    `${pad}options: { source: LOOKUP, table: dept, valueColumn: code, labelColumn: name, ` +
      `lookupSearch: [ { column: name, operator: CONTAINS }, { column: code, operator: EQUALS } ], ` +
      `lookupList: [ { column: code, order: 1 }, { column: name, order: 2 } ] }`,
  )
  return [...lines.slice(0, start + 1), ...kept, ...lines.slice(end)].join('\n')
}
