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

import { Button, Dropdown, useToast, type MenuItem } from 'make-you-chic-ui'
import { useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { api } from '../../shared/api/apiClient'
import { useI18n } from '../i18n/I18nContext'
import { useUnsavedGuard } from '../unsaved/UnsavedGuard'
import { useShell } from './ShellContext'

/** 切り替えの拒否（UI-123）。ほかの失敗とは読み直しの範囲が違う。 */
const REJECTIONS = new Set(['ROLE_NOT_ASSIGNED', 'ROLE_BUSY', 'VALIDATION_FAILED'])

/** 業務データの作成・更新の画面か（UI-124 の確かめはこの画面だけ）。 */
function isBusinessForm(pathname: string): boolean {
  const lower = pathname.toLowerCase().replace(/\/+$/, '')
  return lower === '/tables/new' || lower === '/tables/edit'
}

/** 作業ロールの切り替え（UI-120〜UI-124）。 */
export function WorkRoleSwitcher() {
  const { t } = useI18n()
  const { workRole, afterWorkRoleChange } = useShell()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const guard = useUnsavedGuard()
  const [busy, setBusy] = useState(false)
  const wrapper = useRef<HTMLDivElement>(null)

  if (workRole.status === 'loading' && !workRole.data) return <span>{t('workRole.loading')}</span>
  if (workRole.status === 'failed' && !workRole.data)
    return <span>{t('workRole.loadFailedShort')}</span>
  const data = workRole.data!
  const currentName = data.current?.name ?? t('workRole.noneName')
  const focusTrigger = () => wrapper.current?.querySelector('button')?.focus()

  const choose = async (roleId: number, name: string) => {
    if (busy || data.current?.roleId === roleId) return
    // 切り替えの前の確かめは業務データの作成・更新の画面だけ（UI-124）。
    // ほかの画面（ロールの権限の編集など）は切り替えで道が変わらないため、変更の印をそのまま残す
    if (isBusinessForm(location.pathname)) {
      if (!(await guard.confirmLeave())) return
      guard.setDirty(false)
    }
    setBusy(true)
    const r = await api('PUT', '/api/me/work-role', { roleId })
    setBusy(false)
    if (r.ok) {
      toast.show({ message: t('workRole.switched', { name }), variant: 'success' })
      afterWorkRoleChange('switched')
    } else {
      toast.show({ message: t('workRole.failed'), variant: 'warning' })
      // 拒否は結び付く画面も読み直す。ほかの失敗は作業ロールだけを読み直す（UI-123）
      const rejected = !r.networkError && REJECTIONS.has(r.problem.code ?? '')
      afterWorkRoleChange(rejected ? 'rejected' : 'failed')
    }
    window.setTimeout(focusTrigger, 0)
  }

  const items: MenuItem[] = []
  if (data.roles.length >= 2) {
    for (const role of data.roles) {
      items.push({
        label:
          role.roleId === data.current?.roleId
            ? t('workRole.inUse', { name: role.name })
            : role.name,
        onClick: () => void choose(role.roleId, role.name),
      })
    }
  } else if (data.roles.length === 1) {
    items.push({
      label: t('workRole.nothingToSwitch'),
      description: t('workRole.onlyOne', { name: data.roles[0].name }),
      disabled: true,
    })
  } else {
    items.push({
      label: t('workRole.noRole'),
      description: t('workRole.noRoleDescription'),
      disabled: true,
    })
  }
  items.push({
    label: t('workRole.viewPermissions'),
    href: '/me/permissions',
    onClick: (e) => {
      if ('button' in e && (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey))
        return
      e.preventDefault()
      navigate('/me/permissions')
    },
  })
  const label = t('workRole.trigger', { name: currentName })
  return (
    <div ref={wrapper} className="ms-workrole">
      {busy ? (
        <Button variant="ghost" size="sm" aria-disabled="true" aria-busy="true" aria-label={label}>
          {label}▼
        </Button>
      ) : (
        <Dropdown
          placement="bottom-end"
          items={items}
          trigger={
            <Button variant="ghost" size="sm" aria-label={label}>
              {label}▼
            </Button>
          }
        />
      )}
    </div>
  )
}
