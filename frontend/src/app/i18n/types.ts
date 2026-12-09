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

export type Language = 'ja' | 'en'

export const LANGUAGES: readonly Language[] = ['ja', 'en']

/** 言語の選択肢の名前（それぞれの言語の名前で示し、訳さない）。 */
export const LANGUAGE_NAMES: Record<Language, string> = { ja: '日本語', en: 'English' }

export type Messages = Record<string, string>

export function isLanguage(value: unknown): value is Language {
  return value === 'ja' || value === 'en'
}
