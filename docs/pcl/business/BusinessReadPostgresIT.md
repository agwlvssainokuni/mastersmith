# BusinessReadPostgresIT

- 対象: `backend/src/test/java/cherry/mastersmith/business/BusinessReadPostgresIT.java`
- 種別: 結合テスト（`@WebIntegrationTest` で Spring Boot を起こし、Testcontainers の PostgreSQL を対象DB にして HTTP で API を呼ぶ）
- 対象クラス: `cherry.mastersmith.business.BusinessReadController`・`BusinessReadService`、`cherry.mastersmith.business.DefinitionViews`・`TableContexts`・`RowValues`・`SqlDialect`
- 仕様メモ: PostgreSQL での業務データの読み取り（定義・一覧・詳細）。定義の API（BIZ-018・BIZ-019）は、権限の無いカラムを名も含めて出さず、masked（password）のカラムは印をつけ、ビューは LIST だけ、主キーの無い表は LIST・CREATE だけにする。定義の ID（DSL のハッシュと作業の役割）が今と違えば `definitionChanged` を true にする。一覧はページの size が 20・50・100 のどれか、page は 1〜1,000,000（`BusinessReadService.SIZES`・`MAX_PAGE`）。一覧の文字は 100字、詳細は 10,000字で切り詰める（`LIST_TRUNCATE`・`DETAIL_TRUNCATE`）。検索の値は 1,000字まで。DB の値が DSL の型で読めなければ要求全体を 409（BIZ-065・BIZ-017）。DSL は `backend/src/test/resources/cherry/mastersmith/business/biz-postgresql.yaml`（スキーマ `biz`。表 items・nopk・dup・v_items・ghost。ghost は DB に作らない）。`@BeforeEach` で DSL を当て、`biz` に FULL・作成可・削除可、`items.secret` に NONE の利用者を作ってログインする。items は 25行（id 1〜7 と 10〜27）。

## 1. マトリクス型PCL

### 1-1. 定義の API（definition）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[表]** |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `items`（`secret` は列の権限 NONE、`pw` は formPart password、`note`・`uid` は一覧に出さない） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |
| IN | IN-1.2 | └ ビュー `v_items` |  |  |  |  |  |  | ◯ |  |
| IN | IN-1.3 | └ 主キーの無い表 `nopk` |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[要求]** |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ schema・table だけ | ◯ | ◯ | ◯ |  |  |  | ◯ | ◯ |
| IN | IN-2.2 | └ `purpose` に決まりに無い値（小文字の `view`） |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ 定義の ID の `workRoleId` が自分の役割と違う |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.4 | └ 前に受け取ったのと同じ定義の ID |  |  |  |  |  | ◯ |  |  |
| OU | OU-1 | **[HTTP 状態]** |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ | ◯ | ◯ |  | ◯ | ◯ | ◯ | ◯ |
| OU | OU-1.2 | └ 400 `VALIDATION_FAILED`（`fieldErrors` なし・`definitionChanged` false） |  |  |  | ◯ |  |  |  |  |
| OU | OU-2 | **[定義の全体]** |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 応答に `secret` の名も値も含まない | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `definitionChanged` が false | ◯ |  |  |  |  | ◯ |  |  |
| OU | OU-2.3 | └ `definitionChanged` が true |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.4 | └ `definitionId.workRoleId` が自分の役割 | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `operations` が LIST・DETAIL・CREATE・UPDATE・DELETE、`restrictionReason` が null、`writeConfigured` が true | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ `primaryKeyColumns`・`rowLabelColumns` が `[id]` | ◯ |  |  |  |  |  |  |  |
| OU | OU-3 | **[一覧のカラム（`listColumns`）]** |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 並びが id・name・price・at・flag・status・pw・tt・meta（権限の無い secret、一覧に出さない note・uid を除く） |  | ◯ |  |  |  |  |  |  |
| OU | OU-3.2 | └ name の maxLength 200・minLength 2・hasPattern true・width 120・reference null |  | ◯ |  |  |  |  |  |  |
| OU | OU-3.3 | └ price の valueType DECIMAL・precision 10・max `99999.5`・min `0` |  | ◯ |  |  |  |  |  |  |
| OU | OU-3.4 | └ meta（json）の valueType OTHER・editableOnCreate false |  | ◯ |  |  |  |  |  |  |
| OU | OU-3.5 | └ pw の masked が true |  | ◯ |  |  |  |  |  |  |
| OU | OU-4 | **[検索項目・並び]** |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ `searchFields` が id:EQUALS・name:CONTAINS・price:RANGE・at:RANGE・flag:CHOICE・status:CHOICE・tt:EQUALS・uid:EQUALS（secret・pw・meta を除き、DSL の IN は CHOICE） |  |  | ◯ |  |  |  |  |  |
| OU | OU-4.2 | └ name の `defaultValue` が `初め` |  |  | ◯ |  |  |  |  |  |
| OU | OU-4.3 | └ price の `collapsed` が true |  |  | ◯ |  |  |  |  |  |
| OU | OU-4.4 | └ status の `options` が 2件、flag の `options` の先頭の値が `true` |  |  | ◯ |  |  |  |  |  |
| OU | OU-4.5 | └ `sortableColumns` が id・name・price・at・flag・tt（並べられない status、pw・meta を除く） |  |  | ◯ |  |  |  |  |  |
| OU | OU-4.6 | └ `defaultSort` が at の DESC |  |  | ◯ |  |  |  |  |  |
| OU | OU-5 | **[操作の制限]** |  |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ `restrictionReason` が VIEW、`operations` が `[LIST]` |  |  |  |  |  |  | ◯ |  |
| OU | OU-5.2 | └ `restrictionReason` が NO_PRIMARY_KEY、`operations` が `[LIST, CREATE]`、`rowLabelColumns` が空 |  |  |  |  |  |  |  | ◯ |

