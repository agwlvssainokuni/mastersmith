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

/**
 * シェルが扱う失敗か（/api/admin/ の 403 / ACCESS_DENIED。シェルが権限が無い表示に替え、ログイン状態を読み直す。UI-041）。
 * 画面はこのときだけ自分の知らせを出さない。ほかの 403 は、ほかの失敗と同じく画面が知らせる。
 */
export function shellHandles(status: number, code: string | undefined): boolean {
  return status === 403 && code === 'ACCESS_DENIED'
}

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

/** 応答の状態と code（判定に使う）。 */
interface Outcome {
  status: number
  code: string | undefined
}

/**
 * 送信と、api・apiResponse で共通の後処理（判定は1か所）。
 * - 401 / AUTHENTICATION_REQUIRED は更新して1回だけ送り直し、送り直しでまた 401 なら未ログインにする（AUTH-124）。
 * - /api/admin/ の 403 / ACCESS_DENIED は権限が無い表示を知らせ、ログイン状態を読み直す（UI-041）。
 */
async function exchange<R>(
  method: string,
  path: string,
  body: unknown,
  headers: Record<string, string>,
  read: (response: Response) => Promise<R>,
  outcome: (result: R) => Outcome,
): Promise<R> {
  const bare = pathOf(path)
  const isPublic = PUBLIC_PATHS.has(bare)
  const pathname = typeof window === 'undefined' ? '' : window.location.pathname
  const unauthorized = (o: Outcome) => o.status === 401 && o.code === 'AUTHENTICATION_REQUIRED'
  let result = await read(await send(method, path, body, headers, !isPublic))
  if (!isPublic && unauthorized(outcome(result))) {
    const session = await refreshSession()
    if (!session) return result
    result = await read(await send(method, path, body, headers, true))
    if (unauthorized(outcome(result))) {
      accessToken = null
      listeners.forEach((l) => l.onSessionLost?.())
    }
  }
  const last = outcome(result)
  if (shellHandles(last.status, last.code) && bare.startsWith('/api/admin/')) {
    listeners.forEach((l) => l.onAdminForbidden?.(pathname))
    void refreshSession()
  }
  return result
}

/** API を呼ぶ。401 / AUTHENTICATION_REQUIRED は更新して1回だけ送り直す（AUTH-124）。 */
export async function api<T = unknown>(
  method: string,
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<ApiResult<T>> {
  try {
    return await exchange(method, path, body, headers, toResult<T>, (r) => ({
      status: r.status,
      code: r.ok ? undefined : r.problem.code,
    }))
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

/** 失敗の応答の code（本文は読み残すため写しから読む）。読めなければ undefined。 */
export async function problemCode(response: Response): Promise<string | undefined> {
  if (response.ok) return undefined
  try {
    const parsed: unknown = await response.clone().json()
    return parsed && typeof parsed === 'object' ? (parsed as Problem).code : undefined
  } catch {
    return undefined
  }
}

/**
 * 本文を JSON として読まずに応答を返す（ファイルの受け取り）。
 * 401 の更新と送り直し・送り直しでまた 401 のときの未ログイン・管理の 403 の扱いは api と同じ。通信の失敗は null。
 */
export async function apiResponse(
  method: string,
  path: string,
  body?: unknown,
  headers: Record<string, string> = {},
): Promise<Response | null> {
  try {
    const result = await exchange(
      method,
      path,
      body,
      headers,
      async (response) => ({ response, code: await problemCode(response) }),
      (r) => ({ status: r.response.status, code: r.code }),
    )
    return result.response
  } catch {
    return null
  }
}
