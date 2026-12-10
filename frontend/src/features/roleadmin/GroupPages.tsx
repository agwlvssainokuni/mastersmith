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

import { Alert, Button } from 'make-you-chic-ui'
import { useEffect, useState } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { NoticeBar, useSlow, type Notice } from '../../shared/admin/adminParts'
import { api, shellHandles } from '../../shared/api/apiClient'
import { AppLink } from '../../shared/ui/AppLink'
import { CandidateDialog, EntityListPage, NameDialog, failureText } from './entityParts'

const isCount = (v: unknown): v is number => typeof v === 'number' && Number.isInteger(v)

/** グループの一覧（UI-610・UI-611）。 */
export function GroupListPage() {
  const { t } = useI18n()
  return (
    <EntityListPage
      kind="group"
      prefix="groupadmin"
      basePath="/admin/groups"
      apiPath="/api/admin/groups"
      columns={['name', 'members', 'roles']}
      toRow={(i) => ({
        id: Number(i.groupId),
        name: String(i.name),
        cells: [t('groupadmin.people', { n: Number(i.memberCount) }), String(i.assignedRoleCount)],
      })}
      inUseText={(name, p) =>
        isCount(p.members) && isCount(p.assignedRoles)
          ? t('groupadmin.inUse', { name, members: p.members, roles: p.assignedRoles })
          : t('groupadmin.inUseUnknown', { name })
      }
    />
  )
}

/** ロールの一覧（UI-650）。 */
export function RoleListPage() {
  const { t } = useI18n()
  return (
    <EntityListPage
      kind="role"
      prefix="roleadmin"
      basePath="/admin/roles"
      apiPath="/api/admin/roles"
      columns={['name', 'users', 'groups']}
      toRow={(i) => ({
        id: Number(i.roleId),
        name: String(i.name),
        cells: [t('groupadmin.people', { n: Number(i.userCount) }), String(i.groupCount)],
      })}
      inUseText={(name, p) =>
        isCount(p.assignedUsers) && isCount(p.assignedGroups)
          ? t('roleadmin.inUse', { name, users: p.assignedUsers, groups: p.assignedGroups })
          : t('roleadmin.inUseUnknown', { name })
      }
      inUseLink={(id) => `/admin/roles/${encodeURIComponent(id)}/assignments`}
    />
  )
}

interface GroupDetail {
  groupId: number
  name: string
  members: { userId: number; displayName: string; email: string; suspended: boolean }[]
}

export function positiveId(raw: string | undefined): number | null {
  return raw && /^[1-9]\d{0,17}$/.test(raw) ? Number(raw) : null
}

