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

import { Alert, Button, FormField, RadioGroup, TextInput } from 'make-you-chic-ui'
import type { RefObject } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'
import { offsetOf, useDisplayTimeZone } from '../../app/time/DisplayTimeZone'
import { AppLink } from '../../shared/ui/AppLink'
import { NullValue } from '../../shared/ui/Time'
import { wallToInstant, localWallToValue } from './datetime'
import { formatValue, type FormatCtx } from './format'
import type { ColumnDef } from './tablesApi'

/**
 * 表示のタイムゾーンの案内の1行と、読み込みの失敗の帯（UI-410・UI-082）。
 * guidance が偽なら帯だけ（一覧の列でなく検索の項目だけに時点の型があるとき）。
 */
export function ZoneNotice({ guidance = true }: { guidance?: boolean }) {
  const { t } = useI18n()
  const { state, reload } = useDisplayTimeZone()
  if (state.status === 'failed') {
    return (
      <Alert variant="warning" action={{ label: t('displayTime.reload'), onClick: reload }}>
        {t('displayTime.loadFailed')}
      </Alert>
    )
  }
  if (state.status !== 'ready' || !guidance) return null
  let text: string
  if (state.storedUnusable) text = t('tables.timeZone.unusable', { zone: state.zone })
  else if (state.usesBrowser) text = t('tables.timeZone.browser', { zone: state.zone })
  else text = t('tables.timeZone.saved', { zone: state.zone })
  return (
    <p className="ms-help">
      {text} <AppLink href="/me/preferences">{t('tables.timeZone.change')}</AppLink>
    </p>
  )
}

/** 書式を当てた値（NULL は「（値なし）」、伏せた値は読み上げを添える）。 */
export function ValueText({
  column,
  value,
  ctx,
}: {
  column: ColumnDef
  value: string | null
  ctx: FormatCtx
}) {
  const text = formatValue(column, value, ctx)
  if (text === null) return <NullValue />
  if (column.masked) {
    return (
      <span>
        <span aria-hidden="true">{text}</span>
        <span className="ms-visually-hidden">{ctx.t('tables.value.masked')}</span>
      </span>
    )
  }
  return <span>{text}</span>
}

export type Overlap = { earlier: string; later: string; earlierOffset: string; laterOffset: string }

export type DateTimeCheck =
  | { kind: 'ok'; value: string }
  | { kind: 'error'; message: string }
  | { kind: 'overlap'; overlap: Overlap }

/** 日時の欄の値を送る値にする（zone が null なら時差の無い日時。UI-443）。 */
export function checkDateTime(
  text: string,
  zone: string | null,
  t: (k: string, p?: Record<string, string>) => string,
  choice?: 'earlier' | 'later',
): DateTimeCheck {
  if (zone === null) {
    const value = localWallToValue(text)
    return value ? { kind: 'ok', value } : { kind: 'error', message: t('tables.datetime.format') }
  }
  const r = wallToInstant(text, zone)
  switch (r.kind) {
    case 'ok':
      return { kind: 'ok', value: r.value }
    case 'gap':
      return { kind: 'error', message: t('tables.datetime.gap', { zone }) }
    case 'overlap':
      if (choice) return { kind: 'ok', value: choice === 'earlier' ? r.earlier : r.later }
      return { kind: 'overlap', overlap: r }
    default:
      return { kind: 'error', message: t('tables.datetime.format') }
  }
}

interface DateTimeFieldProps {
  label: string
  value: string
  onChange: (value: string) => void
  /** 欄を離れたときの確かめ（UI-443）。 */
  onBlur?: () => void
  zone: string | null
  /** 時点の型で表示のタイムゾーンを読めないとき（入力させない。BIZ-077）。 */
  unavailable?: boolean
  error?: string
  /** 欄の外に出す誤り（範囲の両端に当たる誤りなど）に結ぶ。 */
  invalid?: boolean
  describedBy?: string
  overlap?: Overlap | null
  choice?: 'earlier' | 'later'
  onChoose?: (choice: 'earlier' | 'later') => void
  readOnly?: boolean
  required?: boolean
  name: string
  inputRef?: RefObject<HTMLInputElement | null>
}

/** 日時の欄（文字の欄。2回ある時刻は2択を出す。UI-443）。 */
export function DateTimeField({ inputRef, ...p }: DateTimeFieldProps) {
  const { t } = useI18n()
  const help = p.unavailable
    ? t('displayTime.unavailable')
    : p.zone
      ? t('tables.datetime.help', { zone: p.zone, offset: offsetOf(new Date(), p.zone) })
      : t('tables.datetime.helpLocal')
  const extra: Record<string, unknown> = {}
  if (p.invalid) extra['aria-invalid'] = true
  if (p.describedBy) extra['aria-describedby'] = p.describedBy
  return (
    <div>
      <FormField label={p.label} helperText={help} error={p.error}>
        <TextInput
          ref={inputRef}
          value={p.unavailable ? '' : p.value}
          onChange={p.onChange}
          onBlur={p.onBlur}
          autoComplete="off"
          readOnly={p.readOnly || p.unavailable}
          maxLength={26}
          aria-required={p.required || undefined}
          {...extra}
        />
      </FormField>
      {p.overlap && p.onChoose && !p.unavailable && (
        <RadioGroup
          name={`${p.name}-overlap`}
          legend={t('tables.datetime.overlap', { zone: p.zone ?? '' })}
          value={p.choice}
          options={[
            {
              value: 'earlier',
              label: t('tables.datetime.earlier', { offset: p.overlap.earlierOffset }),
            },
            {
              value: 'later',
              label: t('tables.datetime.later', { offset: p.overlap.laterOffset }),
            },
          ]}
          onChange={(v) => p.onChoose?.(v as 'earlier' | 'later')}
        />
      )}
    </div>
  )
}

/** 名前に必須の印を足す。 */
export function requiredLabel(label: string, required: boolean, t: (k: string) => string): string {
  return required ? `${label} ${t('tables.form.required')}` : label
}

export function SlowNotice({ show }: { show: boolean }) {
  const { t } = useI18n()
  return show ? (
    <p role="status" className="ms-help">
      {t('tables.form.slow')}
    </p>
  ) : null
}

export function BackButton({ onClick }: { onClick: () => void }) {
  const { t } = useI18n()
  return (
    <Button variant="secondary" onClick={onClick}>
      {t('tables.backToList')}
    </Button>
  )
}
