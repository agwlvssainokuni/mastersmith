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

/** 利用者の招待の文言。 */
export const invitationMessages = {
  ja: {
    'invitation.heading': '利用者の招待',
    'invitation.invite': '招待する',
    'invitation.listHeading': '招待中の人',
    'invitation.loading': '招待中の人を読み込んでいます',
    'invitation.empty': '招待中の人はいません。『招待する』から招待できます。',
    'invitation.loadFailed': '招待中の人を読み込めませんでした。',
    'invitation.col.email': 'メールアドレス',
    'invitation.col.language': '言語',
    'invitation.col.invitedBy': '招待した管理者',
    'invitation.col.invitedAt': '招待した日時',
    'invitation.col.expiresAt': '有効期限',
    'invitation.col.sendResult': '送信の結果',
    'invitation.col.status': '状態',
    'invitation.unknownInviter': '（不明）',
    'invitation.sent': '送信済み',
    'invitation.failed': '送信に失敗',
    'invitation.valid': '期限内',
    'invitation.expired': '期限切れ',
    'invitation.resend': '送り直す',
    'invitation.resendFor': '{{email}} への招待を送り直す',
    'invitation.resending': '{{email}} への招待を送信しています',
    'invitation.cancel': '取り消す',
    'invitation.cancelFor': '{{email}} への招待を取り消す',
    'invitation.pageStatus':
      '{{from}}〜{{to}} 件目 / 全 {{total}} 件（{{page}} / {{pages}} ページ）',
    'invitation.unavailable.heading': '招待を使えません',
    'invitation.unavailable.one': '招待を使えません: {{reason}}',
    'invitation.unavailable.SMTP_NOT_CONFIGURED':
      'メールの送り先が設定されていません。運用者に設定を依頼してください。',
    'invitation.unavailable.BASE_URL_NOT_CONFIGURED':
      '招待のリンクに使うアプリの URL が設定されていません。運用者に設定を依頼してください。',
    'invitation.unavailable.unknown':
      '必要な設定が足りません。運用者に設定を確かめてもらってください。',
    'invitation.dialog.title': '利用者を招待する',
    'invitation.dialog.email': 'メールアドレス（必須）',
    'invitation.dialog.language': '招待メールの言語',
    'invitation.dialog.languageHelp': '初期値は自分の言語',
    'invitation.dialog.sending': '送信しています',
    'invitation.dialog.emailRequired': 'メールアドレスを入れてください。',
    'invitation.dialog.invalidEmail': 'メールアドレスの形式が正しくありません。',
    'invitation.dialog.registered': 'このメールアドレスの利用者はすでに登録されています。',
    'invitation.dialog.pending': 'すでに招待中です。一覧から送り直してください。',
    'invitation.dialog.showRow': '一覧でこの招待を見る',
    'invitation.done.sent': '招待を送りました',
    'invitation.done.failed':
      '招待は作りましたが、メールを送れませんでした。一覧から送り直せます。',
    'invitation.resent': '招待を送り直しました',
    'invitation.resentFailed':
      '招待を送り直しましたが、メールを送れませんでした。もう一度送り直せます。',
    'invitation.cancelDialog.title': '招待を取り消しますか',
    'invitation.cancelDialog.body':
      '{{email}} への招待を取り消します。取り消すと、招待メールのリンクは使えなくなります。',
    'invitation.cancelled': '招待を取り消しました',
    'invitation.error.INVITATION_NOT_FOUND':
      'この招待は見つかりません。ほかの管理者が取り消したか、登録が完了した可能性があります。',
    'invitation.error.client':
      '操作を受け付けられませんでした。画面を読み込み直してからやり直してください',
    'invitation.error.server': 'サーバーで問題が起きました。しばらくしてからやり直してください',
    'invitation.error.network':
      'サーバーにつながりませんでした。通信の状態を確かめてからやり直してください',
  },
  en: {
    'invitation.heading': 'User invitations',
    'invitation.invite': 'Invite',
    'invitation.listHeading': 'Pending invitations',
    'invitation.loading': 'Loading pending invitations',
    'invitation.empty': 'There are no pending invitations. Use "Invite" to invite someone.',
    'invitation.loadFailed': 'Could not load the pending invitations.',
    'invitation.col.email': 'Email address',
    'invitation.col.language': 'Language',
    'invitation.col.invitedBy': 'Invited by',
    'invitation.col.invitedAt': 'Invited at',
    'invitation.col.expiresAt': 'Expires at',
    'invitation.col.sendResult': 'Delivery',
    'invitation.col.status': 'Status',
    'invitation.unknownInviter': '(Unknown)',
    'invitation.sent': 'Sent',
    'invitation.failed': 'Failed to send',
    'invitation.valid': 'Valid',
    'invitation.expired': 'Expired',
    'invitation.resend': 'Resend',
    'invitation.resendFor': 'Resend the invitation to {{email}}',
    'invitation.resending': 'Sending the invitation to {{email}}',
    'invitation.cancel': 'Revoke',
    'invitation.cancelFor': 'Revoke the invitation to {{email}}',
    'invitation.pageStatus': '{{from}}–{{to}} of {{total}} (page {{page}} / {{pages}})',
    'invitation.unavailable.heading': 'Invitations are not available',
    'invitation.unavailable.one': 'Invitations are not available: {{reason}}',
    'invitation.unavailable.SMTP_NOT_CONFIGURED':
      'No mail server is configured. Ask an operator to configure it.',
    'invitation.unavailable.BASE_URL_NOT_CONFIGURED':
      'The application URL used in invitation links is not configured. Ask an operator to configure it.',
    'invitation.unavailable.unknown':
      'Required settings are missing. Ask an operator to check the settings.',
    'invitation.dialog.title': 'Invite a user',
    'invitation.dialog.email': 'Email address (required)',
    'invitation.dialog.language': 'Language of the invitation email',
    'invitation.dialog.languageHelp': 'Defaults to your language',
    'invitation.dialog.sending': 'Sending',
    'invitation.dialog.emailRequired': 'Enter an email address.',
    'invitation.dialog.invalidEmail': 'The email address is not in a valid format.',
    'invitation.dialog.registered': 'A user with this email address is already registered.',
    'invitation.dialog.pending': 'An invitation is already pending. Resend it from the list.',
    'invitation.dialog.showRow': 'Show this invitation in the list',
    'invitation.done.sent': 'Sent the invitation',
    'invitation.done.failed':
      'The invitation was created, but the email could not be sent. You can resend it from the list.',
    'invitation.resent': 'Resent the invitation',
    'invitation.resentFailed':
      'The invitation was resent, but the email could not be sent. You can resend it again.',
    'invitation.cancelDialog.title': 'Revoke this invitation?',
    'invitation.cancelDialog.body':
      'The invitation to {{email}} is revoked. The link in the invitation email can no longer be used.',
    'invitation.cancelled': 'Revoked the invitation',
    'invitation.error.INVITATION_NOT_FOUND':
      'This invitation was not found. Another administrator may have revoked it, or the registration may be complete.',
    'invitation.error.client': 'The operation was not accepted. Reload the page and try again',
    'invitation.error.server': 'A problem occurred on the server. Please try again later',
    'invitation.error.network': 'Could not reach the server. Check your connection and try again',
  },
}
