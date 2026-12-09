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

import { Button } from 'make-you-chic-ui'
import { useNavigate } from 'react-router'
import { useI18n } from '../../app/i18n/I18nContext'
import { useShell } from '../../app/shell/ShellContext'
import type { ApiResult } from '../../shared/api/apiClient'

export interface Failure {
  status: number
  code?: string
  networkError: boolean
}

export function failureOf(result: ApiResult<unknown>): Failure {
  if (result.ok) return { status: result.status, networkError: true }
  return { status: result.status, code: result.problem.code, networkError: result.networkError }
}

/** 「保存されていない」と言える状態と code の組（UI-446・UI-460）。 */
const NOT_SAVED: Record<number, string[]> = {
  400: ['VALIDATION_FAILED'],
  404: ['BUSINESS_ROW_NOT_FOUND', 'BUSINESS_TABLE_NOT_FOUND', 'BUSINESS_DSL_NOT_APPLIED'],
  409: [
    'BUSINESS_ROW_OPERATION_NOT_ALLOWED',
    'BUSINESS_ROW_NOT_UNIQUE',
    'BUSINESS_TARGET_DB_MISMATCH',
    'BUSINESS_DEFINITION_CHANGED',
    'BUSINESS_WRITE_NOT_CONFIGURED',
    'BUSINESS_DUPLICATE_VALUE',
    'BUSINESS_REFERENCE_NOT_FOUND',
    'BUSINESS_SAVE_REJECTED',
  ],
  413: ['PAYLOAD_TOO_LARGE'],
  503: ['BUSINESS_TARGET_DB_UNAVAILABLE'],
}

/** 書き込みの失敗が「保存されていない」と言えるか（表に無い組・通信の失敗は分からない）。 */
export function isNotSaved(f: Failure): boolean {
  if (f.networkError) return false
  if (f.status === 403) return true
  return f.code !== undefined && (NOT_SAVED[f.status] ?? []).includes(f.code)
}

/** 失敗の文の鍵（UI-405）。 */
export function failureMessage(f: Failure): string {
  if (f.networkError) return 'tables.error.network'
  if (f.status === 403) return 'tables.error.forbidden'
  switch (f.code) {
    case 'BUSINESS_TABLE_NOT_FOUND':
      return 'tables.error.tableNotFound'
    case 'BUSINESS_ROW_NOT_FOUND':
      return 'tables.error.rowNotFound'
    case 'BUSINESS_DSL_NOT_APPLIED':
      return 'tables.error.dslNotApplied'
    case 'BUSINESS_TARGET_DB_UNAVAILABLE':
    case 'BUSINESS_TARGET_DB_TIMEOUT':
      return 'tables.error.unavailable'
    case 'BUSINESS_TARGET_DB_MISMATCH':
      return 'tables.error.mismatch'
    case 'BUSINESS_ROW_OPERATION_NOT_ALLOWED':
    case 'BUSINESS_ROW_NOT_UNIQUE':
      return 'tables.error.notUnique'
    case 'PAYLOAD_TOO_LARGE':
      return 'tables.error.tooLarge'
    case 'VALIDATION_FAILED':
    case 'MALFORMED_REQUEST':
      return 'tables.error.badRequest'
    default:
      break
  }
  if (f.status === 413) return 'tables.error.tooLarge'
  return f.status >= 500 ? 'tables.error.server' : 'tables.error.client'
}

interface Props {
  failure: Failure
  onRetry?: () => void
  onBackToList?: () => void
  /** 403 の文を差し替える（書き込み・削除）。 */
  forbiddenKey?: string
}

/** 開けないときの表示（S6。UI-405）。 */
export function ErrorView({ failure, onRetry, onBackToList, forbiddenKey }: Props) {
  const { t } = useI18n()
  const navigate = useNavigate()
  const { workRole } = useShell()
  const key = failure.status === 403 && forbiddenKey ? forbiddenKey : failureMessage(failure)
  const home = (
    <Button variant="secondary" onClick={() => navigate('/')}>
      {t('tables.home')}
    </Button>
  )
  let actions: React.ReactNode
  let extra: React.ReactNode = null
  if (failure.status === 403) {
    const roles = workRole.data?.roles.length ?? 0
    extra = (
      <>
        <p>
          {t('tables.error.currentWorkRole', {
            name: workRole.data?.current?.name ?? t('workRole.noneName'),
          })}
        </p>
        <p>{t('tables.error.chooseAgain')}</p>
      </>
    )
    actions = (
      <>
        {roles >= 2 && (
          <Button
            variant="primary"
            onClick={() => {
              const trigger = document.querySelector<HTMLButtonElement>('.ms-workrole button')
              trigger?.focus()
            }}
          >
            {t('tables.switchWorkRole')}
          </Button>
        )}
        {home}
      </>
    )
  } else if (key === 'tables.error.tableNotFound') {
    extra = <p>{t('tables.error.chooseAgain')}</p>
    actions = home
  } else if (key === 'tables.error.dslNotApplied') {
    actions = home
  } else if (key === 'tables.error.unavailable') {
    actions = (
      <>
        {onRetry && (
          <Button variant="primary" onClick={onRetry}>
            {t('tables.retry')}
          </Button>
        )}
        {home}
      </>
    )
  } else if (
    key === 'tables.error.rowNotFound' ||
    key === 'tables.error.mismatch' ||
    key === 'tables.error.notUnique'
  ) {
    actions = onBackToList ? (
      <Button variant="primary" onClick={onBackToList}>
        {t('tables.backToList')}
      </Button>
    ) : (
      home
    )
  } else {
    actions = onRetry ? (
      <Button variant="primary" onClick={onRetry}>
        {t('tables.retry')}
      </Button>
    ) : (
      home
    )
  }
  return (
    <section className="ms-page" aria-live="polite">
      <h1>{t(key)}</h1>
      {extra}
      <div className="ms-actions">{actions}</div>
    </section>
  )
}
