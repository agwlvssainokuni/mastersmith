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

import { Suspense, useEffect } from 'react'
import { Navigate, useLocation } from 'react-router'
import { NotFoundPage } from '../pages/NotFoundPage'
import { AdminForbidden } from '../pages/AdminForbidden'
import { useAppState } from '../session/AppStateContext'
import { clearLogoutIntent } from '../session/logoutIntent'
import { AppLayout } from '../shell/AppLayout'
import { ShellDataProvider } from '../shell/ShellContext'
import { DisplayTimeZoneProvider } from '../time/DisplayTimeZone'
import { decideRoute } from './decideRoute'
import { routes } from './routes'

/** 道の振り分け（UI-023）。 */
export function RouteSwitch() {
  const location = useLocation()
  const { auth, authEpoch } = useAppState()
  const loggedIn = auth.status === 'loggedIn'
  const admin = loggedIn && auth.user.admin
  const decision = decideRoute(routes, location.pathname, loggedIn, admin)
  const isLogout = decision.kind === 'page' && decision.route.pattern === '/logout'

  useEffect(() => {
    if (!isLogout) clearLogoutIntent()
  }, [isLogout, location.pathname])

  if (decision.kind === 'redirect') return <Navigate to={decision.to} replace />
  if (decision.kind === 'page' && decision.route.placement === 'standalone') {
    const Page = decision.route.component
    return (
      <main className="ms-standalone-main">
        <Page params={decision.params} />
      </main>
    )
  }
  let content
  if (decision.kind === 'notFound') content = <NotFoundPage />
  else if (decision.kind === 'forbidden') content = <AdminForbidden pathname={location.pathname} />
  else {
    const Page = decision.route.component
    content = (
      <Suspense fallback={<p role="status">{'\u2026'}</p>}>
        <Page key={decision.route.pattern} params={decision.params} />
      </Suspense>
    )
  }
  return (
    <ShellDataProvider>
      <DisplayTimeZoneProvider key={authEpoch}>
        <AppLayout>{content}</AppLayout>
      </DisplayTimeZoneProvider>
    </ShellDataProvider>
  )
}
