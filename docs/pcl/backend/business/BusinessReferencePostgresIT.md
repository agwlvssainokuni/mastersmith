# BusinessReferencePostgresIT

- 対象: `backend/src/test/java/cherry/mastersmith/business/BusinessReferencePostgresIT.java`
- 種別: 結合テスト（`@WebIntegrationTest` で Spring Boot を起こし、Testcontainers の PostgreSQL を対象DB にして、定義・参照・書き込みの API を HTTP で呼ぶ）
- 対象クラス: `cherry.mastersmith.business.ReferenceService`、`cherry.mastersmith.business.BusinessReadService`（定義）、`cherry.mastersmith.business.BusinessWriteService`（保存前の確かめ）
- 仕様メモ: 参照の項目（DSL の options の source が LOOKUP・REFERENCE のカラム）。定義の API は、入力の目的（purpose が CREATE・UPDATE）のときだけ参照の項目を作る（BIZ-068）。REFERENCE は参照先を 200行まで選択肢にし（`ReferenceService.OPTION_LIMIT`）、超えれば TOO_MANY。並びはラベル → 値 → 参照先の主キーで NULL は最後。参照先を読めなければ NO_PERMISSION（BIZ-068 の 2・BIZ-070）。参照の API（`/api/tables/reference/rows`、BIZ-071〜BIZ-074）は、`conditions`＋`page` で LOOKUP の候補を 20件ずつ探すか、`value` で1つのラベルを取る。形の誤りは 400（`fieldErrors` なし）、参照でない・読めない・候補に無い条件・参照先に無い値などは 403。保存の前に、送った参照の値が参照先にあるかを確かめ（BIZ-075）、無ければ 409 `BUSINESS_REFERENCE_NOT_FOUND`。更新で前と同じ値は確かめない。LOOKUP の labelColumn は任意（DSL-014・DSL-052）。DSL は `backend/src/test/resources/cherry/mastersmith/business/biz-ref-postgresql.yaml`（スキーマ `rf`）。`@BeforeEach` で category の OLD の行を戻し、DSL を当て、`rf` に FULL・作成可・削除可、`customer.secret` に NONE の利用者を作ってログインし、orders の定義の ID を取っておく。customer は 45行（id 7 の名前は `100%`）。

## 1. マトリクス型PCL

### 1-1. 定義の参照の項目（definitionReferences）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[定義の目的（`purpose`）]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ なし（閲覧） | ◯ |  |  |  |  |  |  |
| IN | IN-1.2 | └ CREATE |  | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| IN | IN-1.3 | └ UPDATE |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[参照のカラムと参照先]** |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ customer_id → customer（LOOKUP。候補の検索に name・id・secret、一覧に id・name。secret は権限 NONE） | ◯ | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ category → category（REFERENCE。ラベルの無い行・並びの違う行がある） |  |  | ◯ |  |  |  | ◯ |
| IN | IN-2.3 | └ tag → tag（REFERENCE。値の重複・値が NULL の行がある） |  |  |  | ◯ |  |  |  |
| IN | IN-2.4 | └ mid_id → mid（REFERENCE。200行） |  |  |  |  | ◯ |  |  |
| IN | IN-2.5 | └ big_id → big（REFERENCE。201行） |  |  |  |  |  | ◯ |  |
| IN | IN-3 | **[参照先の権限]** |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 参照先の表（category）の権限を NONE にする |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[閲覧の定義]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ customer_id の reference が null、formPart が text | ◯ |  |  |  |  |  |  |
| OU | OU-2 | **[LOOKUP]** |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ formPart が lookup |  | ◯ |  |  |  |  |  |
| OU | OU-2.2 | └ reference が kind LOOKUP・status AVAILABLE・picker（searchFields は name:CONTAINS・id:EQUALS で secret を除く、listColumns は id・name）・labelValueType STRING |  | ◯ |  |  |  |  |  |
| OU | OU-3 | **[REFERENCE の選択肢（`options`）]** |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ ラベルの順（エー・ビー・古い）で、ラベルが NULL の行（C）は最後 |  |  | ◯ |  |  |  |  |
| OU | OU-3.2 | └ 値の重複は1つにし（最初のラベル）、値が NULL の行を除く |  |  |  | ◯ |  |  |  |
| OU | OU-3.3 | └ 200行なら選択肢が 200件 |  |  |  |  | ◯ |  |  |
| OU | OU-3.4 | └ 201行なら `{"kind":"REFERENCE","status":"TOO_MANY"}`（選択肢なし） |  |  |  |  |  | ◯ |  |
| OU | OU-4 | **[権限]** |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ `{"kind":"REFERENCE","status":"NO_PERMISSION"}` |  |  |  |  |  |  | ◯ |

