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

import { ModalStackProvider, ThemeProvider, ToastProvider } from 'make-you-chic-ui'
import { render, screen, waitFor } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { vi } from 'vitest'
import { RouteSwitch } from '../app/routing/RouteSwitch'
import { AppStateProvider } from '../app/session/AppStateContext'
import { UnsavedGuardProvider } from '../app/unsaved/UnsavedGuard'
import { setAccessToken, type Session } from '../shared/api/apiClient'

export interface Call {
  method: string
  path: string
  body: unknown
  headers: Record<string, string>
}

export type Reply =
  { status?: number; body?: unknown; headers?: Record<string, string> } | 'network'
export type Handler = Reply | ((call: Call) => Reply)

/** fetch を「メソッド 道（問い合わせを除く）」の表で答える偽物に替え、届いた要求を記録する。 */
export function mockApi(routes: Record<string, Handler>) {
  const calls: Call[] = []
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === 'string' ? input : input.toString()
    const method = (init?.method ?? 'GET').toUpperCase()
    const path = url.replace(/^https?:\/\/[^/]+/, '')
    const bare = path.split('?')[0]
    let body: unknown = undefined
    if (typeof init?.body === 'string') {
      try {
        body = JSON.parse(init.body)
      } catch {
        body = init.body
      }
    }
    const call: Call = {
      method,
      path,
      body,
      headers: (init?.headers ?? {}) as Record<string, string>,
    }
    calls.push(call)
    const handler = routes[`${method} ${path}`] ?? routes[`${method} ${bare}`]
    const reply: Reply =
      typeof handler === 'function'
        ? handler(call)
        : (handler ?? { status: 404, body: { code: 'NOT_FOUND' } })
    if (reply === 'network') throw new TypeError('network')
    const status = reply.status ?? 200
    const text =
      reply.body === undefined
        ? ''
        : typeof reply.body === 'string'
          ? reply.body
          : JSON.stringify(reply.body)
    return new Response(status === 204 ? null : text, {
      status,
      headers: reply.headers ?? { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchMock)
  return calls
}

export const adminUser = {
  email: 'admin@example.com',
  admin: true,
  displayName: '管理 太郎',
  language: 'ja',
  theme: 'light',
  fontSize: 'md',
}

export const normalUser = {
  ...adminUser,
  email: 'user@example.com',
  admin: false,
  displayName: '一般 花子',
}

export function session(user = adminUser): Session {
  return { accessToken: 'token', expiresAt: '2026-12-31T00:00:00Z', user }
}

/** シェルが読む API の既定の答え。 */
export const shellRoutes: Record<string, Handler> = {
  'GET /api/me/navigation': { body: { items: [], emptyReason: 'NOT_CONFIGURED' } },
  'GET /api/me/work-role': {
    body: {
      roles: [
        { roleId: 1, name: '営業' },
        { roleId: 2, name: '閲覧' },
      ],
      current: { roleId: 1, name: '営業' },
    },
  },
  'GET /api/me/preferences': {
    body: {
      displayName: '管理 太郎',
      language: 'ja',
      theme: 'light',
      fontSize: 'md',
      displayTimeZone: 'Asia/Tokyo',
    },
  },
}

function entry(path: string, state: unknown) {
  const [withoutHash, hash] = path.split('#')
  const [pathname, search] = withoutHash.split('?')
  return { pathname, search: search ? '?' + search : '', hash: hash ? '#' + hash : '', state }
}

/** 道を開いてアプリを描く（本物の振り分けとシェルを通す）。 */
export function renderApp(
  path: string,
  options: { session?: Session | null; routes?: Record<string, Handler>; state?: unknown } = {},
) {
  const s = options.session === undefined ? session() : options.session
  // jsdom のブラウザの言語は en-US のため、未ログインの画面は日本語を保存した状態で始める
  if (!localStorage.getItem('mastersmith.display-settings')) {
    localStorage.setItem('mastersmith.display-settings', JSON.stringify({ language: 'ja' }))
  }
  setAccessToken(s ? s.accessToken : null)
  const calls = mockApi({ ...shellRoutes, ...options.routes })
  const router = createMemoryRouter(
    [
      {
        path: '*',
        element: (
          <UnsavedGuardProvider>
            <RouteSwitch />
          </UnsavedGuardProvider>
        ),
      },
    ],
    { initialEntries: [entry(path, options.state)] },
  )
  const result = render(
    <ThemeProvider>
      <ToastProvider>
        <ModalStackProvider>
          <AppStateProvider initialSession={s}>
            <RouterProvider router={router} />
          </AppStateProvider>
        </ModalStackProvider>
      </ToastProvider>
    </ThemeProvider>,
  )
  return { ...result, calls, router }
}

export async function findHeading(name: string | RegExp) {
  return screen.findByRole('heading', { name, level: 1 })
}

export { waitFor }
