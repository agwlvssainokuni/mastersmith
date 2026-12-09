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

import { Alert, Button, Modal } from 'make-you-chic-ui'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'

export type Notice = { variant: 'success' | 'warning' | 'danger' | 'info'; text: string } | null

/** 画面の上の知らせ（1つだけ。閉じられる）。 */
export function NoticeBar({ notice, onClose }: { notice: Notice; onClose: () => void }) {
  const { t } = useI18n()
  if (!notice) return null
  return (
    <div role={notice.variant === 'success' || notice.variant === 'info' ? 'status' : 'alert'}>
      <Alert variant={notice.variant} onDismiss={onClose} dismissLabel={t('admin.dismissNotice')}>
        {notice.text}
      </Alert>
    </div>
  )
}

/** 送信の待ちが 5 秒を超えたら true（UI-048）。 */
export function useSlow(busy: boolean): boolean {
  const [slow, setSlow] = useState(false)
  useEffect(() => {
    if (!busy) {
      setSlow(false)
      return
    }
    const timer = window.setTimeout(() => setSlow(true), 5000)
    return () => window.clearTimeout(timer)
  }, [busy])
  return slow
}

interface ConfirmProps {
  open: boolean
  title: string
  children: ReactNode
  confirmLabel: string
  busyLabel?: string
  danger?: boolean
  busy: boolean
  error?: string | null
  onConfirm: () => void
  onCancel: () => void
}

/** 取り消しにくい操作の確かめ（UI-907）。はじめのフォーカスは［やめる］、送信中は閉じない。 */
export function ConfirmDialog(p: ConfirmProps) {
  const { t } = useI18n()
  const cancelRef = useRef<HTMLButtonElement>(null)
  const slow = useSlow(p.busy)
  return (
    <Modal
      open={p.open}
      onClose={() => !p.busy && p.onCancel()}
      title={p.title}
      role="alertdialog"
      closeOnBackdropClick={false}
      initialFocusRef={cancelRef}
      closeLabel={t('common.close')}
    >
      <div className="ms-dialog-body">{p.children}</div>
      {p.error && (
        <div role="alert">
          <Alert variant="danger">{p.error}</Alert>
        </div>
      )}
      {slow && (
        <p role="status" className="ms-help">
          {t('admin.slow')}
        </p>
      )}
      <div className="ms-actions">
        <Button
          variant={p.danger ? 'danger' : 'primary'}
          loading={p.busy}
          aria-disabled={p.busy}
          aria-busy={p.busy}
          onClick={() => !p.busy && p.onConfirm()}
        >
          {p.busy ? (p.busyLabel ?? t('admin.processing')) : p.confirmLabel}
        </Button>
        <Button ref={cancelRef} variant="secondary" onClick={() => !p.busy && p.onCancel()}>
          {t('common.cancel')}
        </Button>
      </div>
    </Modal>
  )
}

/** 「<from>〜<to> 件目 / 全 <total> 件」。 */
export function rangeText(
  t: (k: string, p?: Record<string, string | number>) => string,
  page: number,
  size: number,
  count: number,
  total: number,
): string {
  if (count === 0) return t('admin.rangeEmpty', { total })
  const from = (page - 1) * size + 1
  return t('admin.range', { from, to: from + count - 1, total })
}

export function pages(total: number, size: number): number {
  return Math.max(1, Math.ceil(total / size))
}

/** ページ送り（「前へ」「次へ」と状態）。 */
export function Pager({
  page,
  total,
  size,
  busy,
  onPage,
}: {
  page: number
  total: number
  size: number
  busy?: boolean
  onPage: (page: number) => void
}) {
  const { t } = useI18n()
  const last = pages(total, size)
  return (
    <div className="ms-pager">
      <Button
        size="sm"
        variant="secondary"
        aria-disabled={page <= 1 || busy}
        onClick={() => page > 1 && !busy && onPage(page - 1)}
      >
        {t('table.previousPage')}
      </Button>
      <span>{t('admin.pageStatus', { page, pages: last, total })}</span>
      <Button
        size="sm"
        variant="secondary"
        aria-disabled={page >= last || busy}
        onClick={() => page < last && !busy && onPage(page + 1)}
      >
        {t('table.nextPage')}
      </Button>
    </div>
  )
}

/** 色だけで表さない印（無いときは「—」と読み上げ「なし」）。 */
export function Mark({ children }: { children?: ReactNode }) {
  const { t } = useI18n()
  if (children) return <>{children}</>
  return (
    <span>
      <span aria-hidden="true">—</span>
      <span className="ms-visually-hidden">{t('admin.none')}</span>
    </span>
  )
}
