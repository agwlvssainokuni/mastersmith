# MailServiceIT

- 対象: `backend/src/test/java/cherry/mastersmith/mail/MailServiceIT.java`
- 種別: 結合テスト（Spring の文脈は起動しない。GreenMail の SMTP サーバー・閉じたポート・応答しないソケットへ実際に送る。`OutputCaptureExtension` で出力を取り込む）
- 対象クラス: `MailService`（`MailSettings`・`MailTemplates` と組み合わせる）
- 仕様メモ: メールを1通送る（USR-029・USR-030）。送信は1回だけで、失敗しても例外にせず `MailResult` で失敗の種類を返す（分類できない例外だけを外へ出す）。送る前の確認の順は、設定が CONFIGURED でなければ NOT_CONFIGURED、言語が `ja`・`en` 以外なら INVALID_INPUT、カタログに無いテンプレートなら TEMPLATE_ERROR、宛先や差し込む値の改行・宛先の形・差し込む値の過不足や空なら INVALID_INPUT。送信の例外は原因の連なりの型だけで、タイムアウトは TIMEOUT、認証の拒否などは REJECTED、ほかのメールの例外は CONNECTION_FAILED に分ける。失敗は警告のログにテンプレート・言語・失敗の種類だけを出し、宛先は出さない。テストの `service(...)` は host・port・タイムアウトを決め、差出人 `noreply@example.com` で設定済みの `MailService` を作る補助（指標の登録先は無し）。`values()` は `registrationUrl`・`validityHours` の2つをそろえた差し込む値。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[メールの設定と送り先]** | | | | | | | | |
| IN | IN-1.1 | └ 設定済み・送り先は待ち受けている SMTP（GreenMail） | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 設定済み・送り先のポートは閉じている（接続を拒む） | | | | | | ◯ | | |
| IN | IN-1.3 | └ 設定済み・送り先は接続を受けるが何も返さない（タイムアウト 500 ミリ秒） | | | | | | | ◯ | |
| IN | IN-1.4 | └ 未設定（host も from も無い） | | | | | | | | ◯ |
| IN | IN-1.5 | └ 設定済み・送り先は待ち受けるだけで接続を受け付けない口（タイムアウト 500 ミリ秒） |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-2 | **[テンプレートと言語]** | | | | | | | | |
| IN | IN-2.1 | └ `invitation`・`en` | ◯ | | | | | | | |
| IN | IN-2.2 | └ `invitation`・`ja` | | ◯ | | | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2.3 | └ `invitation`・扱わない言語 `fr` | | | ◯ | | | | | |
| IN | IN-2.4 | └ カタログに無いテンプレート `unknown`・`ja` | | | | ◯ | | | | |
| IN | IN-3 | **[宛先]** | | | | | | | | |
| IN | IN-3.1 | └ 正しいアドレス | ◯ | | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-3.2 | └ 改行と `Bcc:` のヘッダーを続けたアドレス | | ◯ | | | | | | |
| IN | IN-4 | **[差し込む値]** | | | | | | | | |
| IN | IN-4.1 | └ `registrationUrl` と `validityHours` がそろう | ◯ | ◯ | ◯ | ◯ | | ◯ | ◯ | ◯ |
| IN | IN-4.2 | └ `registrationUrl` だけ（`validityHours` が足りない） | | | | | ◯ | | | |
| OU | OU-1 | **[送信の結果（MailResult）]** | | | | | | | | |
| OU | OU-1.1 | └ 送れた（`sent()` が true） | ◯ | | | | | | | |
| OU | OU-1.2 | └ 失敗の種類 INVALID_INPUT | | ◯ | ◯ | | ◯ | | | |
| OU | OU-1.3 | └ 失敗の種類 TEMPLATE_ERROR | | | | ◯ | | | | |
| OU | OU-1.4 | └ 失敗の種類 CONNECTION_FAILED | | | | | | ◯ | | |
| OU | OU-1.5 | └ 失敗の種類 TIMEOUT | | | | | | | ◯ | |
| OU | OU-1.6 | └ 失敗の種類 NOT_CONFIGURED | | | | | | | | ◯ |
| OU | OU-2 | **[SMTP が受け取ったメール（GreenMail）]** | | | | | | | | |
| OU | OU-2.1 | └ ちょうど1通届く | ◯ | | | | | | | |
| OU | OU-2.2 | └ 件名は `Invitation to MasterSmith` | ◯ | | | | | | | |
| OU | OU-2.3 | └ Content-Type は `text/html` で始まる | ◯ | | | | | | | |
| OU | OU-2.4 | └ From に差出人名 `MasterSmith` と `noreply@example.com` を含む | ◯ | | | | | | | |
| OU | OU-2.5 | └ 1通も届かない | | ◯ | ◯ | ◯ | ◯ | | | |
| OU | OU-3 | **[ログ]** | | | | | | | | |
| OU | OU-3.1 | └ 失敗の種類 `CONNECTION_FAILED` を出す | | | | | | ◯ | | |
| OU | OU-3.2 | └ 宛先のアドレスを出さない | | | | | | ◯ | | |
| OU | OU-4 | **[送り先への接続]** |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 送り先の口に接続が来ない（送った後に accept が時間切れになる） |  | ◯ | ◯ | ◯ | ◯ |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `sendsHtmlMail` — 英語の招待メールを HTML で1通送る
- C02: `rejectsLineBreaksWithoutConnecting（宛先の改行）` — ヘッダーの差し込みを INVALID_INPUT にして送らない
- C03: `rejectsLineBreaksWithoutConnecting（言語 fr）` — 扱わない言語を INVALID_INPUT にして送らない
- C04: `rejectsLineBreaksWithoutConnecting（テンプレート unknown）` — カタログに無いテンプレートを TEMPLATE_ERROR にして送らない
- C05: `rejectsLineBreaksWithoutConnecting（差し込む値の不足）` — 値の過不足を INVALID_INPUT にして送らない
- C06: `connectionRefusedIsConnectionFailed` — 接続を拒まれたら CONNECTION_FAILED とし、ログに宛先を出さない
- C07: `silentServerIsTimeout` — 応答の無いサーバーは TIMEOUT
- C08: `notConfiguredDoesNotSend` — 未設定なら NOT_CONFIGURED

