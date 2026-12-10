# RequestEdgesIT

- 対象: `backend/src/test/java/cherry/mastersmith/common/web/RequestEdgesIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: H2 メモリDB・実際の HTTP 待ち受けで Spring Boot を起こし、利用者を作ってログインして要求を送る）
- 対象クラス: `cherry.mastersmith.common.web.RequestBodyLimitFilter`、`cherry.mastersmith.common.error.ApiExceptionHandler`・`ProblemsController`
- 仕様メモ: 要求の本文の上限（SEC-014。既定 1MB）は Content-Length の無い本文（chunked）でも読んだ量を数え、超えた時点で 413 にする。共通の誤りの応答（ERR）: 許されないメソッドは METHOD_NOT_ALLOWED、JSON でない Content-Type は UNSUPPORTED_MEDIA_TYPE、壊れた JSON は MALFORMED_REQUEST、問い合わせ・パスの値の型の誤りは 400、存在しない API は（認証済みなら）404（PLT-005）。補助: `ApiTestBase.loginNew(prefix, admin)`（利用者を作ってログインし、アクセストークンを返す）、`call(...)`、`chunked(path, token, body)`（長さを付けずに POST する）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[認証]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 一般の利用者でログイン済み | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 管理者でログイン済み |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |
| IN | IN-1.3 | └ 未認証 |  |  |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-2 | **[要求]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ POST /api/me/password・長さの無い本文（chunked）・約 1.1MB | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ POST /api/me/password・長さの無い本文（chunked）・{} |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ DELETE /api/me/preferences（許されないメソッド） |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ PUT /api/me/preferences・Content-Type: text/plain |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.5 | └ PUT /api/me/preferences・壊れた JSON（{"x":） |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.6 | └ GET /api/admin/users?page=x（ページが数でない） |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.7 | └ GET /api/admin/users/abc/roles（パスの ID が数でない） |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.8 | └ GET /api/no-such（存在しない API） |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.9 | └ GET /api/problems/no-such（未知の slug） |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.10 | └ GET /api/problems/validation-failed?lang=en（余計な問い合わせ付き） |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[状態コード]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1.2 | └ 400 |  | ◯ |  |  | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-1.3 | └ 404 |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-1.4 | └ 413 | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 405 |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ 415 |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2 | **[応答の code]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ METHOD_NOT_ALLOWED |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ UNSUPPORTED_MEDIA_TYPE |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.3 | └ MALFORMED_REQUEST |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.4 | └ VALIDATION_FAILED |  | ◯ |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-2.5 | └ NOT_FOUND |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-2.6 | └ PAYLOAD_TOO_LARGE | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ VALIDATION_FAILED（説明の本文の code） |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `chunkedBodiesAreCountedAgainstTheLimit（約 1.1MB）` — 長さの無い本文も上限を超えれば 413
- C02: `chunkedBodiesAreCountedAgainstTheLimit（{}）` — 対照: 小さい本文は上限を通り、入力の検証で 400
- C03: `commonErrorResponses（DELETE）` — 許されないメソッド
- C04: `commonErrorResponses（text/plain）` — JSON でない Content-Type
- C05: `commonErrorResponses（壊れた JSON）` — JSON として読めない本文
- C06: `commonErrorResponses（page=x）` — 問い合わせの型の誤り
- C07: `commonErrorResponses（/users/abc/roles）` — パスの値の型の誤り
- C08: `commonErrorResponses（/api/no-such）` — 認証済みなら存在しない API は 404
- C09: `commonErrorResponses（/api/problems/no-such）` — 未知の問題の種類は 404
- C10: `commonErrorResponses（?lang=en）` — 余計な問い合わせがあっても説明は返す

## 3. 変換メモ・抜け漏れ/要確認事項

- `chunkedBodiesAreCountedAgainstTheLimit` は2つの要求を2列に、`commonErrorResponses` は8つの要求を8列（C03〜C10）に分けた。
- もとは C03〜C05 が code だけ、C01・C02・C06〜C10 が状態コードだけを見ていた。誤りの応答は、補助の `assertProblem` で状態コードと code の両方を確かめるように直した（C01〜C09）。C10 は誤りの応答ではないが、説明の本文の code も確かめるようにした。
- C02 の {} が 400 になるのは、本文が上限の内で読まれ、入力の検証（現在のパスワードの必須など）で VALIDATION_FAILED になるため（`MeController.changePassword`）。
- C01 の上限の 1MB は application.yaml の既定値で、テストの中で設定はしていない。
- C10 は ?lang=en を付けているが、言語が英語になるか（または無視されるか）は確認していない。
