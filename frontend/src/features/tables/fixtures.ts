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

import type { ColumnDef, Definition } from './tablesApi'

export function column(name: string, extra: Partial<ColumnDef> = {}): ColumnDef {
  return {
    column: name,
    displayName: { ja: name.toUpperCase(), en: name },
    valueType: 'STRING',
    listFormat: null,
    width: null,
    editableOnCreate: true,
    editableOnUpdate: true,
    masked: false,
    formPart: 'text',
    required: false,
    nullable: true,
    minLength: null,
    maxLength: 20,
    precision: null,
    scale: null,
    min: null,
    max: null,
    choices: [],
    hasPattern: false,
    reference: null,
    ...extra,
  }
}

export const columns: ColumnDef[] = [
  column('id', {
    valueType: 'INTEGER',
    formPart: 'number',
    editableOnUpdate: false,
    required: true,
    nullable: false,
    maxLength: null,
    min: '1',
    max: '1000',
  }),
  column('name', { required: true, nullable: false, minLength: 2 }),
  column('price', {
    valueType: 'DECIMAL',
    formPart: 'number',
    precision: 7,
    scale: 2,
    maxLength: null,
    listFormat: 'NUMBER_GROUPED',
  }),
  column('at', { valueType: 'DATETIME_TZ', formPart: 'datetime', maxLength: null }),
  column('flag', {
    valueType: 'BOOLEAN',
    formPart: 'checkbox',
    maxLength: null,
    listFormat: 'BOOLEAN_YES_NO',
  }),
  column('kind', {
    formPart: 'select',
    choices: [
      { value: 'A', label: { ja: 'エー', en: 'A' } },
      { value: 'B', label: { ja: 'ビー', en: 'B' } },
    ],
  }),
  column('memo', { formPart: 'textarea', maxLength: 100 }),
  column('secret', { formPart: 'password', masked: true }),
  column('day', { valueType: 'DATE', formPart: 'date', maxLength: null }),
  column('cat', {
    formPart: 'select',
    reference: {
      kind: 'REFERENCE',
      status: 'AVAILABLE',
      options: [{ value: 'C1', label: '分類1' }],
      labelValueType: 'STRING',
    },
  }),
  column('owner', {
    valueType: 'INTEGER',
    formPart: 'lookup',
    maxLength: null,
    reference: {
      kind: 'LOOKUP',
      status: 'AVAILABLE',
      picker: {
        searchFields: [
          {
            column: 'name',
            displayName: { ja: '名前', en: 'Name' },
            operator: 'CONTAINS',
            valueType: 'STRING',
          },
          {
            column: 'id',
            displayName: { ja: '番号', en: 'ID' },
            operator: 'EQUALS',
            valueType: 'INTEGER',
          },
        ],
        listColumns: [
          { column: 'name', displayName: { ja: '名前', en: 'Name' }, valueType: 'STRING' },
        ],
      },
      labelValueType: 'STRING',
    },
  }),
  column('locked', { reference: { kind: 'REFERENCE', status: 'NO_PERMISSION' } }),
]

export const definition: Definition = {
  definitionId: { dslHash: 'h'.repeat(64), workRoleId: 1 },
  definitionChanged: false,
  schema: 's',
  table: 'items',
  displayName: { ja: '品目', en: 'Items' },
  view: false,
  hasPrimaryKey: true,
  primaryKeyColumns: ['id'],
  operations: ['LIST', 'DETAIL', 'CREATE', 'UPDATE', 'DELETE'],
  restrictionReason: null,
  writeConfigured: true,
  rowLabelColumns: ['id'],
  listColumns: columns.slice(0, 6),
  detailColumns: columns,
  searchFields: [
    {
      column: 'id',
      displayName: { ja: 'ID', en: 'id' },
      operator: 'RANGE',
      valueType: 'INTEGER',
      defaultValue: null,
      collapsed: false,
      options: [],
    },
    {
      column: 'name',
      displayName: { ja: 'NAME', en: 'name' },
      operator: 'CONTAINS',
      valueType: 'STRING',
      defaultValue: null,
      collapsed: false,
      options: [],
    },
    {
      column: 'kind',
      displayName: { ja: 'KIND', en: 'kind' },
      operator: 'CHOICE',
      valueType: 'STRING',
      defaultValue: 'A',
      collapsed: true,
      options: [{ value: 'A', label: { ja: 'エー', en: 'A' } }],
    },
    {
      column: 'flag',
      displayName: { ja: 'FLAG', en: 'flag' },
      operator: 'CHOICE',
      valueType: 'BOOLEAN',
      defaultValue: null,
      collapsed: false,
      options: [{ value: 'true', label: { ja: 'はい', en: 'Yes' } }],
    },
    {
      column: 'at',
      displayName: { ja: 'AT', en: 'at' },
      operator: 'RANGE',
      valueType: 'DATETIME_TZ',
      defaultValue: null,
      collapsed: false,
      options: [],
    },
  ],
  sortableColumns: ['id', 'name'],
  defaultSort: [],
}

export const row = (id: number) => ({
  key: { id: String(id) },
  values: {
    id: String(id),
    name: `名前${id}`,
    price: '1234.50',
    at: '2026-03-31T15:00:00+00:00',
    flag: 'true',
    kind: 'A',
  },
  truncatedColumns: id === 1 ? ['name'] : [],
})

export const detail = {
  definitionId: definition.definitionId,
  definitionChanged: false,
  key: { id: '1' },
  values: {
    id: '1',
    name: '名前1',
    price: '1234.50',
    at: '2026-03-31T15:00:00+00:00',
    flag: 'true',
    kind: 'A',
    memo: null,
    day: '2026-01-02',
    cat: 'C1',
    owner: '7',
    locked: 'X',
  },
  truncatedColumns: ['memo'],
}
