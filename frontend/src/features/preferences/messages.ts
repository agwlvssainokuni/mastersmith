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

/** プリファレンス・パスワードの変更の文言。 */
export const preferencesMessages = {
  ja: {
    'preferences.heading': 'プリファレンス',
    'preferences.loading': '読み込んでいます',
    'preferences.loadFailed': 'プリファレンスを読み込めませんでした。',
    'preferences.reload': 'もう一度読み込む',
    'preferences.displayName': '氏名',
    'preferences.language': '言語',
    'preferences.languageHelp': '保存すると切り替わります',
    'preferences.previewHelp': 'テーマと文字の大きさは選ぶと画面に反映されます',
    'preferences.theme': 'テーマ',
    'preferences.fontSize': '文字の大きさ',
    'preferences.timeZone': '表示のタイムゾーン',
    'preferences.timeZoneHelp': '管理の画面などの時刻を、このタイムゾーンで表示します',
    'preferences.timeZoneBrowser': 'ブラウザに合わせる',
    'preferences.timeZoneUnusable':
      '保存されているタイムゾーンを、今のブラウザでは扱えません。時刻はブラウザのタイムゾーンで表示しています。選び直すと置き換わります。',
    'preferences.revert': '元に戻す',
    'preferences.save': '保存する',
    'preferences.saving': '保存しています',
    'preferences.saved': '保存しました',
    'preferences.validationFailed': '入力を確かめてください。',
    'preferences.saveFailed': '保存できませんでした。しばらくしてから、もう一度お試しください。',
    'preferences.error.choice': '選択を確かめてください',
    'preferences.error.timeZone': 'タイムゾーンを選び直してください',
    'preferences.error.name.required': '氏名を入力してください',
    'preferences.error.name.tooLong': '氏名は 254 文字以内で入力してください',
    'preferences.error.name.invalidChar': '氏名に改行・タブや見えない文字は使えません',
    'preferences.password.heading': 'パスワードの変更',
    'preferences.password.current': '今のパスワード',
    'preferences.password.new': '新しいパスワード',
    'preferences.password.newHelp': '12 文字以上',
    'preferences.password.confirmation': '新しいパスワード（確かめ）',
    'preferences.password.submit': '変更する',
    'preferences.password.submitting': '変更しています',
    'preferences.password.changed': 'パスワードを変更しました',
    'preferences.password.currentMismatch': '今のパスワードが正しくありません',
    'preferences.password.failed':
      'パスワードを変更できませんでした。しばらくしてから、もう一度お試しください。',
    'preferences.password.error.current.required': '今のパスワードを入力してください',
    'preferences.password.error.new.required': '新しいパスワードを入力してください',
    'preferences.password.error.new.tooShort': '12 文字以上で入力してください',
    'preferences.password.error.new.tooLong':
      '長すぎます（半角で 72 文字、全角でおよそ 24 文字まで）',
    'preferences.password.error.confirmation.required':
      '確かめのため、新しいパスワードをもう一度入力してください',
    'preferences.password.error.confirmation.mismatch':
      '新しいパスワードと同じ値を入力してください',
    'preferences.error.field': '入力を確かめてください',
  },
  en: {
    'preferences.heading': 'Preferences',
    'preferences.loading': 'Loading',
    'preferences.loadFailed': 'Could not load your preferences.',
    'preferences.reload': 'Load again',
    'preferences.displayName': 'Name',
    'preferences.language': 'Language',
    'preferences.languageHelp': 'Applied when you save',
    'preferences.previewHelp':
      'The theme and the font size are applied to the screen when you choose them',
    'preferences.theme': 'Theme',
    'preferences.fontSize': 'Font size',
    'preferences.timeZone': 'Display time zone',
    'preferences.timeZoneHelp':
      'Times on the administration pages and elsewhere are shown in this time zone',
    'preferences.timeZoneBrowser': 'Match the browser',
    'preferences.timeZoneUnusable':
      'This browser cannot use the saved time zone. Times are shown in the browser time zone. Choosing again replaces it.',
    'preferences.revert': 'Revert',
    'preferences.save': 'Save',
    'preferences.saving': 'Saving',
    'preferences.saved': 'Saved',
    'preferences.validationFailed': 'Check your input.',
    'preferences.saveFailed': 'The preferences could not be saved. Please try again later.',
    'preferences.error.choice': 'Check the selection',
    'preferences.error.timeZone': 'Choose the time zone again',
    'preferences.error.name.required': 'Enter your name',
    'preferences.error.name.tooLong': 'Enter a name of 254 characters or fewer',
    'preferences.error.name.invalidChar':
      'The name cannot contain line breaks, tabs, or invisible characters',
    'preferences.password.heading': 'Change password',
    'preferences.password.current': 'Current password',
    'preferences.password.new': 'New password',
    'preferences.password.newHelp': 'At least 12 characters',
    'preferences.password.confirmation': 'New password (confirmation)',
    'preferences.password.submit': 'Change',
    'preferences.password.submitting': 'Changing',
    'preferences.password.changed': 'Your password has been changed',
    'preferences.password.currentMismatch': 'The current password is not correct',
    'preferences.password.failed': 'The password could not be changed. Please try again later.',
    'preferences.password.error.current.required': 'Enter your current password',
    'preferences.password.error.new.required': 'Enter a new password',
    'preferences.password.error.new.tooShort': 'Enter at least 12 characters',
    'preferences.password.error.new.tooLong':
      'Too long (up to 72 single-byte characters, or about 24 full-width characters)',
    'preferences.password.error.confirmation.required':
      'Enter the new password again to confirm it',
    'preferences.password.error.confirmation.mismatch': 'Enter the same value as the new password',
    'preferences.error.field': 'Check this field',
  },
}
