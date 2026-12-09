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

import type { Language } from '../../app/i18n/types'

/** 利用者（トークンの応答の user）。 */
export interface SessionUser {
  email: string
  admin: boolean
  displayName: string
  language: string
  theme: string
  fontSize: string
}

export interface Session {
  accessToken: string
  expiresAt: string
  user: SessionUser
}

export interface Problem {
  code?: string
  fieldErrors?: { field: string; reason: string; message?: { ja: string; en: string } }[]
  [key: string]: unknown
}

export type ApiResult<T> =
  | { ok: true; status: number; data: T }
  | { ok: false; status: number; problem: Problem; networkError: boolean }

/** トークンを付けず、401 でも更新しない道（AUTH-123）。 */
const PUBLIC_PATHS = new Set([
  '/api/auth/login',
  '/api/auth/session/refresh',
  '/api/auth/session/logout',
  '/api/appearance',
  '/api/registration/verify',
  '/api/registration/complete',
])

interface Listener {
  onSession?: (session: Session) => void
  onSessionLost?: () => void
  onAdminForbidden?: (pathname: string) => void
}

let accessToken: string | null = null
let currentLanguage: () => Language = () => 'ja'
let refreshing: Promise<Session | null> | null = null
const listeners = new Set<Listener>()

export function setLanguageProvider(provider: () => Language) {
  currentLanguage = provider
}

export function subscribe(listener: Listener): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function hasAccessToken(): boolean {
  return accessToken !== null
}

function pathOf(path: string): string {
  const q = path.indexOf('?')
  return q < 0 ? path : path.substring(0, q)
}

async function send(
  method: string,
  path: string,
  body: unknown,
  headers: Record<string, string>,
  withToken: boolean,
): Promise<Response> {
  const h: Record<string, string> = { 'Accept-Language': currentLanguage(), ...headers }
  if (withToken && accessToken) h.Authorization = `Bearer ${accessToken}`
  let payload: BodyInit | undefined
  if (body !== undefined) {
    if (typeof body === 'string') {
      payload = body
    } else {
      payload = JSON.stringify(body)
    }
    if (!('Content-Type' in h)) h['Content-Type'] = 'application/json'
  }
  return fetch(path, { method, headers: h, body: payload, credentials: 'same-origin' })
}

async function toResult<T>(response: Response): Promise<ApiResult<T>> {
  const text = await response.text()
  if (response.ok) {
    if (text === '') return { ok: true, status: response.status, data: undefined as T }
    try {
      return { ok: true, status: response.status, data: JSON.parse(text) as T }
    } catch {
      return { ok: false, status: response.status, problem: {}, networkError: true }
    }
  }
  let problem: Problem = {}
  try {
    const parsed: unknown = text === '' ? {} : JSON.parse(text)
    if (parsed && typeof parsed === 'object') problem = parsed as Problem
  } catch {
    return { ok: false, status: response.status, problem: {}, networkError: true }
  }
  return { ok: false, status: response.status, problem, networkError: false }
}

/** 更新（同時の呼び出しは1回にまとめる。AUTH-125）。失敗なら null。 */
export function refreshSession(): Promise<Session | null> {
  if (!refreshing) {
    refreshing = (async () => {
      try {
        const response = await send('POST', '/api/auth/session/refresh', undefined, {}, false)
        const result = await toResult<Session>(response)
        if (result.ok && result.data && result.data.accessToken) {
          accessToken = result.data.accessToken
          listeners.forEach((l) => l.onSession?.(result.data))
          return result.data
        }
      } catch {
        // 通信の失敗も失敗として扱う
      }
      accessToken = null
      listeners.forEach((l) => l.onSessionLost?.())
      return null
    })().finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

/** API を呼ぶ。401 / AUTHENTICATION_REQUIRED は更新して1回だけ送り直す（AUTH-124）。 */
export async function api<T = unknown>(
  method: string,
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<ApiResult<T>> {
  const bare = pathOf(path)
  const isPublic = PUBLIC_PATHS.has(bare)
  const pathname = typeof window === 'undefined' ? '' : window.location.pathname
  try {
    let result = await toResult<T>(await send(method, path, body, headers, !isPublic))
    if (
      !isPublic &&
      !result.ok &&
      result.status === 401 &&
      result.problem.code === 'AUTHENTICATION_REQUIRED'
    ) {
      const session = await refreshSession()
      if (!session) return result
      result = await toResult<T>(await send(method, path, body, headers, true))
      if (
        !result.ok &&
        result.status === 401 &&
        result.problem.code === 'AUTHENTICATION_REQUIRED'
      ) {
        accessToken = null
        listeners.forEach((l) => l.onSessionLost?.())
      }
    }
    if (
      !result.ok &&
      result.status === 403 &&
      result.problem.code === 'ACCESS_DENIED' &&
      bare.startsWith('/api/admin/')
    ) {
      listeners.forEach((l) => l.onAdminForbidden?.(pathname))
      void refreshSession()
    }
    return result
  } catch {
    return { ok: false, status: 0, problem: {}, networkError: true }
  }
}

/** ログイン（成功ならトークンを持つ）。 */
export async function login(email: string, password: string): Promise<ApiResult<Session>> {
  const result = await api<Session>('POST', '/api/auth/login', { email, password })
  if (result.ok) {
    accessToken = result.data.accessToken
    listeners.forEach((l) => l.onSession?.(result.data))
  }
  return result
}

/** ログアウト（API の結果によらず画面の側のトークンを捨てる）。 */
export async function logout(): Promise<void> {
  try {
    await api('POST', '/api/auth/session/logout')
  } finally {
    accessToken = null
    listeners.forEach((l) => l.onSessionLost?.())
  }
}

/** 本文を JSON として読まずに応答を返す（ファイルの受け取り。401 の更新と送り直しは api と同じ）。通信の失敗は null。 */
export async function apiResponse(
  method: string,
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<Response | null> {
  try {
    let response = await send(method, path, body, headers, true)
    if (response.status === 401) {
      let code: string | undefined
      try {
        code = ((await response.clone().json()) as Problem).code
      } catch {
        code = undefined
      }
      if (code === 'AUTHENTICATION_REQUIRED') {
        const session = await refreshSession()
        if (!session) return response
        response = await send(method, path, body, headers, true)
      }
    }
    return response
  } catch {
    return null
  }
}
