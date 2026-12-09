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
import type { ReactNode } from 'react'
import { useI18n } from '../../app/i18n/I18nContext'

export interface TreeItem {
  id: string
  label: string
  /** 開閉のボタンを出すか。 */
  expandable: boolean
  expanded?: boolean
  /** 開いたときの子（読み込み中なら null、読めなかったら 'failed'）。 */
  children?: TreeItem[] | null | 'failed'
  /** 名前の後ろに添える印（未保存など）。 */
  suffix?: ReactNode
}

interface Props {
  label: string
  items: TreeItem[]
  selectedId: string | null
  onSelect: (id: string) => void
  onToggle: (id: string) => void
  loadingText: string
  /** 子が空のときの文（既定は「子がありません」）。 */
  emptyText?: string
  /** 子を読めなかったときの文と［もう一度］の文。 */
  failedText: string
  retryText: string
  /** 子を読み直す（［もう一度］）。 */
  onRetry: (id: string) => void
}

/** 対象の木（スキーマ → テーブル。権限の設定と自分の権限で使う。UI-016）。 */
export function TargetTree({ label, items, ...rest }: Props) {
  return (
    <nav aria-label={label} className="ms-tree">
      <ul>
        {items.map((item) => (
          <Node key={item.id} item={item} {...rest} />
        ))}
      </ul>
    </nav>
  )
}

function Node({ item, ...rest }: Omit<Props, 'label' | 'items'> & { item: TreeItem }) {
  const { t } = useI18n()
  const { selectedId, onSelect, onToggle, loadingText, emptyText, failedText, retryText, onRetry } =
    rest
  return (
    <li>
      <div className="ms-tree-row">
        {item.expandable ? (
          <button
            type="button"
            className="ms-tree-toggle"
            aria-expanded={Boolean(item.expanded)}
            aria-label={
              item.expanded
                ? t('tree.collapse', { label: item.label })
                : t('tree.expand', { label: item.label })
            }
            onClick={() => onToggle(item.id)}
          >
            {item.expanded ? '▾' : '▸'}
          </button>
        ) : (
          <span className="ms-tree-spacer" aria-hidden="true" />
        )}
        <button
          type="button"
          className="ms-tree-label"
          aria-current={item.id === selectedId ? 'true' : undefined}
          onClick={() => onSelect(item.id)}
        >
          {item.label}
          {item.suffix}
        </button>
      </div>
      {item.expanded && (
        // 子の領域は「<名前>の子」と読み上げる（UI-661）
        <div role="group" aria-label={t('tree.childrenOf', { label: item.label })}>
          <ul>
            {item.children === null || item.children === undefined ? (
              <li className="ms-muted" role="status">
                {loadingText}
              </li>
            ) : item.children === 'failed' ? (
              <li className="ms-muted">
                {failedText}{' '}
                <Button size="sm" variant="secondary" onClick={() => onRetry(item.id)}>
                  {retryText}
                </Button>
              </li>
            ) : item.children.length === 0 ? (
              <li className="ms-muted">{emptyText ?? t('tree.noChildren')}</li>
            ) : (
              item.children.map((child) => <Node key={child.id} item={child} {...rest} />)
            )}
          </ul>
        </div>
      )}
    </li>
  )
}
