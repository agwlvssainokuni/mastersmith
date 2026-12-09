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

/** 応答の本文をファイルとして保存させる（一時的な URL は保存の後すぐに捨てる）。 */
export function saveBlob(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = name
  document.body.appendChild(a)
  a.click()
  a.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}

/** Content-Disposition から保存の名前を取り出す（filename* → filename）。 */
export function dispositionName(header: string | null): {
  star: string | null
  plain: string | null
} {
  if (!header) return { star: null, plain: null }
  const star = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(header)
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(header)
  let decoded: string | null = null
  if (star) {
    try {
      decoded = decodeURIComponent(star[1])
    } catch {
      decoded = null
    }
  }
  return { star: decoded, plain: plain ? plain[1] : null }
}
