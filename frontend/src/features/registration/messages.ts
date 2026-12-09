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

/** 登録（招待から）の文言。 */
export const registrationMessages = {
  ja: {
    'registration.heading': '登録を完了する',
    'registration.loggedIn': 'ログインしたままです。登録を続けるには、ログアウトしてください。',
    'registration.backHome': 'ホームへ戻る',
    'registration.logoutContinue': 'ログアウトして続ける',
    'registration.loggingOut': 'ログアウトしています',
    'registration.checking': 'リンクを確かめています',
    'registration.loadFailed': '読み込めませんでした。しばらくしてから、もう一度お試しください。',
    'registration.reload': 'もう一度読み込む',
    'registration.invalidLink':
      'このリンクは使えません。いちばん新しい招待メールのリンクを使うか、招待した管理者に招待の送り直しを依頼してください。',
    'registration.toLogin': 'ログインの画面へ',
    'registration.email': 'メールアドレス（ログインに使います）',
    'registration.displayName': '氏名',
    'registration.displayNameHelp': 'そのままでも登録できます',
    'registration.password': 'パスワード',
    'registration.passwordHelp': '12 文字以上',
    'registration.confirmation': 'パスワード（確かめ）',
    'registration.displaySettings': '表示の設定',
    'registration.language': '言語',
    'registration.theme': 'テーマ',
    'registration.fontSize': '文字の大きさ',
    'registration.submit': '登録を完了する',
    'registration.submitting': '登録しています',
    'registration.validationFailed':
      '入力を確かめてください。直しても登録できないときは、招待した管理者に連絡してください。',
    'registration.failed': '登録できませんでした。しばらくしてから、もう一度お試しください。',
    'registration.error.name.required': '氏名を入力してください',
    'registration.error.name.tooLong': '氏名は 254 文字以内で入力してください',
    'registration.error.name.invalidChar':
      '氏名に使えない文字（改行・タブ・見えない文字など）が含まれています',
    'registration.error.password.required': 'パスワードを入力してください',
    'registration.error.password.tooShort': 'パスワードは 12 文字以上で入力してください',
    'registration.error.password.tooLong': '長すぎます（半角で 72 文字、全角でおよそ 24 文字まで）',
    'registration.error.confirmation.required':
      '確かめのため、同じパスワードをもう一度入力してください',
    'registration.error.confirmation.mismatch': 'パスワードが一致しません',
  },
  en: {
    'registration.heading': 'Complete your registration',
    'registration.loggedIn': 'You are logged in. To continue the registration, log out.',
    'registration.backHome': 'Back to home',
    'registration.logoutContinue': 'Log out and continue',
    'registration.loggingOut': 'Logging out',
    'registration.checking': 'Checking your link',
    'registration.loadFailed': 'The page could not be loaded. Please try again later.',
    'registration.reload': 'Reload',
    'registration.invalidLink':
      'This link cannot be used. Use the link in the most recent invitation email, or ask the administrator who invited you to send the invitation again.',
    'registration.toLogin': 'Go to the login page',
    'registration.email': 'Email address (used to log in)',
    'registration.displayName': 'Name',
    'registration.displayNameHelp': 'You can register with it as is',
    'registration.password': 'Password',
    'registration.passwordHelp': 'At least 12 characters',
    'registration.confirmation': 'Password (confirmation)',
    'registration.displaySettings': 'Display settings',
    'registration.language': 'Language',
    'registration.theme': 'Theme',
    'registration.fontSize': 'Font size',
    'registration.submit': 'Complete registration',
    'registration.submitting': 'Registering',
    'registration.validationFailed':
      'Check your input. If you still cannot register after fixing it, contact the administrator who invited you.',
    'registration.failed': 'The registration failed. Please try again later.',
    'registration.error.name.required': 'Enter your name',
    'registration.error.name.tooLong': 'Enter a name of 254 characters or fewer',
    'registration.error.name.invalidChar':
      'The name contains characters that cannot be used (line breaks, tabs, invisible characters, and so on)',
    'registration.error.password.required': 'Enter a password',
    'registration.error.password.tooShort': 'Enter a password of at least 12 characters',
    'registration.error.password.tooLong':
      'Too long (up to 72 single-byte characters, or about 24 full-width characters)',
    'registration.error.confirmation.required': 'Enter the same password again to confirm it',
    'registration.error.confirmation.mismatch': 'The passwords do not match',
  },
}
