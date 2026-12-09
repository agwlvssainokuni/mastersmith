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

import { authMessages } from '../../features/auth/messages'
import { invitationMessages } from '../../features/invitation/messages'
import { dslMessages } from '../../features/dsl/messages'
import { myPermissionsMessages } from '../../features/mypermissions/messages'
import { preferencesMessages } from '../../features/preferences/messages'
import { registrationMessages } from '../../features/registration/messages'
import { roleAdminMessages } from '../../features/roleadmin/messages'
import { roleTransferMessages } from '../../features/roletransfer/messages'
import { tablesMessages } from '../../features/tables/messages'
import { userAdminMessages } from '../../features/useradmin/messages'
import { en } from './messages/en'
import { ja } from './messages/ja'
import type { Language, Messages } from './types'

/** 骨組みと機能の文言を言語ごとにまとめる。 */
const sources: { ja: Messages; en: Messages }[] = [
  { ja, en },
  authMessages,
  registrationMessages,
  preferencesMessages,
  myPermissionsMessages,
  tablesMessages,
  userAdminMessages,
  invitationMessages,
  roleAdminMessages,
  roleTransferMessages,
  dslMessages,
]

export function registerMessages(source: { ja: Messages; en: Messages }) {
  sources.push(source)
  Object.assign(allMessages.ja, source.ja)
  Object.assign(allMessages.en, source.en)
}

export const allMessages: Record<Language, Messages> = {
  ja: Object.assign({}, ...sources.map((s) => s.ja)),
  en: Object.assign({}, ...sources.map((s) => s.en)),
}

/** 日本語と英語の鍵がそろっていないものを返す（起動の検査とテストで使う）。 */
export function missingKeys(): string[] {
  const missing: string[] = []
  for (const key of Object.keys(allMessages.ja)) {
    if (!(key in allMessages.en)) missing.push(`en:${key}`)
  }
  for (const key of Object.keys(allMessages.en)) {
    if (!(key in allMessages.ja)) missing.push(`ja:${key}`)
  }
  return missing
}
