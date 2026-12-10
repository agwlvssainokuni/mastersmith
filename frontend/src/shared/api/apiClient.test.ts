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

import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mockApi, session } from '../../test/harness'
import { dispositionName, saveBlob } from '../admin/download'
import {
  api,
  apiResponse,
  hasAccessToken,
  login,
  logout,
  refreshSession,
  setAccessToken,
  setLanguageProvider,
  subscribe,
} from './apiClient'

const unauthorized = { status: 401, body: { code: 'AUTHENTICATION_REQUIRED' } }
const refreshed = { body: { ...session(), accessToken: 'new-token' } }

describe('API の呼び出し', () => {
  const onSession = vi.fn()
  const onSessionLost = vi.fn()
  const onAdminForbidden = vi.fn()
  let unsubscribe: () => void

  beforeEach(() => {
    setAccessToken('token')
    unsubscribe = subscribe({ onSession, onSessionLost, onAdminForbidden })
  })
  afterEach(() => {
    unsubscribe()
    onSession.mockReset()
    onSessionLost.mockReset()
    onAdminForbidden.mockReset()
    setLanguageProvider(() => 'ja')
  })

  it('トークンと言語を付けて送り、本文を読む', async () => {
    setLanguageProvider(() => 'en')
    const calls = mockApi({
      'POST /api/x': { body: { a: 1 } },
      'PUT /api/text': { status: 204 },
      'POST /api/auth/login': { status: 401, body: { code: 'LOGIN_FAILED' } },
    })
    expect(await api('POST', '/api/x?q=1', { b: 2 })).toEqual({
      ok: true,
      status: 200,
      data: { a: 1 },
    })
    expect(calls[0].headers).toMatchObject({
      Authorization: 'Bearer token',
      'Accept-Language': 'en',
      'Content-Type': 'application/json',
    })
    expect(calls[0].body).toEqual({ b: 2 })
    // 文字の本文はそのまま送り、Content-Type を指定すればそれを使う
    expect(await api('PUT', '/api/text', 'raw', { 'Content-Type': 'text/plain' })).toEqual({
      ok: true,
      status: 204,
      data: undefined,
    })
    expect(calls[1].body).toBe('raw')
    expect(calls[1].headers['Content-Type']).toBe('text/plain')
    // 公開の道にはトークンを付けず、401 でも更新しない
    const r = await api('POST', '/api/auth/login', {})
    expect(r).toMatchObject({ ok: false, status: 401, problem: { code: 'LOGIN_FAILED' } })
    expect(calls[2].headers.Authorization).toBeUndefined()
    expect(calls.length).toBe(3)
  })

  it('読めない本文と通信の失敗', async () => {
    mockApi({
      'GET /api/ok-broken': { body: 'not json', headers: { 'Content-Type': 'text/plain' } },
      'GET /api/ng-broken': {
        status: 500,
        body: 'not json',
        headers: { 'Content-Type': 'text/plain' },
      },
      'GET /api/ng-empty': { status: 500 },
      'GET /api/ng-scalar': { status: 500, body: '1' },
      'GET /api/down': 'network',
    })
    expect(await api('GET', '/api/ok-broken')).toMatchObject({ ok: false, networkError: true })
    expect(await api('GET', '/api/ng-broken')).toMatchObject({ ok: false, networkError: true })
    expect(await api('GET', '/api/ng-empty')).toEqual({
      ok: false,
      status: 500,
      problem: {},
      networkError: false,
    })
    expect(await api('GET', '/api/ng-scalar')).toMatchObject({ problem: {}, networkError: false })
    expect(await api('GET', '/api/down')).toEqual({
      ok: false,
      status: 0,
      problem: {},
      networkError: true,
    })
  })

  it('401 なら更新して1回だけ送り直す', async () => {
    let first = true
    const calls = mockApi({
      'GET /api/x': () => {
        if (first) {
          first = false
          return unauthorized
        }
        return { body: { ok: 1 } }
      },
      'POST /api/auth/session/refresh': refreshed,
    })
    expect(await api('GET', '/api/x')).toMatchObject({ ok: true, data: { ok: 1 } })
    expect(onSession).toHaveBeenCalledTimes(1)
    expect(calls.at(-1)?.headers.Authorization).toBe('Bearer new-token')
    expect(hasAccessToken()).toBe(true)
  })

  it('送り直しても 401 ならセッションを失う', async () => {
    mockApi({ 'GET /api/x': unauthorized, 'POST /api/auth/session/refresh': refreshed })
    expect(await api('GET', '/api/x')).toMatchObject({ ok: false, status: 401 })
    expect(onSessionLost).toHaveBeenCalledTimes(1)
    expect(hasAccessToken()).toBe(false)
  })

  it('更新できなければ元の結果を返す（同時の更新は1回にまとめる）', async () => {
    const calls = mockApi({
      'GET /api/x': unauthorized,
      'POST /api/auth/session/refresh': { status: 401, body: {} },
    })
    const [a, b] = await Promise.all([api('GET', '/api/x'), api('GET', '/api/x')])
    expect(a).toMatchObject({ status: 401 })
    expect(b).toMatchObject({ status: 401 })
    expect(calls.filter((c) => c.path === '/api/auth/session/refresh').length).toBe(1)
    // 更新できなければ送り直さない（どちらも1回だけ送る）
    expect(calls.filter((c) => c.path === '/api/x').length).toBe(2)
    expect(onSessionLost).toHaveBeenCalledTimes(1)
    expect(hasAccessToken()).toBe(false)
    // 通信の失敗も更新の失敗として扱う
    mockApi({ 'POST /api/auth/session/refresh': 'network' })
    expect(await refreshSession()).toBeNull()
  })

  it('401 でも AUTHENTICATION_REQUIRED でなければ更新しない', async () => {
    const calls = mockApi({
      'GET /api/x': { status: 401, body: { code: 'OTHER' } },
      'GET /api/y': { status: 401, body: 'not json', headers: { 'Content-Type': 'text/plain' } },
      'POST /api/auth/session/refresh': refreshed,
    })
    expect(await api('GET', '/api/x')).toEqual({
      ok: false,
      status: 401,
      problem: { code: 'OTHER' },
      networkError: false,
    })
    expect(await api('GET', '/api/y')).toMatchObject({ ok: false, status: 401 })
    expect(calls.map((c) => c.path)).toEqual(['/api/x', '/api/y'])
    expect(onSession).not.toHaveBeenCalled()
    expect(onSessionLost).not.toHaveBeenCalled()
    expect(hasAccessToken()).toBe(true)
  })

  it.each([
    '/api/auth/login',
    '/api/auth/session/refresh',
    '/api/auth/session/logout',
    '/api/appearance',
    '/api/registration/verify',
    '/api/registration/complete',
  ])('公開の道 %s にはトークンを付けず、401 でも更新しない', async (path) => {
    const calls = mockApi({ [`POST ${path}`]: unauthorized })
    expect(await api('POST', path, {})).toEqual({
      ok: false,
      status: 401,
      problem: { code: 'AUTHENTICATION_REQUIRED' },
      networkError: false,
    })
    expect(calls).toHaveLength(1)
    expect(calls[0].headers.Authorization).toBeUndefined()
    expect(onSessionLost).not.toHaveBeenCalled()
    expect(hasAccessToken()).toBe(true)
  })

  describe('403 の扱い（シェルへの知らせ）', () => {
    const denied = { status: 403, body: { code: 'ACCESS_DENIED' } }
    afterEach(() => window.history.pushState({}, '', '/'))

    it('管理の API の 403・ACCESS_DENIED は今の道を知らせてセッションを更新し、結果はそのまま返す', async () => {
      window.history.pushState({}, '', '/admin/users')
      const calls = mockApi({
        'GET /api/admin/users': denied,
        'GET /api/me/x': { body: {} },
        'POST /api/auth/session/refresh': refreshed,
      })
      expect(await api('GET', '/api/admin/users?page=2')).toEqual({
        ok: false,
        status: 403,
        problem: { code: 'ACCESS_DENIED' },
        networkError: false,
      })
      expect(onAdminForbidden).toHaveBeenCalledTimes(1)
      expect(onAdminForbidden).toHaveBeenCalledWith('/admin/users')
      // 送り直しはしない（管理の要求は1回だけ）
      expect(calls.filter((c) => c.path.startsWith('/api/admin/')).length).toBe(1)
      await vi.waitFor(() => expect(onSession).toHaveBeenCalledTimes(1))
      expect(calls.filter((c) => c.path === '/api/auth/session/refresh').length).toBe(1)
      // 更新で得たトークンを次の要求に付ける
      await api('GET', '/api/me/x')
      expect(calls.at(-1)?.headers.Authorization).toBe('Bearer new-token')
    })

    it.each([
      ['管理でない道の ACCESS_DENIED', '/api/me/x', denied],
      ['業務の道の ACCESS_DENIED', '/api/tables/definition', denied],
      ['/api/admin で始まるが区切りの違う道', '/api/adminx', denied],
      [
        '管理の道で code が FORBIDDEN',
        '/api/admin/users',
        { status: 403, body: { code: 'FORBIDDEN' } },
      ],
      ['管理の道で本文の無い 403', '/api/admin/users', { status: 403 }],
    ])('%s は知らせず、更新もしない', async (_name, path, reply) => {
      window.history.pushState({}, '', '/admin/users')
      const calls = mockApi({ [`GET ${path}`]: reply, 'POST /api/auth/session/refresh': refreshed })
      expect(await api('GET', path)).toMatchObject({ ok: false, status: 403, networkError: false })
      expect(onAdminForbidden).not.toHaveBeenCalled()
      expect(calls.map((c) => c.path)).toEqual([path])
    })
  })

  it('ログインとログアウト', async () => {
    setAccessToken(null)
    let reply: unknown = { status: 401, body: { code: 'LOGIN_FAILED' } }
    const calls = mockApi({
      'POST /api/auth/login': () => reply as never,
      'POST /api/auth/session/logout': 'network',
    })
    expect((await login('a@example.com', 'x')).ok).toBe(false)
    expect(hasAccessToken()).toBe(false)
    expect(onSession).not.toHaveBeenCalled()
    reply = { body: session() }
    expect((await login('a@example.com', 'x')).ok).toBe(true)
    expect(hasAccessToken()).toBe(true)
    expect(onSession).toHaveBeenCalledTimes(1)
    expect(onSession).toHaveBeenCalledWith(session())
    expect(calls[1].body).toEqual({ email: 'a@example.com', password: 'x' })
    // ログアウトは通信に失敗しても画面の側のトークンを捨てる
    await logout()
    expect(hasAccessToken()).toBe(false)
    expect(onSessionLost).toHaveBeenCalledTimes(1)
    // ログアウトの要求は送っている（公開の道なのでトークンは付けない）
    expect(calls.map((c) => `${c.method} ${c.path}`)).toEqual([
      'POST /api/auth/login',
      'POST /api/auth/login',
      'POST /api/auth/session/logout',
    ])
    expect(calls[2].headers.Authorization).toBeUndefined()
  })

  it('ファイルの受け取り（401 の更新と通信の失敗）', async () => {
    let n = 0
    mockApi({
      'GET /api/file': () => (n++ === 0 ? unauthorized : { body: 'data' }),
      'GET /api/file-401': { status: 401, body: 'not json' },
      'GET /api/file-lost': unauthorized,
      'GET /api/file-down': 'network',
      'POST /api/auth/session/refresh': refreshed,
    })
    const r = await apiResponse('GET', '/api/file')
    expect(r?.status).toBe(200)
    expect(await r?.text()).toBe('data')
    // コードを読めない 401 は更新しない
    expect((await apiResponse('GET', '/api/file-401'))?.status).toBe(401)
    expect(onSession).toHaveBeenCalledTimes(1)
    expect(await apiResponse('GET', '/api/file-down')).toBeNull()
    mockApi({
      'GET /api/file-lost': unauthorized,
      'POST /api/auth/session/refresh': { status: 401, body: {} },
    })
    expect((await apiResponse('GET', '/api/file-lost'))?.status).toBe(401)
    expect(onSessionLost).toHaveBeenCalledTimes(1)
  })

  it('ファイルの受け取りでも、送り直してまた 401 ならセッションを失う', async () => {
    mockApi({ 'GET /api/file': unauthorized, 'POST /api/auth/session/refresh': refreshed })
    expect((await apiResponse('GET', '/api/file'))?.status).toBe(401)
    expect(onSessionLost).toHaveBeenCalledTimes(1)
    expect(hasAccessToken()).toBe(false)
  })

  it('ファイルの受け取りでも、管理の API の 403 は知らせてセッションを更新する', async () => {
    const calls = mockApi({
      'GET /api/admin/dsl/applied/file': { status: 403, body: { code: 'ACCESS_DENIED' } },
      'GET /api/admin/other': { status: 403, body: { code: 'OTHER' } },
      'GET /api/me/file': { status: 403, body: { code: 'ACCESS_DENIED' } },
      'POST /api/auth/session/refresh': refreshed,
    })
    expect((await apiResponse('GET', '/api/me/file'))?.status).toBe(403)
    expect((await apiResponse('GET', '/api/admin/other'))?.status).toBe(403)
    expect(onAdminForbidden).not.toHaveBeenCalled()
    const r = await apiResponse('GET', '/api/admin/dsl/applied/file')
    expect(r?.status).toBe(403)
    // 呼び出し元も本文を読める（判定は写しから読む）
    expect(await r?.json()).toEqual({ code: 'ACCESS_DENIED' })
    expect(onAdminForbidden).toHaveBeenCalledWith(window.location.pathname)
    await vi.waitFor(() =>
      expect(calls.some((c) => c.path === '/api/auth/session/refresh')).toBe(true),
    )
  })
})