### 1-2. 表・認証・DSL の確認（tableChecks・definitionWithoutDsl）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C09 | C10 | C11 | C12 | C13 | C14 | C15 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[要求の誤り・前提の欠け]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ DSL に無い表（定義の API） | ◯ |  |  |  |  |  |  |
| IN | IN-1.2 | └ schema を省いた（一覧） |  | ◯ |  |  |  |  |  |
| IN | IN-1.3 | └ 表の権限が NONE（`dup` の一覧） |  |  | ◯ |  |  |  |  |
| IN | IN-1.4 | └ トークンなし（一覧） |  |  |  | ◯ |  |  |  |
| IN | IN-1.5 | └ DSL にあり対象DB に無い表（`ghost` の一覧） |  |  |  |  | ◯ |  |  |
| IN | IN-1.6 | └ ビューの詳細（key が文字 `bad`） |  |  |  |  |  | ◯ |  |
| IN | IN-1.7 | └ DSL が当たっていない（DSL を消してから一覧） |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[応答（HTTP 状態と code）]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 404 `BUSINESS_TABLE_NOT_FOUND` | ◯ | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ 403 `ACCESS_DENIED` |  |  | ◯ |  |  |  |  |
| OU | OU-1.3 | └ 401 `AUTHENTICATION_REQUIRED` |  |  |  | ◯ |  |  |  |
| OU | OU-1.4 | └ 409 `BUSINESS_TARGET_DB_MISMATCH` |  |  |  |  | ◯ |  |  |
| OU | OU-1.5 | └ 409 `BUSINESS_ROW_OPERATION_NOT_ALLOWED`（key の検査より先） |  |  |  |  |  | ◯ |  |
| OU | OU-1.6 | └ 404 `BUSINESS_DSL_NOT_APPLIED` |  |  |  |  |  |  | ◯ |