### 1-2. 候補の検索とラベル（pickerSearchAndLabel）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[参照の API の要求（`POST /api/tables/reference/rows`、参照元は orders）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 候補の検索（customer_id・conditions・page） | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ ラベルの取得（`value` だけ） |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ 形の誤り（`value` と `conditions` の両方／page 0／条件がすべて空／どちらも無い） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ REFERENCE のカラム（category）で候補の検索 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2 | **[条件・値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ name に `cust`（45件）の page 2 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 同じ条件の page 3 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ name に `%` |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ id に型の合わない値（`abc`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 権限の無い secret の条件と、id の型の合わない値 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ customer_id の値 7 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.7 | └ category の値 A |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.8 | └ 参照先に無い値（999） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.9 | └ 型の合わない値（abc） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.10 | └ 参照でないカラム（id） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.11 | └ 参照元のカラム（customer_id）の権限を READ にしてから値 7 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態と code]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 400 `VALIDATION_FAILED`（`fieldErrors` あり） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 400 `VALIDATION_FAILED`（`fieldErrors`・`definitionChanged` なし） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 403 `ACCESS_DENIED` |  |  |  |  | ◯ |  | ◯ |  |  | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2 | **[候補の検索の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 20件・hasNext true・page 2・各行の cells が 2つ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ 4件・hasNext false |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `%` を文字どおりに扱い、値 7（100%）の1件だけ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ id の `INVALID_VALUE` |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[ラベルの取得の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ `{"rows":[{"value":"7","label":"100%","cells":[]}],"page":null,"hasNext":false}` |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-3.2 | └ label がエー |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |

### 1-3. ラベルのカラムの無い LOOKUP（lookupWithoutLabelColumn）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C21 | C22 | C23 | C24 | C25 | C26 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[DSL]** |  |  |  |  |  |  |
| IN | IN-1.1 | └ customer_id の LOOKUP から labelColumn を除いた DSL を当てる | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[操作]** |  |  |  |  |  |  |
| IN | IN-2.1 | └ CREATE の定義 | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ 候補の検索（id 7） |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ ラベルの取得（値 7） |  |  | ◯ |  |  |  |
| IN | IN-2.4 | └ 参照先にある値（7）で orders を作成 |  |  |  | ◯ |  |  |
| IN | IN-2.5 | └ 参照先に無い値（999）で orders を作成 |  |  |  |  | ◯ |  |
| IN | IN-2.6 | └ 参照先の値のカラム（customer.id）の権限を NONE にして CREATE の定義 |  |  |  |  |  | ◯ |
| OU | OU-1 | **[定義の reference]** |  |  |  |  |  |  |
| OU | OU-1.1 | └ status AVAILABLE・picker あり・labelValueType なし | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ `{"kind":"LOOKUP","status":"NO_PERMISSION"}` |  |  |  |  |  | ◯ |
| OU | OU-2 | **[参照の API の結果]** |  |  |  |  |  |  |
| OU | OU-2.1 | └ label が null、cells が `["7","100%"]` |  | ◯ |  |  |  |  |
| OU | OU-2.2 | └ label が null、cells が空、page null、hasNext false |  |  | ◯ |  |  |  |
| OU | OU-3 | **[作成の結果]** |  |  |  |  |  |  |
| OU | OU-3.1 | └ 201 |  |  |  | ◯ |  |  |
| OU | OU-3.2 | └ 409 `BUSINESS_REFERENCE_NOT_FOUND`、customer_id の `REFERENCE_NOT_FOUND` |  |  |  |  | ◯ |  |

