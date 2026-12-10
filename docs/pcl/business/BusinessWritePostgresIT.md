# BusinessWritePostgresIT

- 対象: `backend/src/test/java/cherry/mastersmith/business/BusinessWritePostgresIT.java`
- 種別: 結合テスト（`@WebIntegrationTest` で Spring Boot を起こし、Testcontainers の PostgreSQL を対象DB にして HTTP で書き込みの API を呼ぶ。対象DB の行と内部DB の監査の記録を直接読んで確かめる）
- 対象クラス: `cherry.mastersmith.business.BusinessWriteController`・`BusinessWriteService`、`cherry.mastersmith.business.WriteValidator`・`PatternMatcher`・`AuditKeyDetail`、`cherry.mastersmith.common.web.RequestBodyLimitFilter`
- 仕様メモ: PostgreSQL での業務データの書き込み（作成・更新・削除）。要求には定義の ID（DSL のハッシュと作業の役割）が要り、無いか古ければ `BUSINESS_DEFINITION_CHANGED`。ビュー・主キーの無い表の更新などは `BUSINESS_ROW_OPERATION_NOT_ALLOWED`、作成・更新・削除の権限が無ければ `ACCESS_DENIED`。値は DSL の型・長さ（コードポイントで数える）・桁・範囲・選択肢・パターン（時間の締め切りあり）で検査し、誤りは `fieldErrors` に値の順で返す（権限の無い・DSL に無いカラムは field を空にして名を出さない）。DB の制約の違反は、一意 → `BUSINESS_DUPLICATE_VALUE`、外部キー → `BUSINESS_REFERENCE_NOT_FOUND`、それ以外 → `BUSINESS_SAVE_REJECTED` にし、送った値や制約名を応答に出さない。書き込みの成否を監査に記録し（検査の誤りは記録しない）、detail は `{"key":{…},"keyTruncated":真偽}` で 16,384字まで（BIZ-055、`AuditKeyDetail.MAX_LENGTH`）。書き込みの API の本文の上限は 4,194,304 バイト（`RequestBodyLimitFilter.TABLE_WRITE_LIMIT`）。DSL は `backend/src/test/resources/cherry/mastersmith/business/biz-write-postgresql.yaml`（スキーマ `bw`）。`@BeforeEach` で DSL を当て、`bw` に FULL・作成可・削除可、`emp.ro` に READ の利用者を作ってログインし、emp の定義の ID を取っておく。ヘルパーの `lastAudit()` はこの利用者の最新の監査の記録、`scalar(sql)` は対象DB を直接読む。

## 1. マトリクス型PCL

### 1-1. 作成・読み取り・更新・削除（createReadUpdateDelete）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[表]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `emp`（serial の主キー、多くの型） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-1.2 | └ `dept`（文字の主キー） |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-1.3 | └ `nopk`（主キーなし） |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-1.4 | └ `comp`（複合主キー） |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[操作]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 作成（`POST /api/tables/rows`） | ◯ |  |  |  |  |  |  | ◯ | ◯ |  |
| IN | IN-2.2 | └ 詳細（`POST /api/tables/rows/get`） |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 更新（`PATCH /api/tables/rows`） |  |  | ◯ | ◯ |  | ◯ |  |  |  | ◯ |
| IN | IN-2.4 | └ 削除（`POST /api/tables/rows/delete`） |  |  |  |  | ◯ |  | ◯ |  |  |  |
| IN | IN-3 | **[値・行]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 時差つき・時差なしの日時、時差つき時刻、小数、真偽、選択肢を送る（主キー・qty は送らない） | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 作成した行を読む |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 読んだ値（at・email）をそのまま送り返す |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ name を2回続けて変える |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.5 | └ ある行 |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.6 | └ 削除した行 |  |  |  |  |  | ◯ | ◯ |  |  |  |
| IN | IN-3.7 | └ 主キーの値を送る |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.8 | └ 主キーの無い表に値を送る |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.9 | └ 複合主キーの一方だけ違う行がある表で、片方の行を指定 |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態・code]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 201、`key` に生成された id | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 200 |  |  | ◯ | ◯ | ◯ |  |  |  |  | ◯ |
| OU | OU-1.3 | └ 404 `BUSINESS_ROW_NOT_FOUND` |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-1.4 | └ 201 |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-2 | **[作成の応答の key]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 送った主キー（`{"code":"D9"}`） |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.2 | └ `key` を返さない |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3 | **[読んだ値]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ at が `2026-03-31T15:00:00.000+00:00`（timestamptz(3)） |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ local_at が `2026-03-31T15:00:00.000000`（timestamp の 6桁） |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ tt が `10:00:00+05:45` |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.4 | └ amount が `12.50` |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.5 | └ qty が `1`（DB の既定値） |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[対象DB の状態]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ at が変わらない（UTC で `2026-03-31 15:00:00.000`） |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ name が後の値（鈴木） |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-4.3 | └ 指定した行だけ変わり（v = B）、もう一方の行は元のまま（v = a） |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-5 | **[監査の記録（内部DB の audit_events）]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ event_type `BUSINESS_ROW_CREATED`・result `SUCCESS`・target_schema `bw`・target_table `emp`・work_role_id が作業の役割・request_path `/api/tables/rows` | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-5.2 | └ detail が `{"key":{"id":"…"},"keyTruncated":false}` | ◯ |  |  | ◯ |  |  | ◯ |  |  |  |
| OU | OU-5.3 | └ event_type `BUSINESS_ROW_DELETED` |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-5.4 | └ failure_reason `BUSINESS_ROW_NOT_FOUND` |  |  |  |  |  | ◯ |  |  |  |  |

