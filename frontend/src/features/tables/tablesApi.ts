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

import { api, type ApiResult } from '../../shared/api/apiClient'

export type ValueType =
  | 'STRING'
  | 'INTEGER'
  | 'BIG_INTEGER'
  | 'DECIMAL'
  | 'BOOLEAN'
  | 'DATE'
  | 'DATETIME'
  | 'DATETIME_TZ'
  | 'TIME'
  | 'TIME_TZ'
  | 'BINARY'
  | 'OTHER'

export interface Label {
  ja: string | null
  en: string | null
}

export interface Choice {
  value: string
  label: Label
}

export interface PickerField {
  column: string
  displayName: Label
  operator?: 'EQUALS' | 'CONTAINS'
  valueType: ValueType
}

export interface ReferenceInfo {
  kind: 'REFERENCE' | 'LOOKUP'
  status: 'AVAILABLE' | 'NO_PERMISSION' | 'TOO_MANY'
  options?: { value: string; label: string | null }[]
  picker?: { searchFields: PickerField[]; listColumns: PickerField[] }
  labelValueType?: ValueType
}

export interface ColumnDef {
  column: string
  displayName: Label
  valueType: ValueType
  listFormat: string | null
  width: number | null
  editableOnCreate: boolean
  editableOnUpdate: boolean
  masked: boolean
  formPart: string | null
  required: boolean
  nullable: boolean
  minLength: number | null
  maxLength: number | null
  precision: number | null
  scale: number | null
  min: string | null
  max: string | null
  choices: Choice[]
  hasPattern: boolean
  reference: ReferenceInfo | null
}

export interface SearchFieldDef {
  column: string
  displayName: Label
  operator: 'EQUALS' | 'CONTAINS' | 'RANGE' | 'CHOICE'
  valueType: ValueType
  defaultValue: string | null
  collapsed: boolean
  options: Choice[]
}

export interface DefinitionId {
  dslHash: string
  workRoleId: number | null
}

export interface Definition {
  definitionId: DefinitionId
  definitionChanged: boolean
  schema: string
  table: string
  displayName: Label
  view: boolean
  hasPrimaryKey: boolean
  primaryKeyColumns: string[]
  operations: string[]
  restrictionReason: string | null
  writeConfigured: boolean
  rowLabelColumns: string[]
  listColumns: ColumnDef[]
  detailColumns: ColumnDef[]
  searchFields: SearchFieldDef[]
  sortableColumns: string[]
  defaultSort: { column: string; direction: 'ASC' | 'DESC' }[]
}

export type Key = Record<string, string | null>

export interface Row {
  key: Key | null
  values: Record<string, string | null>
  truncatedColumns: string[]
}

export interface SearchResult {
  definitionId: DefinitionId
  definitionChanged: boolean
  items: Row[]
  page: number
  size: number
  total: number
}

export interface DetailResult extends Row {
  definitionId: DefinitionId
  definitionChanged: boolean
}

const READ_LIMIT = 65_536
const WRITE_LIMIT = 4_194_304

/** 本文の大きさを送る前に測り、上限を超えたら 413 と同じ扱いにする（UI-402）。 */
export async function call<T>(
  method: string,
  path: string,
  body: unknown,
  write = false,
): Promise<ApiResult<T>> {
  const text = JSON.stringify(body)
  const size = new TextEncoder().encode(text).length
  if (size > (write ? WRITE_LIMIT : READ_LIMIT)) {
    return { ok: false, status: 413, problem: { code: 'PAYLOAD_TOO_LARGE' }, networkError: false }
  }
  return api<T>(method, path, text, { 'Content-Type': 'application/json' })
}

export function labelText(
  label: Label | null | undefined,
  language: 'ja' | 'en',
  fallback: string,
): string {
  const other = language === 'ja' ? 'en' : 'ja'
  for (const v of [label?.[language], label?.[other]]) {
    if (v && v.trim() !== '') return v
  }
  return fallback
}
