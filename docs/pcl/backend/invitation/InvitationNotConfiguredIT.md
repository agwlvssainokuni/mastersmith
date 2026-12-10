# InvitationNotConfiguredIT

- 対象: `backend/src/test/java/cherry/mastersmith/invitation/InvitationNotConfiguredIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`：Spring Boot をランダムポートで起動し、組み込み H2（メモリ）に実 HTTP で API を呼ぶ。ベース URL・SMTP を設定しない）
- 対象クラス: `cherry.mastersmith.invitation.InvitationController`・`InvitationService`・`InvitationSettings`
- 仕様メモ: ベース URL とメール（SMTP）が設定されていないと招待を使えない（USR-016・USR-020）。招待の作成・再送は `INVITATION_NOT_CONFIGURED`（503）と使えない理由の一覧を返し、一覧は読めて `invitationEnabled` が false。補助：`ApiTestBase`（`loginNew`・`call`・`json`）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |
| IN | IN-1.1 | └ ベース URL・SMTP が設定されていない環境で、管理者でログイン | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[操作]** |  |  |  |  |
| IN | IN-2.1 | └ 招待の作成（正しいメールアドレス・言語 ja） | ◯ |  |  |  |
| IN | IN-2.2 | └ 招待の作成（メールアドレスが空） |  | ◯ |  |  |
| IN | IN-2.3 | └ 招待の再送（ID 999999） |  |  | ◯ |  |
| IN | IN-2.4 | └ 招待の一覧 |  |  |  | ◯ |
| OU | OU-1 | **[状態コード]** |  |  |  |  |
| OU | OU-1.1 | └ 503 を返す | ◯ |  | ◯ |  |
| OU | OU-1.2 | └ 400 を返す |  | ◯ |  |  |
| OU | OU-1.3 | └ 200 を返す |  |  |  | ◯ |
| OU | OU-2 | **[応答の中身]** |  |  |  |  |
| OU | OU-2.1 | └ code `INVITATION_NOT_CONFIGURED` | ◯ |  | ◯ |  |
| OU | OU-2.2 | └ unavailableReasons が ["BASE_URL_NOT_CONFIGURED","SMTP_NOT_CONFIGURED"] | ◯ |  |  |  |
| OU | OU-2.3 | └ invitationEnabled が false |  |  |  | ◯ |
| OU | OU-2.4 | └ code `VALIDATION_FAILED`・fieldErrors が email REQUIRED の1件 |  | ◯ |  |  |
| OU | OU-3 | **[内部DB]** |  |  |  |  |
| OU | OU-3.1 | └ そのメールアドレスの招待の行が無い | ◯ |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `invitationIsUnavailableWithoutBaseUrlAndMail`（作成）— 503 と使えない理由、招待は作られない
- C02: `invitationIsUnavailableWithoutBaseUrlAndMail`（メールアドレスが空）— 400・VALIDATION_FAILED と email REQUIRED
- C03: `invitationIsUnavailableWithoutBaseUrlAndMail`（再送）— 503・INVITATION_NOT_CONFIGURED
- C04: `invitationIsUnavailableWithoutBaseUrlAndMail`（一覧）— 200 と invitationEnabled false

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 1 ／ 列 4。呼ぶ API ごとに確かめることが違うので4列に分けた。
- C02 は入力誤り（400・VALIDATION_FAILED・email REQUIRED）が設定の判定より先に返ることを示す（直した: 以前は 400 だけを見ていた）。
- C03 は存在しない ID（999999）でも 503・INVITATION_NOT_CONFIGURED で、存在の確認より設定の判定が先と読める（直した: code を足した）。理由の一覧は確かめていない。
- 直した: C01 で招待の行が作られないことを確かめる。監査は確かめていない。管理者でない利用者の拒否は `InvitationApiIT` が受け持つ。