### 1-2. 値の検査（validation）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[作成の値（emp）]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 長すぎる文字（email 101字） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 短すぎる文字（name 1字） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 桁の多い数（amount 1000.00。numeric(5,2)） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ 範囲外の数（qty 101。max 100） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 秒の端数の桁が多い日時（at に `.1234`。timestamptz(3)） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ 真偽でない値（flag `1`） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.7 | └ 選択肢に無い値（kind `C`） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.8 | └ 長さの上限ちょうどの絵文字（memo に 😀 を 10字。varchar(10)） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.9 | └ 権限が READ のカラム（ro） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.10 | └ DSL に無いカラム（no_such） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.11 | └ 自動採番の主キーに空文字（id） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.12 | └ 必須を送らない（name なし） |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.13 | └ 必須に空文字、NOT NULL に null（name `""`・qty null） |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.14 | └ パターンに合わない（name `ab1`） |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.15 | └ 破滅的な正規表現（`(a+)+b`）に 10,000字（slow） |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.16 | └ 正しい値（amount `1.230`・at `.1230Z`・slow `aab`） |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.17 | └ 検査に通らない作成（name `a`）の前後で監査の件数を比べる |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[更新の値（emp の id 1）]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 値なし |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.2 | └ 主キー（id）を変える |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[HTTP 状態]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 400 `VALIDATION_FAILED` | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ |  |
| OU | OU-1.2 | └ 201 |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2 | **[`fieldErrors`（送った値の順）]** |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ email `TOO_LONG`、name `TOO_SHORT`、amount `TOO_MANY_DIGITS`、qty `OUT_OF_RANGE`、at `TOO_MANY_DIGITS`、flag `INVALID_VALUE`、kind `NOT_A_CHOICE`、ro `NOT_ALLOWED`、field 空の `NOT_ALLOWED`（no_such の名を出さない）、id `INVALID_VALUE` の 10件 | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ memo（絵文字 10字）は誤りにしない | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ name の `REQUIRED` |  | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-2.4 | └ qty の `NOT_NULL` |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.5 | └ name の `PATTERN_MISMATCH` と DSL の message（ja・en） |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.6 | └ slow の `PATTERN_TIMEOUT` |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.7 | └ `fieldErrors` なし |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.8 | └ field 空の `NO_CHANGE` |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.9 | └ id の `NOT_ALLOWED` |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3 | **[そのほか]** |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ `definitionChanged` が false | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 3秒以内に返る |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-3.3 | └ 監査の件数が増えない（検査の誤りは記録しない） |  |  |  |  |  |  |  |  | ◯ |