/** グループの詳細（UI-612・UI-613）。 */
export function GroupDetailPage({ params }: { params: Record<string, string | undefined> }) {
  const { t } = useI18n()
  const id = positiveId(params.groupId)
  const [group, setGroup] = useState<
    | { status: 'loading' }
    | { status: 'notFound' }
    | { status: 'failed' }
    | { status: 'ready'; data: GroupDetail }
  >({ status: 'loading' })
  const [roles, setRoles] = useState<{ roleId: number; name: string }[] | null | 'failed'>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [counter, setCounter] = useState(0)
  const [renaming, setRenaming] = useState(false)
  const [adding, setAdding] = useState(false)
  // 外している最中のメンバー（UI-048。最中の2回目の押下は捨てる）
  const [removing, setRemoving] = useState<number | null>(null)
  const slow = useSlow(removing !== null)
  const reload = () => setCounter((n) => n + 1)

  useEffect(() => {
    if (id === null) return
    void api<GroupDetail>('GET', `/api/admin/groups/${id}`).then((r) => {
      if (r.ok) setGroup({ status: 'ready', data: r.data })
      else if (r.problem.code === 'GROUP_NOT_FOUND' || r.status === 404)
        setGroup({ status: 'notFound' })
      else if (!shellHandles(r.status, r.problem.code)) setGroup({ status: 'failed' })
    })
    void api<{ roleId: number; name: string }[]>('GET', `/api/admin/groups/${id}/roles`).then((r) =>
      setRoles(r.ok ? r.data : 'failed'),
    )
  }, [id, counter])

  if (id === null || group.status === 'notFound') {
    return (
      <section className="ms-page">
        <h1>{t('entity.notFound', { kind: t('kind.group') })}</h1>
        <p>
          <AppLink href="/admin/groups">{t('groupadmin.back')}</AppLink>
        </p>
      </section>
    )
  }
  if (group.status === 'loading')
    return (
      <section className="ms-page">
        <p role="status">{t('groupadmin.loading')}</p>
      </section>
    )
  if (group.status === 'failed') {
    return (
      <section className="ms-page">
        <div role="alert">
          <Alert variant="danger" action={{ label: t('entity.retry'), onClick: reload }}>
            {t('groupadmin.failed')}
          </Alert>
        </div>
      </section>
    )
  }
  const g = group.data
  const removeMember = async (m: GroupDetail['members'][number]) => {
    if (removing !== null) return
    setRemoving(m.userId)
    const r = await api('DELETE', `/api/admin/groups/${id}/members/${encodeURIComponent(m.userId)}`)
    setRemoving(null)
    if (r.ok) {
      const groupRoles = Array.isArray(roles) ? roles : []
      const after = await api<{ roleId: number }[]>(
        'GET',
        `/api/admin/users/${encodeURIComponent(m.userId)}/roles`,
      )
      const remaining = after.ok ? new Set(after.data.map((x) => x.roleId)) : null
      const lost = remaining
        ? groupRoles.filter((x) => !remaining.has(x.roleId)).map((x) => x.name)
        : []
      setNotice({
        variant: 'success',
        text:
          lost.length > 0
            ? t('groupadmin.removedWithRoles', {
                name: m.displayName,
                group: g.name,
                roles: lost.join('、'),
              })
            : t('groupadmin.removed', { name: m.displayName, group: g.name }),
      })
    } else if (r.problem.code === 'GROUP_NO_CHANGE') {
      setNotice({ variant: 'info', text: t('groupadmin.alreadyRemoved') })
    } else if (r.problem.code === 'USER_NOT_FOUND') {
      setNotice({ variant: 'warning', text: t('groupadmin.userNotFound') })
    } else if (!shellHandles(r.status, r.problem.code)) {
      setNotice({ variant: 'danger', text: failureText(t, r) })
    }
    reload()
  }
  const memberIds = new Set(g.members.map((m) => m.userId))
  return (
    <section className="ms-page">
      <p>
        <AppLink href="/admin/groups">{t('groupadmin.back')}</AppLink>
      </p>
      <div className="ms-page-head">
        <h1>{t('groupadmin.detailTitle', { name: g.name })}</h1>
        <Button variant="secondary" onClick={() => setRenaming(true)}>
          {t('entity.rename')}
        </Button>
      </div>
      <NoticeBar notice={notice} onClose={() => setNotice(null)} />
      {slow && (
        <p role="status" className="ms-help">
          {t('admin.slow')}
        </p>
      )}
      <div className="ms-page-head">
        <h2>{t('groupadmin.members')}</h2>
        <Button variant="secondary" onClick={() => setAdding(true)}>
          {t('groupadmin.addMember')}
        </Button>
      </div>
      {g.members.length === 0 ? (
        <p>{t('groupadmin.noMembers')}</p>
      ) : (
        <div className="ms-scroll" role="region" tabIndex={0} aria-label={t('groupadmin.members')}>
          <table className="ms-simple-table">
            <thead>
              <tr>
                <th scope="col">{t('groupadmin.col.displayName')}</th>
                <th scope="col">{t('groupadmin.col.email')}</th>
                <th scope="col">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {g.members.map((m) => (
                <tr key={m.userId}>
                  <td className="ms-wrap">
                    {m.displayName}
                    {m.suspended && ` ${t('entity.suspended')}`}
                  </td>
                  <td className="ms-wrap">{m.email}</td>
                  <td>
                    <Button
                      size="sm"
                      variant="ghost"
                      aria-label={t('entity.removeFor', { name: m.displayName })}
                      loading={removing === m.userId}
                      aria-disabled={removing !== null}
                      onClick={() => void removeMember(m)}
                    >
                      {t('entity.remove')}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <h2>{t('groupadmin.assignedRoles')}</h2>
      {roles === 'failed' ? (
        <p>{t('groupadmin.rolesFailed')}</p>
      ) : roles === null ? null : roles.length === 0 ? (
        <p>{t('groupadmin.noRoles')}</p>
      ) : (
        <p>
          {roles.map((role, i) => (
            <span key={role.roleId}>
              {i > 0 && '、'}
              <AppLink href={`/admin/roles/${encodeURIComponent(role.roleId)}/assignments`}>
                {role.name}
              </AppLink>
            </span>
          ))}
        </p>
      )}
      {renaming && (
        <NameDialog
          kind="group"
          title={t('groupadmin.renameTitle')}
          initial={g.name}
          submitLabel={t('entity.save')}
          send={(name) => api('PUT', `/api/admin/groups/${id}`, { name })}
          onClose={() => setRenaming(false)}
          onDone={(name) => {
            setRenaming(false)
            setNotice({
              variant: 'success',
              text: t('entity.renamed', { kind: t('kind.group'), name }),
            })
            window.setTimeout(reload, 0)
          }}
        />
      )}
      {adding && (
        <CandidateDialog
          title={t('groupadmin.addMember')}
          mode="users"
          doneLabel={t('groupadmin.memberDone')}
          isDone={(uid) => memberIds.has(uid)}
          add={async (c) => {
            const r = await api('POST', `/api/admin/groups/${id}/members`, { userId: c.id })
            if (r.ok) return { text: t('groupadmin.memberAdded', { name: c.name }), done: true }
            if (r.problem.code === 'GROUP_NO_CHANGE')
              return { text: t('groupadmin.alreadyMember'), done: true }
            if (r.problem.code === 'USER_NOT_FOUND')
              return { text: t('groupadmin.userNotFound'), done: false }
            return { text: failureText(t, r), done: false }
          }}
          onClose={() => {
            setAdding(false)
            window.setTimeout(reload, 0)
          }}
        />
      )}
    </section>
  )
}
