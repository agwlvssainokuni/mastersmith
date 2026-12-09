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

import { request } from '@playwright/test'

/** 手元のメールの受け手（Mailpit）から、宛先に届いた最新の登録のリンクを取る。 */
export async function registrationLink(to: string): Promise<string> {
  const base = process.env.E2E_MAILPIT_URL
  if (!base) throw new Error('E2E_MAILPIT_URL がありません')
  const ctx = await request.newContext({ baseURL: base })
  try {
    for (let i = 0; i < 30; i++) {
      const found = await (
        await ctx.get(`/api/v1/search?query=${encodeURIComponent(`to:"${to}"`)}`)
      ).json()
      const id = found.messages?.[0]?.ID
      if (id) {
        const text = (await (await ctx.get(`/api/v1/message/${id}`)).json()).Text as string
        const link = text.match(/https?:\/\/\S+\/register#token=[A-Za-z0-9_-]+/)
        if (link) return link[0]
      }
      await new Promise((r) => setTimeout(r, 500))
    }
    throw new Error(`${to} への招待のメールが届きません`)
  } finally {
    await ctx.dispose()
  }
}