### 1-4. 保存前の参照の確かめ（checksReferencesBeforeSaving）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[操作]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ orders の作成 | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |
| IN | IN-1.2 | └ orders2 の作成（big_id は NOT NULL・参照先 201行で TOO_MANY） |  |  |  |  | ◯ | ◯ |  |  |  |
| IN | IN-1.3 | └ orders の更新 |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| IN | IN-2 | **[参照の値]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ すべて参照先にある（category A・customer_id 7・tag x） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 2つの参照が参照先に無い（category Z・customer_id 999） |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 大文字・小文字だけ違う（category `a`） |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.4 | └ 必須の参照（category）を送らない |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.5 | └ TOO_MANY の必須の参照（big_id）を送らない |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.6 | └ TOO_MANY の参照に参照先にある値（big_id 1） |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.7 | └ 前と同じ値（参照先から消えた OLD） |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.8 | └ 参照先に無い別の値（Z）に変える |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.9 | └ 無い行（id 99999）を参照先に無い値で更新 |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態と code]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 201 | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 200 |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-1.3 | └ 400 `VALIDATION_FAILED` |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.4 | └ 409 `BUSINESS_REFERENCE_NOT_FOUND` |  | ◯ | ◯ |  | ◯ | ◯ |  | ◯ |  |
| OU | OU-1.5 | └ 404 `BUSINESS_ROW_NOT_FOUND`（行の確認が参照の確認より先） |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[`fieldErrors`]** |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ customer_id・category の順に `REFERENCE_NOT_FOUND`（カラムの順） |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ category の `REFERENCE_NOT_FOUND` |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.3 | └ category の `REQUIRED` |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.4 | └ big_id の `NOT_EDITABLE_NOT_NULL` |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.5 | └ big_id の `REFERENCE_NOT_FOUND` |  |  |  |  |  | ◯ |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `definitionReferences（閲覧の定義）` — 参照の項目を作らない
- C02: `definitionReferences（CREATE の customer_id）` — LOOKUP の picker、権限の無い secret を除く
- C03: `definitionReferences（CREATE の category）` — ラベルの順、NULL は最後
- C04: `definitionReferences（CREATE の tag）` — 値の重複を除き、NULL の値を除く
- C05: `definitionReferences（CREATE の mid_id）` — 200行は選択肢にする
- C06: `definitionReferences（CREATE の big_id）` — 201行は TOO_MANY
- C07: `definitionReferences（参照先の権限 NONE・UPDATE）` — NO_PERMISSION
- C08: `pickerSearchAndLabel（page 2）` — 20件・次あり
- C09: `pickerSearchAndLabel（page 3）` — 残りの 4件・次なし
- C10: `pickerSearchAndLabel（name に %）` — LIKE の特殊文字を文字どおりに
- C11: `pickerSearchAndLabel（id に abc）` — 400 VALIDATION_FAILED・INVALID_VALUE
- C12: `pickerSearchAndLabel（secret の条件）` — 候補に無い条件は 403 ACCESS_DENIED（値の検査より先）
- C13: `pickerSearchAndLabel（形の誤り 4種）` — 400 VALIDATION_FAILED・fieldErrors なし
- C14: `pickerSearchAndLabel（REFERENCE の候補の検索）` — 403
- C15: `pickerSearchAndLabel（customer_id のラベル）` — ラベルの応答の形
- C16: `pickerSearchAndLabel（category のラベル）` — REFERENCE のラベル
- C17: `pickerSearchAndLabel（無い値のラベル）` — 403
- C18: `pickerSearchAndLabel（型の合わない値のラベル）` — 403
- C19: `pickerSearchAndLabel（参照でないカラム）` — 403
- C20: `pickerSearchAndLabel（参照元のカラムが READ）` — 403
- C21: `lookupWithoutLabelColumn（定義）` — AVAILABLE、labelValueType なし
- C22: `lookupWithoutLabelColumn（候補の検索）` — label null、cells あり
- C23: `lookupWithoutLabelColumn（ラベルの取得）` — label null
- C24: `lookupWithoutLabelColumn（ある値で作成）` — 201
- C25: `lookupWithoutLabelColumn（無い値で作成）` — 409 REFERENCE_NOT_FOUND
- C26: `lookupWithoutLabelColumn（値のカラムの権限 NONE）` — NO_PERMISSION
- C27: `checksReferencesBeforeSaving（正しい参照で作成）` — 201
- C28: `checksReferencesBeforeSaving（2つの参照が無い）` — 409・カラムの順に REFERENCE_NOT_FOUND
- C29: `checksReferencesBeforeSaving（大文字・小文字違い）` — 厳密に比べ 409
- C30: `checksReferencesBeforeSaving（必須の参照なし）` — 400 VALIDATION_FAILED・REQUIRED
- C31: `checksReferencesBeforeSaving（TOO_MANY の必須の参照なし）` — 409 BUSINESS_REFERENCE_NOT_FOUND・NOT_EDITABLE_NOT_NULL
- C32: `checksReferencesBeforeSaving（TOO_MANY に値）` — 409・REFERENCE_NOT_FOUND
- C33: `checksReferencesBeforeSaving（前と同じ値で更新）` — 参照先から消えていても通る
- C34: `checksReferencesBeforeSaving（無い別の値に更新）` — 409 REFERENCE_NOT_FOUND
- C35: `checksReferencesBeforeSaving（無い行の更新）` — 404 ROW_NOT_FOUND

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4件（`definitionReferences`・`pickerSearchAndLabel`・`lookupWithoutLabelColumn`・`checksReferencesBeforeSaving`）。独立した要求ごとに列に分け、計 35列。メソッドごとに表を分けた。
- C02〜C06 は1回の CREATE の定義の応答をカラムごとに確かめているが、参照先の性質が別なので列を分けた。
- C13 は 4つの形の誤りをループで確かめ、IN・OU が同じ（400・`fieldErrors` なし・`definitionChanged` なし）なので1列にまとめた。
- C12 は 403 で、候補に無い（権限の無い secret の）条件の確認が、id の値の型の検査（C11 では 400）より先であることを示す。
- C17・C18 は、参照先に無い値・型の合わない値のラベルの取得を 400・404 でなく 403 `ACCESS_DENIED` にしている。仕様どおり（`07-business-data.md` の BIZ-072「ラベルの1件読みで、`value` を値のカラムの型として読めない、または当たる行が無い」は、名前・権限・DSL と区別しない同じ 403。BIZ-074 と AC「ラベルの1件読みで無い値 → 403」「`INTEGER` の値のカラムに `abc` → 403（問い合わせない）」）。テストにもその旨のコメントを足した。
- C20 は参照元のカラムが READ（FULL でない）だと参照の API を使えないことを示す（本体は `source.full()` を見る）。
- C32 は、big に id 1 の行があるのに `REFERENCE_NOT_FOUND` になる。本体（`ReferenceService.checkBeforeWrite`）は、参照先が AVAILABLE でない（TOO_MANY など）と値の有無を見ずに `REFERENCE_NOT_FOUND` にする。
- C33 は、テストの中で対象DB を直接書き換え（行の category を OLD にし、参照先の OLD を消す）、そのうえで同じ値の更新が通ることを確かめる。消した OLD は次のテストの `@BeforeEach` で戻す。
- 誤りの応答は、HTTP 状態と code の両方を確かめる（補助の `problem` は「状態 code」の形の文字を返す）。以前は C11〜C14・C17〜C20・C30 が状態だけ、C25・C28・C34・C35 が code だけ、C29・C31・C32 が `fieldErrors` だけだったのを直した。
- C31 は、理由が `NOT_EDITABLE_NOT_NULL` で code は `BUSINESS_REFERENCE_NOT_FOUND`（409）になる。仕様どおり（`07-business-data.md` の BIZ-075 の 3 の表「`NO_PERMISSION`・`TOO_MANY` で本文の値が空 → 409、そのカラムに `NOT_EDITABLE_NOT_NULL`」、4「`REFERENCE_NOT_FOUND`・`NOT_EDITABLE_NOT_NULL` を `fieldErrors` に並べて 409 `BUSINESS_REFERENCE_NOT_FOUND`」、AC「NOT NULL の参照項目の参照先が 201 行、値は空 → 409 `BUSINESS_REFERENCE_NOT_FOUND`」）。参照でない列の同じ理由（`BusinessWritePostgresIT` の C34）が `BUSINESS_SAVE_REJECTED` になるのは別の決まり（BIZ-051 の NOT NULL の違反の行。対象DB が保存を拒んだときで `field: ""`）で、参照の項目は保存前の参照の確かめ（⑩）でまとめる。テストのコメントも仕様の ID に直した。
- C24・C25・C27〜C35 は書き込みの API を通すが、監査の記録は確かめていない。
- 未網羅: 参照の値が NULL の更新（参照を外す）、LOOKUP の候補の検索で page が 1,000,000 を超える場合、参照先の行が 2つ以上一致する場合。

