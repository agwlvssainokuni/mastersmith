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

/** 利用者の入力の確かめ（UI-175・UI-204・UI-211。判定の正はサーバー）。 */

export function codePoints(value: string): number {
  return [...value].length
}

export function trimWhiteSpace(value: string): string {
  return value.replace(/^\p{White_Space}+|\p{White_Space}+$/gu, '')
}

export type NameError = 'required' | 'tooLong' | 'invalidChar'

export function displayNameError(value: string): NameError | null {
  const trimmed = trimWhiteSpace(value)
  if (trimmed === '') return 'required'
  if (codePoints(trimmed) > 254) return 'tooLong'
  if (/[\p{Cc}\p{Cf}]/u.test(trimmed)) return 'invalidChar'
  return null
}

export type PasswordError = 'required' | 'tooShort' | 'tooLong'

export function passwordError(value: string): PasswordError | null {
  if (value === '') return 'required'
  if (codePoints(value) < 12) return 'tooShort'
  if (new TextEncoder().encode(value).length > 72) return 'tooLong'
  return null
}

export type ConfirmationError = 'required' | 'mismatch'

export function confirmationError(
  password: string,
  confirmation: string,
): ConfirmationError | null {
  if (confirmation === '') return 'required'
  return confirmation === password ? null : 'mismatch'
}
