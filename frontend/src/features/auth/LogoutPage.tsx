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

import { useEffect, useRef } from 'react'
import { useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { clearExpanded } from '../../app/shell/navigation'
import { takeLogoutIntent } from '../../app/session/logoutIntent'
import { logout } from '../../shared/api/apiClient'

/** ログアウト（UI-158）。印が無ければログアウトせずにホームへ移る。 */
export function LogoutPage() {
  const { t } = useI18n()
  const navigate = useNavigate()
  const started = useRef(false)
  useEffect(() => {
    if (started.current) return
    started.current = true
    if (!takeLogoutIntent()) {
      navigate('/', { replace: true })
      return
    }
    clearExpanded()
    void logout()
  }, [navigate])
  return (
    <div className="ms-standalone">
      <p role="status">{t('auth.logout.progress')}</p>
    </div>
  )
}