describe('ファイルの保存', () => {
  it('一時的な URL で保存させ、後で捨てる', async () => {
    const create = vi.fn(() => 'blob:x')
    const revoke = vi.fn()
    // jsdom には無いので補う（このファイルの中だけ）
    Object.assign(URL, { createObjectURL: create, revokeObjectURL: revoke })
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      expect(this.download).toBe('a.txt')
      expect(this.getAttribute('href')).toBe('blob:x')
    })
    saveBlob(new Blob(['x']), 'a.txt')
    expect(click).toHaveBeenCalledTimes(1)
    expect(document.querySelector('a[download]')).toBeNull()
    await vi.waitFor(() => expect(revoke).toHaveBeenCalledWith('blob:x'))
    click.mockRestore()
  })

  it('Content-Disposition から名前を取り出す', () => {
    expect(dispositionName(null)).toEqual({ star: null, plain: null })
    expect(dispositionName(`attachment; filename="a.txt"; filename*=UTF-8''%E3%81%82.txt`)).toEqual(
      { star: 'あ.txt', plain: 'a.txt' },
    )
    expect(dispositionName('attachment; filename=b.csv')).toEqual({ star: null, plain: 'b.csv' })
    // 壊れた符号は使わない
    expect(dispositionName(`attachment; filename*=UTF-8''%E3%81`)).toEqual({
      star: null,
      plain: null,
    })
  })
})