### 1-3. ページと値（searchPagesAndValues）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C16 | C17 | C18 | C19 | C20 | C21 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[ページ]** |  |  |  |  |  |  |
| IN | IN-1.1 | └ page 2・size 20・id の昇順 | ◯ |  |  |  |  |  |
| IN | IN-1.2 | └ page 3・size 20（データの無いページ） |  | ◯ |  |  |  |  |
| IN | IN-1.3 | └ page 2.0・size 50.0（小数点つきの整数） |  |  | ◯ |  |  |  |
| IN | IN-1.4 | └ page `"2"`・size `"50"`（数字だけの文字） |  |  |  | ◯ |  |  |
| IN | IN-2 | **[条件]** |  |  |  |  |  |  |
| IN | IN-2.1 | └ id = 1（各型の値・secret・pw・note を持つ行） |  |  |  |  | ◯ |  |
| IN | IN-2.2 | └ id = 7（名前が 101字） |  |  |  |  |  | ◯ |
| OU | OU-1 | **[ページ]** |  |  |  |  |  |  |
| OU | OU-1.1 | └ `total` が 25 | ◯ | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 5件（id 23〜27） | ◯ |  |  |  |  |  |
| OU | OU-1.3 | └ 0件 |  | ◯ |  |  |  |  |
| OU | OU-1.4 | └ `size` 50 として受ける |  |  | ◯ |  |  |  |
| OU | OU-1.5 | └ `page` 2 として受ける |  |  |  | ◯ |  |  |
| OU | OU-2 | **[行の値]** |  |  |  |  |  |  |
| OU | OU-2.1 | └ `key` が `{"id":"1"}`（文字） |  |  |  |  | ◯ |  |
| OU | OU-2.2 | └ price `1.50`、at は UTC の 6桁（`2026-01-01T00:00:00.000000+00:00`）、flag `true`、tt `10:00:00+05:45`、meta は JSON の文字 |  |  |  |  | ◯ |  |
| OU | OU-2.3 | └ `values` に pw（masked）・note（一覧に出さない）を含まない |  |  |  |  | ◯ |  |
| OU | OU-2.4 | └ 応答に secret・pw の値を含まない |  |  |  |  | ◯ |  |
| OU | OU-2.5 | └ 一覧の文字は 100字に切り詰め、`truncatedColumns` が `["name"]` |  |  |  |  |  | ◯ |

### 1-4. 検索の条件（searchConditions）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C22 | C23 | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[条件のカラム（演算子）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ name（CONTAINS） | ◯ | ◯ | ◯ |  |  |  |  |  |  |  | ◯ | ◯ |  |
| IN | IN-1.2 | └ price（RANGE） |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ status（IN・選択肢） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ at（RANGE・timestamptz） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.5 | └ tt（EQUALS・timetz） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.6 | └ uid（EQUALS・uuid・一覧に出さない） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.7 | └ flag（CHOICE） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.8 | └ 表名 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ `%` を含む（`50%`） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ `_` を含む（`a_b`） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ エスケープ文字 `!` |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 下限 10・上限 20 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 下限 20 だけ |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 空文字と `NEW` |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ 時差の違う同じ時点を下限・上限に（`+09:00` と `Z`） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.8 | └ 時差の違う同じ時刻（`04:15:00Z`） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.9 | └ UUID の文字 |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.10 | └ `["true"]` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.11 | └ 空文字 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.12 | └ SQL を含む値（`'; DROP TABLE biz.items; --`） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.13 | └ SQL を含む表名（`items"; --`） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| OU | OU-2 | **[結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 記号を文字どおりに扱った名前の1件だけ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `total` が 11（両端を含む） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `total` が 8 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ `total` が 1 |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-2.5 | └ `total` が 25（空の条件は無いものとする） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.6 | └ `total` が 0（値を SQL として解釈しない） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.7 | └ 404 `BUSINESS_TABLE_NOT_FOUND`（名を SQL として解釈しない） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

### 1-5. 検索の誤り（searchErrors）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C35 | C36 | C37 | C38 | C39 | C40 | C41 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[検索条件]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ RANGE の上下が逆（price 20〜10） | ◯ |  |  |  |  |  |  |
| IN | IN-1.2 | └ 選択肢に無い値（status `X`） | ◯ |  |  |  |  |  |  |
| IN | IN-1.3 | └ DSL に無いカラム（`no_such`） | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ 権限の無いカラム（`secret`） | ◯ |  |  |  |  |  |  |
| IN | IN-1.5 | └ 型に合わない値（id `1a`） | ◯ |  |  |  |  |  |  |
| IN | IN-1.6 | └ 1,001字の値（name） | ◯ |  |  |  |  |  |  |
| IN | IN-1.7 | └ 同じカラムの2つめの条件（price） | ◯ |  |  |  |  |  |  |
| IN | IN-1.8 | └ 1,000字の値（name。上限ちょうど） |  | ◯ |  |  |  |  |  |
| IN | IN-2 | **[ページ]** |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 不正な組（page 1,000,001・0・1.5、size 10・30・101 の 6組） |  |  | ◯ |  |  |  |  |
| IN | IN-2.2 | └ page 1,000,000・size 100（上限ちょうど） |  |  |  | ◯ |  |  |  |
| IN | IN-3 | **[並び]** |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ direction が小文字（`desc`） |  |  |  |  | ◯ |  |  |
| IN | IN-3.2 | └ masked のカラム（pw） |  |  |  |  |  | ◯ |  |
| IN | IN-3.3 | └ 権限の無いカラム（secret） |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 400 `VALIDATION_FAILED` | ◯ |  | ◯ |  | ◯ | ◯ | ◯ |
| OU | OU-1.2 | └ 200 |  | ◯ |  | ◯ |  |  |  |
| OU | OU-2 | **[`fieldErrors`（条件の順）]** |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ price の `RANGE_REVERSED` | ◯ |  |  |  |  |  |  |
| OU | OU-2.2 | └ status の `NOT_A_CHOICE` | ◯ |  |  |  |  |  |  |
| OU | OU-2.3 | └ field が空の `NOT_ALLOWED`（DSL に無い・権限の無いカラムの名を出さない） | ◯ |  |  |  |  |  | ◯ |
| OU | OU-2.4 | └ id の `INVALID_VALUE` | ◯ |  |  |  |  |  |  |
| OU | OU-2.5 | └ name の `INVALID_VALUE` | ◯ |  |  |  | ◯ |  |  |
| OU | OU-2.6 | └ price の `NOT_ALLOWED`（同じカラムの重複） | ◯ |  |  |  |  |  |  |
| OU | OU-2.7 | └ pw の `NOT_ALLOWED` |  |  |  |  |  | ◯ |  |
| OU | OU-2.8 | └ `fieldErrors` なし |  |  | ◯ |  |  |  |  |
| OU | OU-3 | **[そのほか]** |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ `definitionChanged` が false | ◯ |  |  |  |  |  |  |
| OU | OU-3.2 | └ `total` が 0 |  | ◯ |  |  |  |  |  |

### 1-6. 並び（sorting）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C42 | C43 | C44 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[並び・表]** |  |  |  |
| IN | IN-1.1 | └ name の降順・size 100 | ◯ |  |  |
| IN | IN-1.2 | └ 並びの指定なし（既定の並び）・size 100 |  | ◯ |  |
| IN | IN-1.3 | └ 主キーの無い表（`nopk`。行なし）の一覧 |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態]** |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ | ◯ | ◯ |
| OU | OU-2 | **[結果]** |  |  |  |
| OU | OU-2.1 | └ NULL が先頭、次が `yyy…` | ◯ |  |  |
| OU | OU-2.2 | └ at の降順で NULL が先、同じ値は主キーの昇順（2・3・4 で始まり 1 で終わる） |  | ◯ |  |
| OU | OU-2.3 | └ `total` が 0（主キーが無くても一覧できる） |  |  | ◯ |