### 1-3. 判定の順と権限（decisionOrder・permissions）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 | C28 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[利用者]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ bw に FULL・作成可・削除可（ro は READ） | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |
| IN | IN-1.2 | └ bw に READ、emp.id だけ FULL（作成・削除の権限なし） |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ トークンなし |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2 | **[定義の ID]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ なし | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 古い（ハッシュが `0` の 64桁） |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 今の定義の ID |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-3 | **[操作・表]** |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ emp の作成 | ◯ | ◯ |  |  | ◯ | ◯ |  |  |  |
| IN | IN-3.2 | └ ビュー（v_emp）の作成 |  |  | ◯ |  |  |  |  |  | ◯ |
| IN | IN-3.3 | └ 主キーの無い表（nopk）の更新 |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.4 | └ emp の更新 |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.5 | └ emp の削除 |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[HTTP 状態と code]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 409 `BUSINESS_DEFINITION_CHANGED` | ◯ | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 409 `BUSINESS_ROW_OPERATION_NOT_ALLOWED` |  |  | ◯ | ◯ |  |  |  |  | ◯ |
| OU | OU-1.3 | └ 401 `AUTHENTICATION_REQUIRED` |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.4 | └ 403 `ACCESS_DENIED` |  |  |  |  |  | ◯ | ◯ | ◯ |  |
| OU | OU-2 | **[監査の記録]** |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ failure_reason `BUSINESS_ROW_OP_NOT_ALLOWED`、detail が null |  |  | ◯ |  |  |  |  |  |  |

### 1-4. DB の制約の違反（constraintViolations）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C29 | C30 | C31 | C32 | C33 | C34 | C35 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[制約]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ DSL の unique（emp.email）に既にある値で作成 | ◯ |  |  |  |  |  |  |
| IN | IN-1.2 | └ その値を持つ行自身を同じ値で更新 |  | ◯ |  |  |  |  |  |
| IN | IN-1.3 | └ DSL に unique の無い DB の一意制約（unq.code）に反する作成 |  |  | ◯ |  |  |  |  |
| IN | IN-1.4 | └ 外部キーの参照先に無い値（dept_code `NONE`） |  |  |  | ◯ |  |  |  |
| IN | IN-1.5 | └ 子の行がある親（dept D2）を削除 |  |  |  |  | ◯ |  |  |
| IN | IN-1.6 | └ 詳細に出さない NOT NULL のカラム（nn.req）を送らずに作成 |  |  |  |  |  | ◯ |  |
| IN | IN-1.7 | └ DB の CHECK 制約（amount < 900）に反する更新（950） |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態・code]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 409 `BUSINESS_DUPLICATE_VALUE` | ◯ |  | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 200 |  | ◯ |  |  |  |  |  |
| OU | OU-1.3 | └ 409 `BUSINESS_REFERENCE_NOT_FOUND` |  |  |  | ◯ |  |  |  |
| OU | OU-1.4 | └ 409 `BUSINESS_SAVE_REJECTED` |  |  |  |  | ◯ | ◯ | ◯ |
| OU | OU-2 | **[`fieldErrors`]** |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ email の `DUPLICATE` | ◯ |  |  |  |  |  |  |
| OU | OU-2.2 | └ field 空の `DUPLICATE`（候補のカラムが無い。BIZ-049） |  |  | ◯ |  |  |  |  |
| OU | OU-2.3 | └ dept_code の `REFERENCE_NOT_FOUND` |  |  |  | ◯ |  |  |  |
| OU | OU-2.4 | └ `fieldErrors` なし |  |  |  |  | ◯ |  |  |
| OU | OU-2.5 | └ field 空の `NOT_EDITABLE_NOT_NULL` |  |  |  |  |  | ◯ |  |
| OU | OU-3 | **[対象DB の状態]** |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ emp の行の数が変わらない | ◯ |  |  |  |  |  |  |
| OU | OU-3.2 | └ 親の行が残る |  |  |  |  | ◯ |  |  |
| OU | OU-3.3 | └ amount が変わらない（NULL のまま） |  |  |  |  |  |  | ◯ |
| OU | OU-4 | **[監査の記録]** |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ failure_reason `BUSINESS_DUPLICATE_VALUE`、detail が null | ◯ |  |  |  |  |  |  |
| OU | OU-4.2 | └ failure_reason `BUSINESS_SAVE_REJECTED` |  |  |  |  |  |  | ◯ |
| OU | OU-5 | **[応答の本文]** |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ 送った値（950）・制約名（amount_check）を含まない（traceId を除いて） |  |  |  |  |  |  | ◯ |

