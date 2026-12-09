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

/** 自分の権限の文言。 */
export const myPermissionsMessages = {
  ja: {
    'mypermissions.heading': '自分の権限',
    'mypermissions.workRole': '今の作業ロール: {{name}}',
    'mypermissions.tree': '自分の権限の対象',
    'mypermissions.selected': '選んだ対象の権限',
    'mypermissions.columns': 'カラムの権限',
    'mypermissions.col.target': '対象',
    'mypermissions.col.main': '主権限',
    'mypermissions.col.create': 'CREATE',
    'mypermissions.col.delete': 'DELETE',
    'mypermissions.col.menu': '業務のメニュー',
    'mypermissions.col.column': 'カラム',
    'mypermissions.main.READ': 'READ（見られる・直せない）',
    'mypermissions.main.FULL': 'FULL（見られる・直せる）',
    'mypermissions.main.NONE': 'NONE（見られない）',
    'mypermissions.yes': '可',
    'mypermissions.no': '不可',
    'mypermissions.menuShown': '出る',
    'mypermissions.menuHidden': '出ない',
    'mypermissions.noWorkRole': '作業ロールがありません。すべて見られません（NONE・不可）。',
    'mypermissions.empty': '対象がありません。',
    'mypermissions.choose': '左の木から対象を選んでください。',
    'mypermissions.noColumns': 'カラムがありません。',
    'mypermissions.loading': '読み込んでいます',
    'mypermissions.failed': '読み込めませんでした。',
    'mypermissions.retry': 'もう一度',
    'tree.expand': '{{label}}を開く',
    'tree.collapse': '{{label}}を閉じる',
    'tree.noChildren': '子がありません',
    'tree.childrenOf': '{{label}}の子',
  },
  en: {
    'mypermissions.heading': 'My permissions',
    'mypermissions.workRole': 'Current work role: {{name}}',
    'mypermissions.tree': 'Targets of my permissions',
    'mypermissions.selected': 'Permissions of the selected target',
    'mypermissions.columns': 'Column permissions',
    'mypermissions.col.target': 'Target',
    'mypermissions.col.main': 'Main permission',
    'mypermissions.col.create': 'CREATE',
    'mypermissions.col.delete': 'DELETE',
    'mypermissions.col.menu': 'Business menu',
    'mypermissions.col.column': 'Column',
    'mypermissions.main.READ': 'READ (can view, cannot edit)',
    'mypermissions.main.FULL': 'FULL (can view and edit)',
    'mypermissions.main.NONE': 'NONE (cannot view)',
    'mypermissions.yes': 'Allowed',
    'mypermissions.no': 'Not allowed',
    'mypermissions.menuShown': 'Shown',
    'mypermissions.menuHidden': 'Not shown',
    'mypermissions.noWorkRole':
      'You have no work role. You cannot view anything (NONE, not allowed).',
    'mypermissions.empty': 'There are no targets.',
    'mypermissions.choose': 'Choose a target from the tree on the left.',
    'mypermissions.noColumns': 'There are no columns.',
    'mypermissions.loading': 'Loading',
    'mypermissions.failed': 'Could not load.',
    'mypermissions.retry': 'Try again',
    'tree.expand': 'Expand {{label}}',
    'tree.collapse': 'Collapse {{label}}',
    'tree.noChildren': 'No children',
    'tree.childrenOf': 'Children of {{label}}',
  },
}