### 1-7. 詳細（detail）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C45 | C46 | C47 | C48 | C49 | C50 | C51 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[key]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ id 1（note が 10,001字の行） | ◯ |  |  |  |  |  |  |
| IN | IN-1.2 | └ 空 |  | ◯ |  |  |  |  |  |
| IN | IN-1.3 | └ 主キーのほかに name・secret |  |  | ◯ |  |  |  |  |
| IN | IN-1.4 | └ 型に合わない値（`x`） |  |  |  | ◯ |  |  |  |
| IN | IN-1.5 | └ 存在しない値（999） |  |  |  |  | ◯ |  |  |
| IN | IN-1.6 | └ 重複した値（`dup` の k = 1） |  |  |  |  |  | ◯ |  |
| IN | IN-1.7 | └ int4 の範囲外（3000000000） |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[詳細の内容]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200、`key` が `{"id":"1"}` | ◯ |  |  |  |  |  |  |
| OU | OU-1.2 | └ 詳細の文字は 10,000字に切り詰め、`truncatedColumns` が `["note"]` | ◯ |  |  |  |  |  |  |
| OU | OU-1.3 | └ 一覧に出さない uid も詳細では返す | ◯ |  |  |  |  |  |  |
| OU | OU-1.4 | └ secret・pw の値を含まない | ◯ |  |  |  |  |  |  |
| OU | OU-2 | **[`fieldErrors`]** |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ id の `KEY_MISMATCH` |  | ◯ |  |  |  |  |  |
| OU | OU-2.2 | └ name の `KEY_MISMATCH` と field が空の `KEY_MISMATCH`（権限の無い secret の名を出さない） |  |  | ◯ |  |  |  |  |
| OU | OU-2.3 | └ id の `INVALID_VALUE` |  |  |  | ◯ |  |  | ◯ |
| OU | OU-3 | **[HTTP 状態と code]** |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 404 `BUSINESS_ROW_NOT_FOUND` |  |  |  |  | ◯ |  |  |
| OU | OU-3.2 | └ 409 `BUSINESS_ROW_NOT_UNIQUE` |  |  |  |  |  | ◯ |  |
| OU | OU-3.3 | └ 400 `VALIDATION_FAILED` |  | ◯ | ◯ | ◯ |  |  | ◯ |

