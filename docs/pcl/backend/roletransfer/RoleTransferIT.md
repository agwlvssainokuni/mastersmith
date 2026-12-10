# RoleTransferIT

- 対象: `backend/src/test/java/cherry/mastersmith/roletransfer/RoleTransferIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`：Spring Boot をランダムポートで起動し、組み込み H2（メモリ）に実 HTTP で API を呼ぶ。`@TestPropertySource` の `mastersmith.test.isolated-context=role-transfer` で、ほかのテストと分けた専用の Spring の文脈（別の H2）で動かす）
- 対象クラス: `cherry.mastersmith.roletransfer.RoleTransferController`・`RoleTransferService`・`TransferExporter`・`TransferParser`
- 仕様メモ: 権限の受け渡し（ROLE-090〜096。管理者だけ）。書き出し（export）はロールと明示の設定を YAML の添付ファイル `role-permissions.yaml` で返す（ROLE-091）。確かめ（check）は YAML（`Content-Type: application/yaml`）を受けてロールごとの処理（CREATE／REPLACE）と追加・変更の件数、今の DSL に無い対象の数、ファイルに無いロール（untouchedRoles）、指紋（fingerprint）を返す。適用（apply）は指紋をヘッダー `X-Role-Transfer-Fingerprint`（小文字の 16 進 64 桁）で受け、確かめの後に状態が変わっていれば `ROLE_TRANSFER_STALE`（409）。同じ DSL を適用し直しただけでも指紋は変わる（ROLE-095 AC3）。適用の成否は監査 `ROLE_TRANSFER_APPLIED`。各テストの前にロール・権限・割り当てを全部消し、サンプル DSL を適用して管理者でログイン、後で DSL を消す。補助：テスト内の `yaml`（YAML 本文と指紋のヘッダーを付けて POST）、`ApiTestBase`、`TestDsl`。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ サンプル DSL 適用中・管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ ロール「営業」（sales に READ・作成 false）と設定の無いロール「true」がある | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ DSL 未適用（DSL を消した後） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.4 | └ 管理者でない利用者でログイン |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |
| IN | IN-1.5 | └ 認証なし |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[書き出し・確かめ]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 書き出し（GET export） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ |
| IN | IN-2.2 | └ 書き出したファイルをそのまま確かめ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 「営業」の sales を FULL・dept_mst を READ にし、前後に空白の付いた新しいロール「 新規 」（DSL に無い OLD に READ）を加えたファイルを確かめ |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ version 2 のファイルを確かめ |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ Content-Type が application/json で確かめ |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.6 | └ 5,242,881 バイトの本文で確かめ |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.7 | └ 正しいファイル（roles 空）を確かめ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.8 | └ 新しいロール「管理外」を加える正しいファイルを確かめ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3 | **[適用（POST apply）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 書き出したそのままのファイルと、その確かめの指紋 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 変更したファイルと、その確かめの指紋 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 適用済みの後に同じファイルと同じ指紋 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ 確かめの後に同じ DSL を適用し直してから、その指紋で適用 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.5 | └ 指紋のヘッダーなし |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.6 | └ 指紋が大文字の A の 64 文字 |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.7 | └ 「管理外」を加えるファイルと、管理者が確かめて得た正しい指紋 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[書き出しの結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ Content-Disposition が attachment; filename="role-permissions.yaml" | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 本文が version 1 の YAML で、「営業」の設定と、引用符で囲んだ "true": {} を含む | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[確かめの結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 1件目のロールの action が REPLACE・untouchedRoles が0件 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ 2件目：name が前後の空白を除いた「新規」・action CREATE・notInDsl 1 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ 1件目：roleId が「営業」・added 1・changed 1 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ untouchedRoles が ["true"] |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ 400・code `ROLE_TRANSFER_INVALID`・errors[0].reason が UNSUPPORTED_VERSION |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ 415・code `UNSUPPORTED_MEDIA_TYPE` |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.7 | └ 413・code `PAYLOAD_TOO_LARGE` |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.8 | └ 409・code `DSL_NOT_APPLIED` |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-3 | **[適用の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 409・code `ROLE_NO_CHANGE` |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 200・本文 {"created":1,"replaced":1} |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ 409・code `ROLE_TRANSFER_STALE` |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.4 | └ 最新の監査 ROLE_TRANSFER_APPLIED：failure_reason ROLE_TRANSFER_STALE・detail に fileSha256 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.5 | └ 400・code `VALIDATION_FAILED`・fieldErrors X-Role-Transfer-Fingerprint REQUIRED |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-3.6 | └ 400・code `VALIDATION_FAILED`・fieldErrors X-Role-Transfer-Fingerprint INVALID_VALUE |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.7 | └ 最新の監査 ROLE_TRANSFER_APPLIED の failure_reason が NO_CHANGE |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.8 | └ 最新の監査 ROLE_TRANSFER_APPLIED：result SUCCESS・failure_reason なし・detail に fileSha256 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.9 | └ 「営業」の設定がちょうど sales（FULL）・sales.dept_mst（READ）で、作成の指定は消える |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.10 | └ ロール「新規」が作られ、設定が OLD（READ）だけ |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[拒否]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 403・code `ACCESS_DENIED` |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |
| OU | OU-4.2 | └ ロール「管理外」が作られない |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-4.3 | └ 401・code `AUTHENTICATION_REQUIRED` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `exportCheckAndApply`（書き出し）— 添付ファイル名と YAML の中身
- C02: `exportCheckAndApply`（書き出したファイルの確かめ）— REPLACE・untouchedRoles なし
- C03: `exportCheckAndApply`（変化の無い適用）— 409・ROLE_NO_CHANGE と失敗の監査 NO_CHANGE
- C04: `exportCheckAndApply`（変更したファイルの確かめ）— CREATE／REPLACE と件数・untouchedRoles
- C05: `exportCheckAndApply`（適用）— 200 と作成・置き換えの件数、成功の監査、適用後の設定
- C06: `exportCheckAndApply`（同じ指紋で再適用＋監査）— 409・STALE と失敗の監査
- C07: `reapplyingSameDslMakesFingerprintStale` — 同じ DSL の再適用で指紋が古くなる（409）
- C08: `rejectsBadRequests`（指紋なし）— 400・REQUIRED
- C09: `rejectsBadRequests`（指紋が大文字）— 400・INVALID_VALUE
- C10: `rejectsBadRequests`（version 2）— ROLE_TRANSFER_INVALID
- C11: `rejectsBadRequests`（JSON で送る）— 415・UNSUPPORTED_MEDIA_TYPE
- C12: `rejectsBadRequests`（大きすぎる本文）— 413・PAYLOAD_TOO_LARGE
- C13: `rejectsBadRequests`（DSL 未適用）— 409・DSL_NOT_APPLIED
- C14: `nonAdminCannotTransfer`（書き出し）— 403
- C15: `nonAdminCannotTransfer`（確かめ）— 403
- C16: `nonAdminCannotTransfer`（正しい指紋での適用）— 403、ロールは作られない
- C17: `nonAdminCannotTransfer`（未認証の書き出し）— 401

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4 ／ 列 17。`exportCheckAndApply`・`rejectsBadRequests`・`nonAdminCannotTransfer` は一連の手順だが、assert のまとまりごとに列に分け、引き継ぐ状態は IN の「前提」行と操作の行（「適用済みの後に」など）で表した。
- C06 の監査の確認はテスト末尾にあるが、直前の古い指紋での適用の結果なので C06 に入れた。
- 直した: 成功した適用（C05）の監査と適用後の内部DB の中身（「営業」の設定の置き換えで、ファイルに書かない作成の指定が消えること・「新規」の作成と DSL に無い OLD の設定）、C03 の失敗の監査、C03・C06・C08・C09・C11〜C13 の状態コードと code の両方、管理者でない利用者・未認証での受け渡しの API の拒否（C14〜C17）。
- C04 の changed=1 は sales の主権限 READ→FULL を数えたと読める。
- 各テストの前にロール・権限・割り当て・作業ロールの選択を全部消す（書き出しが全部のロールを出し、untouchedRoles が全部のロールを並べるため）。直した: もとはほかのテストクラスと同じ Spring の文脈（同じ内部DB）を使い、ほかのクラスのロールも消えて実行の順によっては影響しえた。`@TestPropertySource(properties = "mastersmith.test.isolated-context=role-transfer")` で専用の文脈（別の H2）で動かすようにしたので、消すのはこのクラスの内部DB だけになった。
