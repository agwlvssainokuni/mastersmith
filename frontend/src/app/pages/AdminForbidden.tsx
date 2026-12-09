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

import { Alert } from 'make-you-chic-ui'
import { useEffect, useRef } from 'react'
import { AppLink } from '../../shared/ui/AppLink'
import { useI18n } from '../i18n/I18nContext'
import { currentAdminItem } from '../shell/navigation'

/** 権限が無いときの表示（UI-040）。 */
export function AdminForbidden({ pathname }: { pathname: string }) {
  const { t } = useI18n()
  const heading = useRef<HTMLHeadingElement>(null)
  useEffect(() => heading.current?.focus(), [])
  const item = currentAdminItem(pathname)
  return (
    <section className="ms-page">
      <h1 ref={heading} tabIndex={-1}>
        {item ? t(item.labelKey) : t('adminForbidden.heading')}
      </h1>
      <div role="status">
        <Alert variant="info">
          {t('adminForbidden.message')} <AppLink href="/">{t('adminForbidden.home')}</AppLink>
        </Alert>
      </div>
    </section>
  )
}