### 1-5. 本文の上限と監査の detail（largeBodyLimit・auditDetailIsTruncated）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C36 | C37 | C38 | C39 | C40 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[本文の大きさ（書き込みの API）]** |  |  |  |  |  |
| IN | IN-1.1 | └ 4,194,304 バイトを超える（作成） | ◯ |  |  |  |  |
| IN | IN-1.2 | └ 4,194,304 バイトちょうど（更新） |  | ◯ |  |  |  |
| IN | IN-2 | **[`AuditKeyDetail.of` に渡す key]** |  |  |  |  |  |
| IN | IN-2.1 | └ 20,000字の値 1つ |  |  | ◯ |  |  |
| IN | IN-2.2 | └ 引用符・改行と絵文字（サロゲート対）5,000字の値と、絵文字 5,000字の値の 2つ |  |  |  | ◯ |  |
| IN | IN-2.3 | └ 短い値（id `7`） |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態と code]** |  |  |  |  |  |
| OU | OU-1.1 | └ 413 `PAYLOAD_TOO_LARGE` | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 409 `BUSINESS_DEFINITION_CHANGED`（上限ちょうどは受け付けて、先の定義の ID の照合に進む） |  | ◯ |  |  |  |
| OU | OU-2 | **[監査の detail の文字]** |  |  |  |  |  |
| OU | OU-2.1 | └ 16,384字以下 |  |  | ◯ | ◯ |  |
| OU | OU-2.2 | └ 末尾が `"},"keyTruncated":true}` |  |  | ◯ |  |  |
| OU | OU-2.3 | └ 引用符・改行をエスケープする（`\"\n`） |  |  |  | ◯ |  |
| OU | OU-2.4 | └ 切り詰めの位置でサロゲート対を割らない |  |  |  | ◯ |  |
| OU | OU-2.5 | └ `{"key":{"id":"7"},"keyTruncated":false}` |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `createReadUpdateDelete（emp の作成）` — 201・生成された key・成功の監査
- C02: `createReadUpdateDelete（作成した行の詳細）` — 日時・時刻・小数・既定値の読み出しの形
- C03: `createReadUpdateDelete（読んだ値を送り返して更新）` — 値が変わらない
- C04: `createReadUpdateDelete（name を2回更新）` — 後の値になり、監査の detail に key
- C05: `createReadUpdateDelete（削除）` — 200・削除の監査
- C06: `createReadUpdateDelete（削除した行の更新）` — ROW_NOT_FOUND・失敗の監査
- C07: `createReadUpdateDelete（削除した行の削除）` — ROW_NOT_FOUND・監査の detail に key
- C08: `createReadUpdateDelete（dept に主キーを送って作成）` — 201・送った主キーを key で返す
- C09: `createReadUpdateDelete（nopk の作成）` — 201・key を返さない
- C10: `createReadUpdateDelete（comp の複合主キーの更新）` — 指定の行だけ変わる
- C11: `validation（多くの誤りを一度に）` — 10件の誤りを値の順に返す
- C12: `validation（name なし）` — REQUIRED
- C13: `validation（name 空文字・qty null）` — REQUIRED と NOT_NULL
- C14: `validation（name ab1）` — PATTERN_MISMATCH と DSL の message
- C15: `validation（破滅的な正規表現）` — PATTERN_TIMEOUT を 3秒以内に
- C16: `validation（正しい値）` — 末尾の 0 は桁に数えず 201 で通る
- C17: `validation（値なしの更新）` — NO_CHANGE
- C18: `validation（主キーを変える更新）` — NOT_ALLOWED
- C19: `validation（検査の誤りの監査）` — 監査に記録しない
- C20: `decisionOrder（定義の ID なし）` — DEFINITION_CHANGED
- C21: `decisionOrder（古い定義の ID）` — DEFINITION_CHANGED
- C22: `decisionOrder（ビューへの作成）` — ROW_OPERATION_NOT_ALLOWED・監査
- C23: `decisionOrder（nopk の更新）` — ROW_OPERATION_NOT_ALLOWED
- C24: `decisionOrder（トークンなし）` — AUTHENTICATION_REQUIRED
- C25: `permissions（READ の利用者の作成）` — ACCESS_DENIED
- C26: `permissions（READ の利用者の更新）` — ACCESS_DENIED
- C27: `permissions（READ の利用者の削除）` — ACCESS_DENIED
- C28: `permissions（READ の利用者のビューへの作成）` — 権限より先に ROW_OPERATION_NOT_ALLOWED
- C29: `constraintViolations（DSL の unique の重複）` — DUPLICATE_VALUE・行は増えない・監査
- C30: `constraintViolations（自分の行を同じ値で更新）` — 自分とは重複しない
- C31: `constraintViolations（DB だけの一意制約）` — 409 DUPLICATE_VALUE・field 空の DUPLICATE
- C32: `constraintViolations（外部キーの違反）` — REFERENCE_NOT_FOUND
- C33: `constraintViolations（子のある親の削除）` — SAVE_REJECTED・親が残る
- C34: `constraintViolations（詳細に出さない NOT NULL）` — NOT_EDITABLE_NOT_NULL
- C35: `constraintViolations（CHECK の違反）` — SAVE_REJECTED・値と制約名を出さない
- C36: `largeBodyLimit（上限超え）` — 413 PAYLOAD_TOO_LARGE
- C37: `largeBodyLimit（上限ちょうど）` — 受け付けて 409 BUSINESS_DEFINITION_CHANGED
- C38: `auditDetailIsTruncated（20,000字の key）` — 16,384字以下に切り詰め、keyTruncated true
- C39: `auditDetailIsTruncated（エスケープとサロゲート対の key 2つ）` — エスケープし、サロゲート対を割らない
- C40: `auditDetailIsTruncated（短い key）` — 切り詰めない形

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 7件（`createReadUpdateDelete`・`validation`・`decisionOrder`・`permissions`・`constraintViolations`・`largeBodyLimit`・`auditDetailIsTruncated`）。独立した要求ごとに列に分け、計 40列。表は機能のまとまりごとに5つに分けた。
- `createReadUpdateDelete` の C01〜C07 は同じ行を作って読み・変え・消す一連のシナリオで、前の列の結果（id）を引き継ぐ。性質が別なので列を分けた。C04 は2回の更新を続けて行い最後の値だけを確かめるので1列。
- C11 は 1回の要求の 11の値で 10件の誤りを確かめているので1列（memo の絵文字 10字が誤りにならないことも同じ要求で確かめている）。
- C15 の「3秒以内」は時間の締め切りの値そのものではなく、応答までの時間で確かめている（締め切りの値は `PatternMatcher` 側）。
- C19 は `create("emp", values("name", "a"))` の応答を見ず、監査の件数が増えないことだけを確かめている。
- 誤りの応答は、HTTP 状態と code の両方を確かめる（補助の `problem` は「状態 code」の形の文字を返す。`fieldErrors` を見る検査の誤りは補助の `validationErrors` で 400 `VALIDATION_FAILED` も確かめる）。以前は C06・C07・C20〜C29・C32〜C35 が code だけ、C12〜C15・C17・C18・C31 が `fieldErrors` だけ、C08・C09・C16 が成功の状態を見ていなかったのを直した。
- C37 は、本文に定義の ID が無いので、本体（`BusinessWriteService` は定義の ID の照合を早くに行う）のとおり 409 `BUSINESS_DEFINITION_CHANGED` になることを確かめる（以前は code を見ていなかったのを直した）。C36 は 413 `PAYLOAD_TOO_LARGE`。
- C38〜C40 は HTTP を通さず `AuditKeyDetail.of` を直接呼ぶ単体の確認（このクラスに置かれている）。
- 監査の記録は `audit_events` を `actor_user_id` で絞って読む。列名が大文字（`EVENT_TYPE` など）で取れるのは内部DB の性質による。
- 未網羅: 監査の detail の切り詰めが API の経由で起きる場合（長い主キーの値で書き込む）、MySQL 系での書き込みの制約の違反（`BusinessReadMysqlFamilyTestBase` は作成・更新の一部だけ）、削除の権限だけがある利用者。

