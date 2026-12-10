# BusinessTargetUnavailableIT

- 対象: `backend/src/test/java/cherry/mastersmith/business/BusinessTargetUnavailableIT.java`
- 種別: 結合テスト（`@Nested` の2クラスがそれぞれ `@WebIntegrationTest` で Spring Boot を起こし、HTTP で API を呼ぶ。対象DB のコンテナは使わない）
- 対象クラス: `cherry.mastersmith.business.BusinessReadController`・`BusinessReadService`、`cherry.mastersmith.business.BusinessWriteController`・`BusinessWriteService`、`cherry.mastersmith.common.web.RequestBodyLimitFilter`
- 仕様メモ: 対象DB に接続できないときの読み取り（BIZ-007・BIZ-015・BIZ-017）。対象DB が未設定でも、定義の API は内部DB の DSL と権限だけで答え（`writeConfigured` false、操作は LIST・DETAIL のみ）、一覧・詳細は 503 `BUSINESS_TARGET_DB_UNAVAILABLE`。書き込みの資格情報が無いと行の作成は `BUSINESS_WRITE_NOT_CONFIGURED`。表の読み取りの API の本文の上限は 65,536 バイト（`RequestBodyLimitFilter.TABLE_READ_LIMIT`。上限ちょうどは受け付け、超えれば 413）。接続できないときの応答に、接続の資格情報やホストを漏らさない。共通の土台 `Base`（`ApiTestBase` の子）は、`TestDsl.sample()` の DSL を当て、`sales` スキーマに FULL・作成可・削除可の権限を持つ利用者を作ってログインする。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[対象DB の設定]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 未設定（`NotConfigured`） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| IN | IN-1.2 | └ 設定あり・接続できない（127.0.0.1:1、接続の締め切り 500ms。`Unreachable`） |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[利用者・権限（DSL は `TestDsl.sample()`、スキーマ `sales`）]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ `sales` に FULL・作成可・削除可の利用者 | ◯ | ◯ | ◯ | ◯ |  | ◯ |  | ◯ | ◯ |
| IN | IN-2.2 | └ `sales` に FULL・作成不可・削除不可の利用者 |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ 未認証（トークンなし） |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3 | **[呼ぶ API]** |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 定義（`POST /api/tables/definition`） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 一覧（`POST /api/tables/rows/search`） |  | ◯ |  |  |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-3.3 | └ 詳細（`POST /api/tables/rows/get`） |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.4 | └ 行の作成（`POST /api/tables/rows`、定義の ID つき） |  |  |  | ◯ | ◯ |  |  |  |  |
| IN | IN-4 | **[要求の内容]** |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 型・長さ・パターンに合わない値（`dept_code` に小文字 50字） |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-4.2 | └ 値なし（`values` が空） |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4.3 | └ 本文が 65,536 字ちょうど |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.4 | └ 本文が 65,536 字を超える |  |  |  |  |  | ◯ | ◯ |  |  |
| OU | OU-1 | **[HTTP 状態]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 401 |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-1.3 | └ 403 |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.4 | └ 409 |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.5 | └ 413（本文の上限を超えた） |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.6 | └ 503（上限ちょうどは受け付けて、接続できないところまで進む） |  | ◯ | ◯ |  |  |  |  | ◯ | ◯ |
| OU | OU-2 | **[エラーの code]** |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `AUTHENTICATION_REQUIRED` |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.2 | └ `PAYLOAD_TOO_LARGE` |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.3 | └ `BUSINESS_TARGET_DB_UNAVAILABLE` |  | ◯ | ◯ |  |  |  |  | ◯ | ◯ |
| OU | OU-2.4 | └ `BUSINESS_WRITE_NOT_CONFIGURED`（値の検査より先） |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.5 | └ `ACCESS_DENIED`（作成の権限の確認が、書き込みの設定の確認より先） |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-3 | **[定義の内容]** |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ `writeConfigured` が false | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ `operations` が `[LIST, DETAIL]`（作成・更新・削除を出さない） | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[応答の本文]** |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 接続の資格情報（`SECRET` を含む値）と接続先のホスト（127.0.0.1）を含まない |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `NotConfigured.definitionWorksButListIsUnavailable（定義）` — 未設定でも定義は 200、書き込み不可・LIST/DETAIL のみ
- C02: `NotConfigured.definitionWorksButListIsUnavailable（一覧）` — 一覧は 503 `BUSINESS_TARGET_DB_UNAVAILABLE`
- C03: `NotConfigured.definitionWorksButListIsUnavailable（詳細）` — 詳細も 503 `BUSINESS_TARGET_DB_UNAVAILABLE`
- C04: `NotConfigured.writeNotConfigured（作成の権限あり）` — 不正な値でも 409 `BUSINESS_WRITE_NOT_CONFIGURED`
- C05: `NotConfigured.writeNotConfigured（作成の権限なしの別の利用者）` — 403 `ACCESS_DENIED`
- C06: `NotConfigured.bodyLimit（上限超え・認証あり）` — 413 `PAYLOAD_TOO_LARGE`
- C07: `NotConfigured.bodyLimit（上限超え・認証なし）` — 認証が先で 401 `AUTHENTICATION_REQUIRED`
- C08: `NotConfigured.bodyLimit（上限ちょうど）` — 受け付けて 503 `BUSINESS_TARGET_DB_UNAVAILABLE` まで進む
- C09: `Unreachable.unavailableWithoutLeakingCredentials` — 接続できず 503、資格情報・ホストを漏らさない

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4件（`NotConfigured` に 3件、`Unreachable` に 1件）。1つのメソッドの中で別の API・別の利用者・別の本文の大きさを確かめているものは列に分けた（`definitionWorksButListIsUnavailable` 3列、`writeNotConfigured` 2列、`bodyLimit` 3列、`unavailableWithoutLeakingCredentials` 1列、計 9列）。
- C04 の値（`dept_code` に小文字 `x` を 50字）は DSL の maxLength 10・パターン `^[A-Z0-9]+$` のどちらにも合わないので、書き込みの設定の確認が値の検査より先に行われることを確かめている、と読んだ。
- 誤りの応答は、HTTP 状態と code の両方を確かめる（`Base` の補助の `problem` は「状態 code」の形の文字を返す）。以前は C04・C05 が code だけ、C03・C06〜C08 が状態だけだったのを直した。
- C05 の作成不可の利用者は自分の役割の ID を `workRoleId` に入れて送っている。
- C07 は認証の確認が本文の上限の確認より先であることを示す。
- 各テストの後に、適用した DSL を消して読み直す（`Base` の `@AfterEach`。`NotConfigured` はほかの結合テストと同じ Spring の文脈を使うため、DSL を残さない）。後始末で、確認事項ではない。
- 未網羅: 接続できない（`Unreachable`）ときの詳細・書き込みの API、未設定のときの更新・削除の API、本文の上限の書き込みの API（4 MiB）は `BusinessWritePostgresIT` の `largeBodyLimit` の分担。

