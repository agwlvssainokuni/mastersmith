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

import type { IconName } from 'make-you-chic-ui'
import type { Language } from '../i18n/types'

export interface NavNode {
  id: string
  label: { ja?: string | null; en?: string | null }
  icon: string | null
  table: { schemaName: string; tableName: string } | null
  tableKind: 'TABLE' | 'VIEW' | null
  navigable: boolean
  items: NavNode[]
}

export interface Navigation {
  items: NavNode[]
  emptyReason: string | null
}

export const ALLOWED_ICONS: readonly IconName[] = [
  'menu',
  'chevron-down',
  'chevron-up',
  'close',
  'check',
  'bell',
  'user',
  'search',
  'edit',
  'trash',
  'download',
  'settings',
  'home',
  'list',
  'info',
  'success',
  'warning',
  'danger',
  'mail',
  'users',
  'shield',
  'table',
  'view',
  'folder',
] as IconName[]

/** 名前の決め方（UI-102）。空白だけの値を飛ばす。 */
export function nodeLabel(node: NavNode, language: Language, untitled: string): string {
  const other: Language = language === 'ja' ? 'en' : 'ja'
  for (const candidate of [node.label?.[language], node.label?.[other], node.table?.tableName]) {
    if (candidate && candidate.trim() !== '') return candidate
  }
  return untitled
}

/** アイコンの決め方（UI-102・UI-106）。 */
export function nodeIcon(node: NavNode): IconName {
  const icon = node.icon as IconName | null
  if (icon && (ALLOWED_ICONS as readonly string[]).includes(icon) && icon !== 'list') return icon
  // 仕様の順のとおり、移れるかどうかより先に tableKind を見る
  if (node.tableKind === 'TABLE') return 'table'
  if (node.tableKind === 'VIEW') return 'view'
  if (!node.navigable || !node.table) return 'folder'
  return 'list'
}

/** 業務データの道を作る1か所の関数（UI-021）。 */
export function tablesPath(
  kind: '' | 'row' | 'new' | 'edit',
  schema: string,
  table: string,
  item?: string | null,
) {
  const params = new URLSearchParams()
  params.set('schema', schema)
  params.set('table', table)
  if (item) params.set('item', item)
  return `/tables${kind ? '/' + kind : ''}?${params.toString()}`
}

export function nodePath(node: NavNode): string | null {
  return node.navigable && node.table
    ? tablesPath('', node.table.schemaName, node.table.tableName, node.id)
    : null
}

/** 移れないまとまりは子を深さ優先でたどった最初の移れる項目の道（UI-182）。 */
export function firstPath(node: NavNode): string | null {
  const own = nodePath(node)
  if (own) return own
  for (const child of node.items ?? []) {
    const p = firstPath(child)
    if (p) return p
  }
  return null
}

/** 子も道も無い項目を除く。 */
export function prune(nodes: NavNode[]): NavNode[] {
  const result: NavNode[] = []
  for (const node of nodes) {
    const items = prune(node.items ?? [])
    if (items.length > 0 || nodePath(node)) result.push({ ...node, items })
  }
  return result
}

/** 業務データの道に合う今の項目の id（UI-105）。 */
export function currentBusinessId(
  nodes: NavNode[],
  schema: string | null,
  table: string | null,
  item: string | null,
): string | null {
  if (!schema || !table) return null
  let first: string | null = null
  let exact: string | null = null
  const walk = (list: NavNode[]) => {
    for (const node of list) {
      if (node.navigable && node.table?.schemaName === schema && node.table?.tableName === table) {
        if (first === null) first = node.id
        if (item !== null && node.id === item && exact === null) exact = node.id
      }
      walk(node.items ?? [])
    }
  }
  walk(nodes)
  return exact ?? first
}

/** id の祖先の id の並び。 */
export function ancestorsOf(nodes: NavNode[], id: string): string[] | null {
  for (const node of nodes) {
    if (node.id === id) return []
    const found = ancestorsOf(node.items ?? [], id)
    if (found) return [node.id, ...found]
  }
  return null
}

export function allIds(nodes: NavNode[], out: Set<string> = new Set()): Set<string> {
  for (const node of nodes) {
    out.add(node.id)
    allIds(node.items ?? [], out)
  }
  return out
}

export const EXPANDED_KEY = 'mastersmith.nav.expanded'

export function loadExpanded(): Set<string> {
  try {
    const raw = window.sessionStorage.getItem(EXPANDED_KEY)
    const parsed: unknown = raw ? JSON.parse(raw) : []
    return new Set(
      Array.isArray(parsed) ? parsed.filter((v): v is string => typeof v === 'string') : [],
    )
  } catch {
    return new Set()
  }
}

export function saveExpanded(ids: Set<string>) {
  try {
    if (ids.size === 0) window.sessionStorage.removeItem(EXPANDED_KEY)
    else window.sessionStorage.setItem(EXPANDED_KEY, JSON.stringify([...ids]))
  } catch {
    // 無視する
  }
}

export function clearExpanded() {
  try {
    window.sessionStorage.removeItem(EXPANDED_KEY)
  } catch {
    // 無視する
  }
}

/**
 * 管理の区画の項目（UI-104）。
 * showsTimes は時刻を表示する管理の画面の印（表示のタイムゾーンの読み込みの失敗の帯を出す。UI-082）。
 */
export const ADMIN_ITEMS: {
  id: string
  labelKey: string
  icon: IconName
  path: string
  showsTimes?: boolean
}[] = [
  { id: 'dsl', labelKey: 'nav.admin.dsl', icon: 'edit', path: '/admin/dsl', showsTimes: true },
  {
    id: 'invitations',
    labelKey: 'nav.admin.invitations',
    icon: 'mail',
    path: '/admin/invitations',
    showsTimes: true,
  },
  {
    id: 'users',
    labelKey: 'nav.admin.users',
    icon: 'user',
    path: '/admin/users',
    showsTimes: true,
  },
  { id: 'roles', labelKey: 'nav.admin.roles', icon: 'shield', path: '/admin/roles' },
  { id: 'groups', labelKey: 'nav.admin.groups', icon: 'users', path: '/admin/groups' },
  {
    id: 'roleTransfer',
    labelKey: 'nav.admin.roleTransfer',
    icon: 'download',
    path: '/admin/role-transfer',
  },
]

/** 道の区切りでの前方一致で最も長い管理の項目。 */
export function currentAdminItem(pathname: string) {
  const lower = pathname.toLowerCase().replace(/\/+$/, '')
  let best: (typeof ADMIN_ITEMS)[number] | null = null
  for (const item of ADMIN_ITEMS) {
    if (lower === item.path || lower.startsWith(item.path + '/')) {
      if (!best || item.path.length > best.path.length) best = item
    }
  }
  return best
}

/** 時刻を表示する管理の画面の道か（道の完全な一致。UI-082）。 */
export function isAdminTimePath(pathname: string): boolean {
  const lower = pathname.toLowerCase().replace(/\/+$/, '')
  return ADMIN_ITEMS.some((item) => item.showsTimes && item.path === lower)
}
