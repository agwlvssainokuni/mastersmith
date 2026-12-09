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

import { useDisplayTimeZone, formatMinute } from '../../app/time/DisplayTimeZone'
import { useI18n } from '../../app/i18n/I18nContext'

/** 管理の画面の時刻（表示のタイムゾーンで分まで）。 */
export function Time({ value }: { value: string | null | undefined }) {
  const { state } = useDisplayTimeZone()
  const { t } = useI18n()
  if (!value) return <NullValue />
  if (state.status === 'loading')
    return <span className="ms-muted">{t('displayTime.loading')}</span>
  if (state.status === 'failed')
    return <span className="ms-muted">{t('displayTime.unavailable')}</span>
  return <time dateTime={value}>{formatMinute(value, state.zone)}</time>
}

/** 文の中に差し込む時刻（表示のタイムゾーンで分まで。タイムゾーンが決まるまでは元の値）。 */
export function useMinuteText(): (value: string) => string {
  const { state } = useDisplayTimeZone()
  return (value) => (state.status === 'ready' ? formatMinute(value, state.zone) : value)
}

/** NULL の表示（UI-047）。 */
export function NullValue() {
  const { t } = useI18n()
  return (
    <span className="ms-null">
      <span aria-hidden="true">{t('app.noValue')}</span>
      <span className="ms-visually-hidden">{t('app.noValueSpoken')}</span>
    </span>
  )
}
