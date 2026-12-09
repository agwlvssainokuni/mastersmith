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

// 管理の画面のテストで使う道具（読み直しの間・送信の待ちを見るため）。
import { vi } from 'vitest'

/** 当たる要求の応答を、返した関数を呼ぶまで止める。 */
export function holdFetch(match: (url: string, method: string) => boolean): () => void {
  const original = globalThis.fetch
  let release: () => void = () => {}
  const gate = new Promise<void>((resolve) => {
    release = resolve
  })
  vi.stubGlobal('fetch', (input: RequestInfo | URL, init?: RequestInit) =>
    match(String(input), (init?.method ?? 'GET').toUpperCase())
      ? gate.then(() => original(input, init))
      : original(input, init),
  )
  return release
}

/** 5 秒の待ち（UI-048）をすぐに来させる。返した関数で戻す。 */
export function hurrySlow(): () => void {
  const real = window.setTimeout.bind(window)
  const spy = vi
    .spyOn(window, 'setTimeout')
    .mockImplementation(((fn: () => void, ms?: number) =>
      real(fn, ms === 5000 ? 0 : ms)) as unknown as typeof window.setTimeout)
  return () => spy.mockRestore()
}
