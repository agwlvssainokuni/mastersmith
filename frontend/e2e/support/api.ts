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

import { request, type APIRequestContext } from '@playwright/test'
import { adminEmail, adminPassword, baseURL } from './env'

/** API を管理者として呼ぶ（準備と後始末に使う）。 */
export async function adminApi(): Promise<{ ctx: APIRequestContext; call: Call; token: string }> {
  return userApi(adminEmail, adminPassword)
}

/** API を利用者として呼ぶ。 */
export async function userApi(
  email: string,
  password: string,
): Promise<{ ctx: APIRequestContext; call: Call; token: string }> {
  const ctx = await request.newContext({ baseURL })
  const login = await ctx.post('/api/auth/login', { data: { email, password } })
  if (!login.ok()) throw new Error(`ログインできません: ${login.status()} ${await login.text()}`)
  const token = (await login.json()).accessToken as string
  const call: Call = async (method, path, body) => {
    const r = await ctx.fetch(path, {
      method,
      headers: {
        Authorization: `Bearer ${token}`,
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      },
      data: body === undefined ? undefined : JSON.stringify(body),
    })
    const text = await r.text()
    return { status: r.status(), body: text ? JSON.parse(text) : null }
  }
  return { ctx, call, token }
}

export type Call = (
  method: string,
  path: string,
  body?: unknown,
) => Promise<{ status: number; body: any }>
