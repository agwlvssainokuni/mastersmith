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

import { describe, expect, it } from 'vitest'
import { decideRoute, type RouteSpec } from './routing/decideRoute'
import { format } from './i18n/format'
import { missingKeys } from './i18n/registry'
import {
  currentAdminItem,
  currentBusinessId,
  isAdminTimePath,
  nodeIcon,
  nodeLabel,
  prune,
  tablesPath,
  type NavNode,
} from './shell/navigation'
import { DISPLAY_SETTINGS_KEY, loadStored, saveStored } from './display/displaySettings'
import { formatMinute } from './time/DisplayTimeZone'

const routes: RouteSpec[] = [
  { pattern: '/login', access: 'public', placement: 'standalone' },
  { pattern: '/', access: 'auth', placement: 'shell' },
  { pattern: '/admin/users', access: 'admin', placement: 'shell' },
  { pattern: '/admin/roles/:roleId', access: 'admin', placement: 'shell' },
]

describe('decideRoute', () => {
  it('振り分ける（UI-023）', () => {
    expect(decideRoute(routes, '/', false, false)).toEqual({ kind: 'redirect', to: '/login' })
    expect(decideRoute(routes, '/no-such', false, false)).toEqual({
      kind: 'redirect',
      to: '/login',
    })
    expect(decideRoute(routes, '/no-such', true, false).kind).toBe('notFound')
    expect(decideRoute(routes, '/admin/users', true, false).kind).toBe('forbidden')
    expect(decideRoute(routes, '/Admin/Users/', true, true).kind).toBe('page')
    expect(decideRoute(routes, '/admin/roles/1/x', true, true).kind).toBe('notFound')
    expect(decideRoute(routes, '/login', true, false).kind).toBe('page')
  })

  it('未ログインで管理の道を開けばログインへ、型の道は値を渡し、権限なしは道を返す（UI-023）', () => {
    expect(decideRoute(routes, '/admin/users', false, false)).toEqual({
      kind: 'redirect',
      to: '/login',
    })
    expect(decideRoute(routes, '/login', false, false)).toEqual({
      kind: 'page',
      route: routes[0],
      params: {},
    })
    expect(decideRoute(routes, '/admin/roles/12', true, true)).toEqual({
      kind: 'page',
      route: routes[3],
      params: { roleId: '12' },
    })
    expect(decideRoute(routes, '/admin/roles/12', true, false)).toEqual({
      kind: 'forbidden',
      route: routes[3],
    })
  })
})

describe('i18n', () => {
  it('値を文字として差し込む', () => {
    expect(format('{{name}}を開く', { name: '<b>x</b>' })).toBe('<b>x</b>を開く')
    // 値に無い名前は残し、値を渡さなければそのまま
    expect(format('{{a}}と{{x}}', { a: 1 })).toBe('1と{{x}}')
    expect(format('{{a}}を開く')).toBe('{{a}}を開く')
  })
  it('日本語と英語の鍵がそろう', () => {
    expect(missingKeys()).toEqual([])
  })
})

const node = (id: string, extra: Partial<NavNode> = {}): NavNode => ({
  id,
  label: { ja: null, en: null },
  icon: null,
  table: null,
  tableKind: null,
  navigable: false,
  items: [],
  ...extra,
})

describe('navigation', () => {
  it('名前・アイコン・今の項目を決める', () => {
    const leaf = node('0.0', {
      table: { schemaName: 's', tableName: 't' },
      navigable: true,
      tableKind: 'TABLE',
    })
    expect(nodeLabel(leaf, 'ja', '（名前なし）')).toBe('t')
    expect(nodeLabel(node('x', { label: { ja: ' ', en: 'E' } }), 'ja', '-')).toBe('E')
    expect(nodeIcon(leaf)).toBe('table')
    expect(nodeLabel(node('x'), 'en', '(untitled)')).toBe('(untitled)')
    expect(nodeIcon(node('g', { icon: 'Home' }))).toBe('folder')
    expect(nodeIcon(node('g', { icon: 'home', tableKind: 'TABLE' }))).toBe('home')
    // 仕様の順: 移れないまとまりでも tableKind が先（UI-102）
    expect(nodeIcon(node('g', { tableKind: 'TABLE' }))).toBe('table')
    expect(nodeIcon(node('g', { tableKind: 'VIEW' }))).toBe('view')
    expect(nodeIcon(node('g', { icon: 'list', tableKind: 'VIEW' }))).toBe('view')
    expect(
      nodeIcon(node('l', { table: { schemaName: 's', tableName: 't' }, navigable: true })),
    ).toBe('list')
    expect(isAdminTimePath('/admin/users/')).toBe(true)
    expect(isAdminTimePath('/admin/dsl')).toBe(true)
    expect(isAdminTimePath('/admin/roles')).toBe(false)
    expect(isAdminTimePath('/admin/users/x')).toBe(false)
    const tree = prune([node('0', { items: [leaf, node('0.1')] }), node('1')])
    expect(tree).toHaveLength(1)
    expect(tree[0].items).toHaveLength(1)
    expect(currentBusinessId(tree, 's', 't', '9')).toBe('0.0')
    const twice = [
      leaf,
      node('1.0', { table: { schemaName: 's', tableName: 't' }, navigable: true }),
    ]
    expect(currentBusinessId(twice, 's', 't', '1.0')).toBe('1.0')
    expect(currentBusinessId(twice, 's', 't', null)).toBe('0.0')
    expect(currentBusinessId(twice, null, 't', '1.0')).toBeNull()
    expect(currentBusinessId(twice, 's', 'u', null)).toBeNull()
    expect(tablesPath('row', 'a&b', 'c', '0.1')).toBe('/tables/row?schema=a%26b&table=c&item=0.1')
    expect(currentAdminItem('/admin/roles/3/assignments')?.id).toBe('roles')
    expect(currentAdminItem('/admin/rolesx')).toBeNull()
  })
})

describe('displaySettings', () => {
  it('渡した軸だけを書き換える', () => {
    localStorage.setItem(DISPLAY_SETTINGS_KEY, '{"language":"en","theme":"dark","fontSize":"lg"}')
    saveStored({ language: 'ja' })
    expect(loadStored()).toEqual({ language: 'ja', theme: 'dark', fontSize: 'lg' })
    localStorage.setItem(DISPLAY_SETTINGS_KEY, '{broken')
    expect(loadStored()).toEqual({})
    // 許されない値の軸は除く
    localStorage.setItem(DISPLAY_SETTINGS_KEY, '{"language":"fr","theme":"blue","fontSize":"md"}')
    expect(loadStored()).toEqual({ fontSize: 'md' })
  })
})

describe('time', () => {
  it('分までの文字にする', () => {
    expect(formatMinute('2026-03-31T15:00:00Z', 'Asia/Tokyo')).toBe('2026-04-01 00:00 +09:00')
    expect(formatMinute('2028-02-28T18:15:00Z', 'Asia/Kathmandu')).toBe('2028-02-29 00:00 +05:45')
    expect(formatMinute('2026-01-01T00:00:00Z', 'America/St_Johns')).toBe('2025-12-31 20:30 -03:30')
  })
})
