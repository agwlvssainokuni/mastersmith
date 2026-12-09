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

import type { Messages } from '../types'

/** 骨組みの文言（日本語）。 */
export const ja: Messages = {
  'app.name': 'MasterSmith',
  'app.loading': '読み込み中',
  'app.noValue': '（値なし）',
  'app.noValueSpoken': '値なし',
  'startupError.heading': '画面を起動できませんでした',
  'home.title': 'ホーム',
  'home.retry': 'もう一度',
  'notFound.heading': 'ページが見つかりません',
  'notFound.description': 'お探しのページは存在しないか、表示する権限がありません。',
  'notFound.home': 'ホームへ',
  'adminForbidden.heading': '管理',
  'adminForbidden.message': 'この画面を使う権限がありません',
  'adminForbidden.home': 'ホームへ戻る',
  'nav.home': 'ホーム',
  'nav.business': '業務',
  'nav.admin': '管理',
  'nav.untitled': '（名前なし）',
  'nav.loadFailed': '業務のメニューを読み込めませんでした',
  'nav.mainMenu': 'メインメニュー',
  'nav.expand': '{{label}}を開く',
  'nav.collapse': '{{label}}を閉じる',
  'nav.containsCurrent': '{{label}}（今のページを含む）',
  'nav.admin.dsl': 'DSL',
  'nav.admin.invitations': '利用者の招待',
  'nav.admin.users': '利用者の管理',
  'nav.admin.roles': 'ロール',
  'nav.admin.groups': 'グループ',
  'nav.admin.roleTransfer': '権限の受け渡し',
  'topbar.collapseSidebar': 'サイドバーを折り畳む',
  'topbar.expandSidebar': 'サイドバーを開く',
  'topbar.userMenu': '{{initials}}: {{name}}のメニュー',
  'topbar.userMenuNoInitials': '{{name}}のメニュー',
  'topbar.myPermissions': '自分の権限',
  'topbar.preferences': 'プリファレンス',
  'topbar.password': 'パスワードの変更',
  'topbar.logout': 'ログアウト',
  'display.language': '表示の言語',
  'display.theme.system': 'OS に合わせる',
  'display.theme.light': 'ライト',
  'display.theme.dark': 'ダーク',
  'display.fontSize.sm': '小',
  'display.fontSize.md': '標準',
  'display.fontSize.lg': '大',
  'displayTime.loading': '読み込み中',
  'displayTime.unavailable': '時刻を表示できません',
  'displayTime.loadFailed': '表示のタイムゾーンを読み込めませんでした。時刻を表示できません。',
  'displayTime.reload': 'もう一度読み込む',
  'common.close': '閉じる',
  'common.cancel': 'やめる',
  'common.dismiss': '閉じる',
  'common.stay': '留まる',
  'common.leave': '移る',
  'common.unsavedTitle': '保存していない変更',
  'common.unsavedMessage': '保存していない変更があります。移ると変更は失われます。',
  'common.slow': '時間がかかっています。しばらくお待ちください。',
  'common.actions': '操作',
  'common.actionsFor': '{{label}}: {{row}}',
  'table.previousPage': '前へ',
  'table.nextPage': '次へ',
  'table.selectAllRows': 'すべての行を選ぶ',
  'table.selectRow': '行を選ぶ',
  'table.empty': '該当するデータがありません',
  'table.pageStatus': '{{page}} / {{totalPages}} ページ（全 {{totalCount}} 件）',
  'table.toggleRowDetail': '詳細を開閉する',
  'workRole.label': '作業ロール',
  'workRole.trigger': '作業ロール: {{name}}',
  'workRole.none': '作業ロールなし',
  'workRole.switched': '作業ロールを{{name}}に切り替えました',
  'workRole.failed': '作業ロールを切り替えられませんでした。割り当てが変わった可能性があります。',
  'workRole.loadFailed': '作業ロールを読み込めませんでした',
  'workRole.loading': '作業ロール: 読み込んでいます',
  'workRole.loadFailedShort': '作業ロール: 読み込めませんでした',
  'workRole.noneName': 'なし',
  'workRole.inUse': '{{name}}（使用中）',
  'workRole.nothingToSwitch': '切り替える先はありません',
  'workRole.onlyOne': '割り当てられたロールは{{name}}だけのため、切り替える先はありません',
  'workRole.noRole': '作業ロールを選べません',
  'workRole.noRoleDescription': '割り当てられたロールがありません。管理者に依頼してください。',
  'workRole.viewPermissions': '自分の権限を見る',
  'home.description': 'MasterSmith へようこそ。下の入口か、左のメニューから機能を選んでください。',
  'home.navFailed': '業務のメニューを読み込めませんでした。',
  'home.notConfigured': '業務のメニューが設定されていません。',
  'home.nothingVisible':
    '表示できる業務のメニューがありません。作業ロールに見てよいテーブルがありません。',
  'home.noRole': 'ロールが割り当てられていません。管理者に依頼してください。',
  'workRole.line': '作業ロール: {{name}}',
}
