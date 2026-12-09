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

/** 権限の受け渡しの文言。 */
export const roleTransferMessages = {
  ja: {
    'roletransfer.heading': '権限の受け渡し',
    'roletransfer.exportHeading': '書き出す',
    'roletransfer.exportBody': 'すべてのロールの権限の設定を YAML のファイルに書き出します。',
    'roletransfer.export': '書き出す',
    'roletransfer.exportTooLarge':
      '書き出したファイルは読み込みの上限（5 MiB）を超えています。このままでは読み込めません。',
    'roletransfer.importHeading': '読み込む',
    'roletransfer.importBody': 'YAML のファイルを選んで確かめ、変わる点を見てから適用します。',
    'roletransfer.chooseFile': 'ファイルを選ぶ',
    'roletransfer.chosen': '選んだファイル: {{name}}（{{size}} バイト）',
    'roletransfer.noFile': 'ファイルが選ばれていません。',
    'roletransfer.tooLarge': 'ファイルが大きすぎます（上限 5 MiB）。',
    'roletransfer.check': '確かめる',
    'roletransfer.checking': '確かめています…',
    'roletransfer.checkSlow':
      '時間がかかっています。上限に近い大きさのファイルでは、確かめに最大 15 秒かかります。そのままお待ちください。',
    'roletransfer.applySlow':
      '時間がかかっています。上限に近い大きさのファイルでは、適用に最大 30 秒かかります。そのままお待ちください。',
    'roletransfer.resultHeading': '確かめた結果',
    'roletransfer.tableName': 'ロールごとの変わる点',
    'roletransfer.col.role': 'ロール',
    'roletransfer.col.action': '変わり方',
    'roletransfer.col.added': '足す',
    'roletransfer.col.changed': '変わる',
    'roletransfer.col.cleared': '消える',
    'roletransfer.col.notInDsl': '今の DSL に無い',
    'roletransfer.action.CREATE': '作る',
    'roletransfer.action.REPLACE': '置き換える',
    'roletransfer.open': '{{role}}の変わる点を開く',
    'roletransfer.close': '{{role}}の変わる点を閉じる',
    'roletransfer.col.target': '対象',
    'roletransfer.col.before': '前',
    'roletransfer.col.after': '後',
    'roletransfer.col.reason': '理由',
    'roletransfer.reason.ADDED': 'ファイルで足す',
    'roletransfer.reason.CHANGED': 'ファイルで変わる',
    'roletransfer.reason.CLEARED': 'ファイルに無い',
    'roletransfer.values': '主権限 {{main}}・CREATE {{create}}・DELETE {{delete}}',
    'roletransfer.unset': '設定なし',
    'roletransfer.allow': '可',
    'roletransfer.deny': '不可',
    'roletransfer.stale': '⚠ 今の DSL に無い',
    'roletransfer.noChanges': '変わる点はありません。',
    'roletransfer.range': '{{from}}〜{{to}} 件目 / 全 {{total}} 件',
    'roletransfer.clearedNote':
      '置き換えるロールでは、ファイルに無い対象の設定は「設定なし」に戻ります（消える: {{n}}）。',
    'roletransfer.untouched': 'ファイルに無いロール（{{names}}）は残ります。',
    'roletransfer.apply': '適用する',
    'roletransfer.applyTitle': '適用する',
    'roletransfer.applyBody':
      '{{n}} つのロールを置き換え・作成します。置き換えるロールでは、ファイルに無い対象の設定（{{cleared}} 件）は設定なしに戻ります。ファイルに無いロールは残ります。',
    'roletransfer.applied': '適用しました（作成 {{created}}・置き換え {{replaced}}）。',
    'roletransfer.invalid': 'ファイルに誤りがあります（{{n}} 件）。',
    'roletransfer.col.line': '行',
    'roletransfer.col.column': '列',
    'roletransfer.col.path': '場所',
    'roletransfer.col.kind': '種類',
    'roletransfer.err.SYNTAX': 'YAML の書き方に誤りがあります',
    'roletransfer.err.TOO_DEEP': '入れ子が深すぎます（10 段まで）',
    'roletransfer.err.TOO_MANY_ALIASES': '使えない別名があるか、別名が多すぎます',
    'roletransfer.err.TAG_NOT_ALLOWED': 'タグ（!!str など）は使えません',
    'roletransfer.err.DUPLICATE_KEY': '同じ項目が重なっています',
    'roletransfer.err.MISSING_KEY': '必要な項目がありません',
    'roletransfer.err.UNKNOWN_KEY': '知らない項目があります',
    'roletransfer.err.INVALID_VALUE': '値が正しくありません',
    'roletransfer.err.UNSUPPORTED_VERSION': 'ファイルの版に対応していません',
    'roletransfer.err.DUPLICATE_ROLE': '同じロールが重なっています',
    'roletransfer.err.INVALID_ROLE_NAME': 'ロールの名前が正しくありません',
    'roletransfer.err.INVALID_TARGET_NAME': '対象の名前が正しくありません',
    'roletransfer.err.COLUMN_AUX_NOT_ALLOWED': 'カラムには補助権限を設定できません',
    'roletransfer.err.unknown': 'ファイルに誤りがあります',
    'roletransfer.stale409':
      '確かめた後にロールの設定が変わったため、適用できませんでした。もう一度[確かめる]を押してください。',
    'roletransfer.dslNotApplied': 'DSL が適用されていないため読み込めません。',
    'roletransfer.noChange': '変わる点はありませんでした。',
    'roletransfer.busy':
      'ほかの読み込みか操作と重なりました。少し待ってからもう一度お試しください。',
    'roletransfer.failed': '操作できませんでした。もう一度お試しください。',
  },
  en: {
    'roletransfer.heading': 'Permission transfer',
    'roletransfer.exportHeading': 'Export',
    'roletransfer.exportBody': 'Export the permission settings of all roles to a YAML file.',
    'roletransfer.export': 'Export',
    'roletransfer.exportTooLarge':
      'The exported file exceeds the import limit (5 MiB). It cannot be imported as is.',
    'roletransfer.importHeading': 'Import',
    'roletransfer.importBody':
      'Choose a YAML file, check it, review the changes, and then apply it.',
    'roletransfer.chooseFile': 'Choose a file',
    'roletransfer.chosen': 'Chosen file: {{name}} ({{size}} bytes)',
    'roletransfer.noFile': 'No file is chosen.',
    'roletransfer.tooLarge': 'The file is too large (up to 5 MiB).',
    'roletransfer.check': 'Check',
    'roletransfer.checking': 'Checking…',
    'roletransfer.checkSlow':
      'This is taking a while. For files near the size limit, checking can take up to 15 seconds. Please wait.',
    'roletransfer.applySlow':
      'This is taking a while. For files near the size limit, applying can take up to 30 seconds. Please wait.',
    'roletransfer.resultHeading': 'Check results',
    'roletransfer.tableName': 'Changes by role',
    'roletransfer.col.role': 'Role',
    'roletransfer.col.action': 'Change',
    'roletransfer.col.added': 'Added',
    'roletransfer.col.changed': 'Changed',
    'roletransfer.col.cleared': 'Cleared',
    'roletransfer.col.notInDsl': 'Not in the current DSL',
    'roletransfer.action.CREATE': 'Create',
    'roletransfer.action.REPLACE': 'Replace',
    'roletransfer.open': 'Open the changes of {{role}}',
    'roletransfer.close': 'Close the changes of {{role}}',
    'roletransfer.col.target': 'Target',
    'roletransfer.col.before': 'Before',
    'roletransfer.col.after': 'After',
    'roletransfer.col.reason': 'Reason',
    'roletransfer.reason.ADDED': 'Added by the file',
    'roletransfer.reason.CHANGED': 'Changed by the file',
    'roletransfer.reason.CLEARED': 'Not in the file',
    'roletransfer.values': 'Main {{main}}・CREATE {{create}}・DELETE {{delete}}',
    'roletransfer.unset': 'not set',
    'roletransfer.allow': 'allowed',
    'roletransfer.deny': 'not allowed',
    'roletransfer.stale': '⚠ Not in the current DSL',
    'roletransfer.noChanges': 'There are no changes.',
    'roletransfer.range': '{{from}}–{{to}} of {{total}}',
    'roletransfer.clearedNote':
      'In replaced roles, settings of targets not in the file return to "not set" (cleared: {{n}}).',
    'roletransfer.untouched': 'Roles not in the file ({{names}}) remain.',
    'roletransfer.apply': 'Apply',
    'roletransfer.applyTitle': 'Apply',
    'roletransfer.applyBody':
      '{{n}} roles are replaced or created. In replaced roles, the settings of targets not in the file ({{cleared}}) return to not set. Roles not in the file remain.',
    'roletransfer.applied': 'Applied (created {{created}}, replaced {{replaced}}).',
    'roletransfer.invalid': 'The file has errors ({{n}}).',
    'roletransfer.col.line': 'Line',
    'roletransfer.col.column': 'Column',
    'roletransfer.col.path': 'Location',
    'roletransfer.col.kind': 'Kind',
    'roletransfer.err.SYNTAX': 'The YAML syntax is not correct',
    'roletransfer.err.TOO_DEEP': 'The nesting is too deep (up to 10 levels)',
    'roletransfer.err.TOO_MANY_ALIASES':
      'There is an alias that is not allowed, or too many aliases',
    'roletransfer.err.TAG_NOT_ALLOWED': 'Tags (such as !!str) cannot be used',
    'roletransfer.err.DUPLICATE_KEY': 'The same key appears more than once',
    'roletransfer.err.MISSING_KEY': 'A required key is missing',
    'roletransfer.err.UNKNOWN_KEY': 'There is an unknown key',
    'roletransfer.err.INVALID_VALUE': 'A value is not valid',
    'roletransfer.err.UNSUPPORTED_VERSION': 'The file version is not supported',
    'roletransfer.err.DUPLICATE_ROLE': 'The same role appears more than once',
    'roletransfer.err.INVALID_ROLE_NAME': 'A role name is not valid',
    'roletransfer.err.INVALID_TARGET_NAME': 'A target name is not valid',
    'roletransfer.err.COLUMN_AUX_NOT_ALLOWED': 'Columns cannot have auxiliary permissions',
    'roletransfer.err.unknown': 'The file has an error',
    'roletransfer.stale409':
      'The role settings changed after the check, so the file could not be applied. Press [Check] again.',
    'roletransfer.dslNotApplied': 'The file cannot be imported because no DSL is applied.',
    'roletransfer.noChange': 'Nothing changed.',
    'roletransfer.busy':
      'This overlapped with another import or operation. Wait a moment and try again.',
    'roletransfer.failed': 'The operation could not be done. Please try again.',
  },
}
