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

import {
  Alert,
  AppShell,
  useAppShell,
  getInitials,
  type MenuItem,
  type SidebarNavItem,
  type SidebarNavSection,
} from 'make-you-chic-ui'
import { useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { subscribe } from '../../shared/api/apiClient'
import { AppIcon } from '../../shared/ui/AppIcon'
import { isPlainClick } from '../../shared/ui/AppLink'
import { useI18n } from '../i18n/I18nContext'
import { AdminForbidden } from '../pages/AdminForbidden'
import { useAppState } from '../session/AppStateContext'
import { markLogoutIntent } from '../session/logoutIntent'
import { useDisplayTimeZone } from '../time/DisplayTimeZone'
import {
  ADMIN_ITEMS,
  allIds,
  ancestorsOf,
  currentAdminItem,
  currentBusinessId,
  isAdminTimePath,
  loadExpanded,
  nodeIcon,
  nodeLabel,
  nodePath,
  prune,
  saveExpanded,
  type NavNode,
} from './navigation'
import { useShell } from './ShellContext'
import { WorkRoleSwitcher } from './WorkRoleSwitcher'

/** 幅が狭くなったら（最初から狭いときも）サイドバーを畳む。開くのは利用者が選べる（UI-901 の横のはみ出しを避ける）。 */
function CollapseWhenNarrow({ narrow }: { narrow: boolean }) {
  const { setCollapsed } = useAppShell()
  useEffect(() => {
    if (narrow) setCollapsed(true)
  }, [narrow, setCollapsed])
  return null
}

function useNarrow(): boolean {
  const query = '(max-width: 767.98px)'
  const [narrow, setNarrow] = useState(() => {
    try {
      return window.matchMedia(query).matches
    } catch {
      return false
    }
  })
  useEffect(() => {
    let media: MediaQueryList
    try {
      media = window.matchMedia(query)
    } catch {
      return
    }
    const listener = (e: MediaQueryListEvent) => setNarrow(e.matches)
    media.addEventListener?.('change', listener)
    return () => media.removeEventListener?.('change', listener)
  }, [])
  return narrow
}

/**
 * 表示のタイムゾーンを読み込めなかったときの帯（UI-082）。管理の画面の上に1か所だけ出す。
 * 業務データの画面は画面の中に同じ帯を持つ（UI-410）ため、ここでは出さない。
 */
function AdminZoneBanner() {
  const { t } = useI18n()
  const { state, reload } = useDisplayTimeZone()
  if (state.status !== 'failed') return null
  return (
    <div style={{ marginBottom: '1rem' }}>
      <Alert variant="warning" action={{ label: t('displayTime.reload'), onClick: reload }}>
        {t('displayTime.loadFailed')}
      </Alert>
    </div>
  )
}

/** アプリシェル（UI-010・UI-011）。 */
export function AppLayout({ children }: { children: ReactNode }) {
  const { t, language } = useI18n()
  const { auth } = useAppState()
  const { navigation } = useShell()
  const location = useLocation()
  const navigate = useNavigate()
  const narrow = useNarrow()
  const [expanded, setExpanded] = useState<Set<string>>(loadExpanded)
  const [forbiddenPath, setForbiddenPath] = useState<string | null>(null)
  const pathRef = useRef(location.pathname)
  pathRef.current = location.pathname

  useEffect(
    () =>
      subscribe({
        onAdminForbidden: (pathname) => pathname === pathRef.current && setForbiddenPath(pathname),
      }),
    [],
  )
  useEffect(
    () => setForbiddenPath((prev) => (prev === location.pathname ? prev : null)),
    [location.pathname],
  )

  const go = (path: string) => (e: React.MouseEvent) => {
    if (!isPlainClick(e)) return
    e.preventDefault()
    navigate(path)
  }

  const params = new URLSearchParams(location.search)
  const lowerPath = location.pathname.toLowerCase().replace(/\/+$/, '') || '/'
  const businessRoute = ['/tables', '/tables/row', '/tables/new', '/tables/edit'].includes(
    lowerPath,
  )
  const tree = useMemo(() => prune(navigation.data?.items ?? []), [navigation.data])
  const currentBiz = businessRoute
    ? currentBusinessId(tree, params.get('schema'), params.get('table'), params.get('item'))
    : null
  const currentAdmin =
    lowerPath === '/' || businessRoute ? null : currentAdminItem(location.pathname)

  // 業務のメニューを読み終えたときだけ、無くなった biz: の id を捨てる（UI-109）
  useEffect(() => {
    if (navigation.status !== 'ready') return
    const ids = allIds(tree)
    setExpanded((prev) => {
      const next = new Set(
        [...prev].filter((id) => !id.startsWith('biz:') || ids.has(id.substring(4))),
      )
      return next.size === prev.size ? prev : next
    })
  }, [navigation.status, tree])
  // 今の項目の祖先の並びが変わったときだけ開く
  const ancestors = currentBiz ? (ancestorsOf(tree, currentBiz) ?? []).map((id) => 'biz:' + id) : []
  const ancestorsKey = ancestors.join('|')
  useEffect(() => {
    if (!ancestorsKey) return
    setExpanded((prev) => {
      const next = new Set(prev)
      ancestorsKey.split('|').forEach((id) => next.add(id))
      return next.size === prev.size ? prev : next
    })
  }, [ancestorsKey])
  useEffect(() => saveExpanded(expanded), [expanded])

  const toItem = (node: NavNode): SidebarNavItem => {
    const path = nodePath(node)
    return {
      id: 'biz:' + node.id,
      label: nodeLabel(node, language, t('nav.untitled')),
      icon: nodeIcon(node),
      href: path ?? undefined,
      onClick: path ? go(path) : undefined,
      current: node.id === currentBiz,
      children: node.items.length > 0 ? node.items.map(toItem) : undefined,
    }
  }
  const sections: SidebarNavSection[] = [
    {
      id: 'home',
      items: [
        {
          id: 'home',
          label: t('nav.home'),
          icon: 'home',
          href: '/',
          onClick: go('/'),
          current: lowerPath === '/',
        },
      ],
    },
  ]
  if (navigation.status === 'failed') {
    sections.push({
      id: 'business',
      heading: t('nav.business'),
      items: [{ id: 'biz-failed', label: t('nav.loadFailed') }],
    })
  } else if (tree.length > 0) {
    sections.push({ id: 'business', heading: t('nav.business'), items: tree.map(toItem) })
  }
  if (auth.status === 'loggedIn' && auth.user.admin) {
    sections.push({
      id: 'admin',
      heading: t('nav.admin'),
      items: ADMIN_ITEMS.map((item) => ({
        id: 'adm:' + item.id,
        label: t(item.labelKey),
        icon: item.icon,
        href: item.path,
        onClick: go(item.path),
        current: currentAdmin?.id === item.id,
      })),
    })
  }

  const name = auth.status === 'loggedIn' ? auth.user.displayName : ''
  const userMenuItems: MenuItem[] = [
    {
      label: t('topbar.myPermissions'),
      href: '/me/permissions',
      onClick: (e) => go('/me/permissions')(e as React.MouseEvent),
    },
    {
      label: t('topbar.preferences'),
      href: '/me/preferences',
      onClick: (e) => go('/me/preferences')(e as React.MouseEvent),
    },
    {
      label: t('topbar.password'),
      href: '/me/password',
      onClick: (e) => go('/me/password')(e as React.MouseEvent),
    },
    {
      label: t('topbar.logout'),
      href: '/logout',
      onClick: (e) => {
        e.preventDefault()
        markLogoutIntent()
        navigate('/logout')
      },
    },
  ]
  return (
    <AppShell
      logo={<AppIcon size={24} />}
      navSections={sections}
      navExpandedIds={expanded}
      onNavExpandedChange={setExpanded}
      navLabels={{
        navigationLabel: t('nav.mainMenu'),
        expandGroup: (label) => t('nav.expand', { label }),
        collapseGroup: (label) => t('nav.collapse', { label }),
        containsCurrent: (label) => t('nav.containsCurrent', { label }),
      }}
      user={{ name }}
      userMenuItems={userMenuItems}
      topbarEnd={narrow ? undefined : <WorkRoleSwitcher />}
      topbarLabels={{
        collapseSidebar: t('topbar.collapseSidebar'),
        expandSidebar: t('topbar.expandSidebar'),
        userMenu: (n) => {
          const initials = getInitials(n)
          return initials
            ? t('topbar.userMenu', { initials, name: n })
            : t('topbar.userMenuNoInitials', { name: n })
        },
      }}
    >
      <CollapseWhenNarrow narrow={narrow} />
      {narrow && (
        <div className="ms-workrole-narrow">
          <WorkRoleSwitcher />
        </div>
      )}
      {forbiddenPath === location.pathname ? (
        <AdminForbidden pathname={location.pathname} />
      ) : (
        <>
          {auth.status === 'loggedIn' && auth.user.admin && isAdminTimePath(location.pathname) && (
            <AdminZoneBanner />
          )}
          {children}
        </>
      )}
    </AppShell>
  )
}