## 3. 変換メモ・抜け漏れ/要確認事項

- `rejectsLineBreaksWithoutConnecting` は入力の違う4回の送信なので4列（C02〜C05）に分けた。「1通も届かない」（OU-2.5）はテストの最後に4回分まとめて1回だけ確かめているため、4列すべての根拠にした。
- C02〜C05 は、もとは「GreenMail に届かない」ことだけで、テスト名の「接続しない」こと自体は確かめていなかった。送り先を待ち受けるだけで受け付けない口（`ServerSocket`）に替え、4回の送信の後に `accept` が時間切れになる（接続が来ていない）ことを確かめるように直した（IN-1.5・OU-4.1）。OU-4.1 も4回分まとめて1回だけ確かめるので、4列すべての根拠にした。OU-2.5（GreenMail に届かない）は残しているが、送り先を替えたので補助の確かめになっている。
- C08 は届かないことを確かめていない（確かめているのは失敗の種類だけ）。
- 失敗の種類 REJECTED（認証の拒否など）、分類できない例外を外へ出すこと、送信の時間の指標（`mastersmith.mail.send`）、送れたときの情報のログは確かめていない。
- C06 の出力の確認は標準出力と標準エラーの両方（`getAll()`）。テンプレート・言語のログの値は確かめていない。
- 日本語のメールを実際に送って届いた中身（件名・本文）は確かめていない（`MailTemplatesTest` が描いた本文を受け持つ）。
