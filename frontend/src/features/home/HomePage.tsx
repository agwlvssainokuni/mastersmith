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

import { Alert, Button, Card, Icon } from 'make-you-chic-ui'
import { useI18n } from '../../app/i18n/I18nContext'
import { useAppState } from '../../app/session/AppStateContext'
import { ADMIN_ITEMS, firstPath, nodeIcon, nodeLabel, prune } from '../../app/shell/navigation'
import { useShell } from '../../app/shell/ShellContext'
import { AppLink } from '../../shared/ui/AppLink'

/** ホーム（UI-180〜UI-184）。シェルが読む業務のメニューと作業ロールだけを使う。 */
export function HomePage() {
  const { t, language } = useI18n()
  const { auth } = useAppState()
  const { navigation, workRole, reloadAll } = useShell()
  const tree = prune(navigation.data?.items ?? [])
  const cards = tree
    .map((node) => ({ node, path: firstPath(node) }))
    .filter((c): c is { node: typeof c.node; path: string } => c.path !== null)
  const admin = auth.status === 'loggedIn' && auth.user.admin

  let notice: React.ReactNode = null
  if (navigation.status === 'failed') {
    notice = (
      <>
        {t('home.navFailed')}{' '}
        <Button size="sm" variant="secondary" onClick={reloadAll}>
          {t('home.retry')}
        </Button>
      </>
    )
  } else if (navigation.status === 'ready' && tree.length === 0) {
    if (navigation.data.emptyReason === 'NOT_CONFIGURED') notice = t('home.notConfigured')
    else if (workRole.data?.current) notice = t('home.nothingVisible')
    else notice = t('home.noRole')
  }

  return (
    <section className="ms-page">
      <h1>{t('home.title')}</h1>
      <p>{t('home.description')}</p>
      {workRole.status === 'ready' && (
        <p>{t('workRole.line', { name: workRole.data.current?.name ?? t('workRole.noneName') })}</p>
      )}
      {cards.length > 0 && (
        <>
          <h2>{t('nav.business')}</h2>
          <div className="ms-cards">
            {cards.map(({ node, path }) => (
              <Card key={node.id} className="ms-card">
                <AppLink href={path} className="ms-card-link">
                  <Icon name={nodeIcon(node)} size={20} />
                  <span>{nodeLabel(node, language, t('nav.untitled'))}</span>
                </AppLink>
              </Card>
            ))}
          </div>
        </>
      )}
      {notice && (
        <div role="status">
          <Alert variant="info">
            {notice} <AppLink href="/me/permissions">{t('workRole.viewPermissions')}</AppLink>
          </Alert>
        </div>
      )}
      {admin && (
        <>
          <h2>{t('nav.admin')}</h2>
          <div className="ms-cards">
            {ADMIN_ITEMS.map((item) => (
              <Card key={item.id} className="ms-card">
                <AppLink href={item.path} className="ms-card-link">
                  <Icon name={item.icon} size={20} />
                  <span>{t(item.labelKey)}</span>
                </AppLink>
              </Card>
            ))}
          </div>
        </>
      )}
    </section>
  )
}