### 1-8. 読めない値（unreadableStoredValueIsMismatch）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C52 | C53 | C54 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[DSL]** |  |  |  |
| IN | IN-1.1 | └ price の型を int4 に変えた DSL（DB は numeric(10,2)） | ◯ | ◯ | ◯ |
| IN | IN-2 | **[読む行]** |  |  |  |
| IN | IN-2.1 | └ 端数のある price（1.50）の行を一覧 | ◯ |  |  |
| IN | IN-2.2 | └ 同じ行を詳細 |  | ◯ |  |
| IN | IN-2.3 | └ 端数の無い price（10.00）の行を一覧 |  |  | ◯ |
| OU | OU-1 | **[応答]** |  |  |  |
| OU | OU-1.1 | └ 409 `BUSINESS_TARGET_DB_MISMATCH`（切り捨てず、要求全体を失敗にする） | ◯ | ◯ |  |
| OU | OU-1.2 | └ 200、price が `10`（整数として読める） |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `definition（items の定義の全体）` — 権限の無いカラムを出さず、操作・主キー・書き込みの設定を返す
- C02: `definition（items の listColumns）` — 一覧のカラムの並びと属性
- C03: `definition（items の searchFields・並び）` — 検索項目・並べられるカラム・既定の並び
- C04: `definition（purpose が不正）` — 400 VALIDATION_FAILED、fieldErrors なし
- C05: `definition（定義の ID の役割が違う）` — definitionChanged が true
- C06: `definition（同じ定義の ID）` — definitionChanged が false
- C07: `definition（ビュー v_items）` — VIEW・LIST のみ
- C08: `definition（主キーの無い nopk）` — NO_PRIMARY_KEY・LIST と CREATE
- C09: `tableChecks（DSL に無い表の定義）` — 404 BUSINESS_TABLE_NOT_FOUND
- C10: `tableChecks（schema なしの一覧）` — 404 BUSINESS_TABLE_NOT_FOUND
- C11: `tableChecks（権限 NONE の表）` — 403 ACCESS_DENIED
- C12: `tableChecks（トークンなし）` — 401 AUTHENTICATION_REQUIRED
- C13: `tableChecks（DB に無い表 ghost）` — 409 BUSINESS_TARGET_DB_MISMATCH
- C14: `tableChecks（ビューの詳細）` — 409 BUSINESS_ROW_OPERATION_NOT_ALLOWED
- C15: `definitionWithoutDsl` — DSL が無いと 404 BUSINESS_DSL_NOT_APPLIED
- C16: `searchPagesAndValues（page 2・size 20）` — 最後のページの 5件
- C17: `searchPagesAndValues（page 3・size 20）` — データの無いページは 0件、total は変わらない
- C18: `searchPagesAndValues（page 2.0・size 50.0）` — 小数点つきの整数を受ける
- C19: `searchPagesAndValues（page "2"・size "50"）` — 数字だけの文字を受ける（元のアプリに合わせる）
- C20: `searchPagesAndValues（id 1 の行の値）` — 各型の文字の形、masked・権限の無い値を出さない
- C21: `searchPagesAndValues（id 7 の長い名前）` — 100字で切り詰め
- C22: `searchConditions（name に 50%）` — `%` を文字どおりに
- C23: `searchConditions（name に a_b）` — `_` を文字どおりに
- C24: `searchConditions（name に !）` — エスケープ文字そのもの
- C25: `searchConditions（price 10〜20）` — 範囲は両端を含む
- C26: `searchConditions（price 20〜）` — 下限だけの範囲
- C27: `searchConditions（status に空文字と NEW）` — 選択肢の検索
- C28: `searchConditions（at の時差の違う上下限）` — 同じ時点として比べる
- C29: `searchConditions（tt に 04:15:00Z）` — 時差つき時刻を直して比べる
- C30: `searchConditions（uid）` — 一覧に出ないカラムでも検索できる
- C31: `searchConditions（flag に true）` — 真偽の選択
- C32: `searchConditions（name に空文字）` — 空の条件は無いものとする
- C33: `searchConditions（SQL を含む値）` — 値を SQL として解釈しない
- C34: `searchConditions（SQL を含む表名）` — 名を SQL として解釈しない
- C35: `searchErrors（7つの誤った条件を一度に）` — 誤りを条件の順にまとめて返す
- C36: `searchErrors（name に 1,000字）` — 上限ちょうどは受ける
- C37: `searchErrors（page・size の不正な 6組）` — 400 VALIDATION_FAILED、fieldErrors なし
- C38: `searchErrors（page 1,000,000・size 100）` — 上限ちょうどは受ける
- C39: `searchErrors（direction が小文字）` — 400・name の INVALID_VALUE
- C40: `searchErrors（masked の pw で並べる）` — 400・pw の NOT_ALLOWED
- C41: `searchErrors（権限の無い secret で並べる）` — 400・名を出さず NOT_ALLOWED
- C42: `sorting（name の降順）` — NULL が先頭
- C43: `sorting（既定の並び）` — at の降順・NULL が先・同じ値は主キーの昇順
- C44: `sorting（nopk の一覧）` — 主キーの無い表も一覧できる
- C45: `detail（id 1）` — 10,000字の切り詰め、uid を返し、secret・pw を出さない
- C46: `detail（空の key）` — 400・KEY_MISMATCH
- C47: `detail（余分なカラムつきの key）` — 400・KEY_MISMATCH、権限の無い名を出さない
- C48: `detail（key が x）` — 400・INVALID_VALUE
- C49: `detail（key が 999）` — 404 BUSINESS_ROW_NOT_FOUND
- C50: `detail（dup の k = 1）` — 409 BUSINESS_ROW_NOT_UNIQUE
- C51: `detail（key が int4 の範囲外）` — 400・INVALID_VALUE
- C52: `unreadableStoredValueIsMismatch（一覧）` — 読めない値で 409
- C53: `unreadableStoredValueIsMismatch（詳細）` — 読めない値で 409
- C54: `unreadableStoredValueIsMismatch（10.00 の行）` — 端数 0 は整数として読める

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 9件（`definition`・`tableChecks`・`searchPagesAndValues`・`searchConditions`・`searchErrors`・`sorting`・`detail`・`unreadableStoredValueIsMismatch`・`definitionWithoutDsl`）。メソッドの中の独立した要求ごとに列に分け、計 54列。列が多いのでメソッドのまとまりごとに表を分けた（`definitionWithoutDsl` は1列なので `tableChecks` と同じ表にした）。
- `definition` の items の定義は1回の要求だが、確かめる内容が多いので、全体（C01）・一覧のカラム（C02）・検索と並び（C03）の3列に分けた。
- C35 は7つの誤りを1回の要求で確かめているので1列。誤りは条件の順に並び、DSL に無いカラム・権限の無いカラムは field を空にして名を出さない。
- C37 は 6組をループで確かめ、IN・OU が同じなので1列にまとめた。
- C27 の空文字の選択肢は、本体（`BusinessReadService` の CHOICE の条件）では空の値を除いてから選択肢と照らすので、`NOT_A_CHOICE` にならず NEW の1件になる。テストは結果の件数（1）だけを見ており、空文字が除かれたことを直接には確かめていない。
- 誤りの応答は、HTTP 状態と code の両方を確かめる（補助の `problem` は「状態 code」の形の文字を返す。`fieldErrors` を見るところは補助の `validationErrors` で 400 `VALIDATION_FAILED` も確かめる）。以前は C39〜C41・C46〜C48・C51 が `fieldErrors` だけ、C09〜C11・C13〜C15・C34・C49・C50 が code だけ、C04・C12・C37 が状態だけだったのを直した。
- C15 は DSL を消したあと finally で当て直す（後のテストのための後始末で、確認事項ではない）。
- `tableChecks` の C11 は、`dup` 表の権限を NONE にしたうえで一覧を呼んでいる。DSL にある表の権限の無い場合で、TABLE_NOT_FOUND と区別している。
- 未網羅: 書き込み（`BusinessWritePostgresIT` の分担）、参照の項目（`BusinessReferencePostgresIT` の分担）、size 20・50 以外の正常な値（100 は C38 で確かめている）。

