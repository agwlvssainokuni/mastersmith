# CommonWebTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/web/CommonWebTest.java`
- 種別: 単体テスト（Spring を起こさず、Mock の要求・応答とフィルターを直接呼ぶ）
- 対象クラス: `cherry.mastersmith.common.web.AppPaths`・`CacheControlFilter`・`JsonBody`、`cherry.mastersmith.common.text.CodePoints`
- 仕様メモ: `AppPaths` はアプリの中のパス（コンテキストパスを除く）の区分（PLT-003・SEC-005。`/api`・`/actuator`・`/assets/` の下、管理の領域 `/api/admin` は大文字と小文字を区別する）。`CacheControlFilter` はすべての応答にパスに応じた Cache-Control を1つ付ける（PLT-004・SEC-013。API・actuator は no-store、/assets/ は immutable、それ以外は no-cache。/error への転送では元のパスで決める）。`JsonBody` は要求の本文の JSON を読む道具（オブジェクトでなければ 400 MALFORMED_REQUEST。整数の項目に数字の文字列・小数は誤り（ROLE-003）。文字列の項目は数・真偽を文字にし、対応表・並びは誤り。toString は値を出さない）。`CodePoints` はコードポイントで数えて切り詰める（サロゲートペアを分けない）。

## 1. マトリクス型PCL

### 1-1. AppPaths

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[AppPaths の呼び出し]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ pathWithinApplication・要求 /ctx/api/x・コンテキストパス /ctx | ◯ |  |  |  |  |  |  |
| IN | IN-1.2 | └ isApi("/api") |  | ◯ |  |  |  |  |  |
| IN | IN-1.3 | └ isApi("/apix")（接頭辞だけ同じ） |  |  | ◯ |  |  |  |  |
| IN | IN-1.4 | └ isActuator("/actuator/health") |  |  |  | ◯ |  |  |  |
| IN | IN-1.5 | └ isAdminArea("/api/Admin/x")（大文字違い） |  |  |  |  | ◯ |  |  |
| IN | IN-1.6 | └ isAssets(null) |  |  |  |  |  | ◯ |  |
| IN | IN-1.7 | └ isApi(null) |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[戻り値]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ /api/x（コンテキストパスを除く） | ◯ |  |  |  |  |  |  |
| OU | OU-1.2 | └ true |  | ◯ |  | ◯ |  |  |  |
| OU | OU-1.3 | └ false |  |  | ◯ |  | ◯ | ◯ | ◯ |

### 1-2. CacheControlFilter

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[要求・パス]** |  |  |  |
| IN | IN-1.1 | └ /error への転送（元の URI /ctx/api/x・コンテキストパス /ctx）をフィルターに通す | ◯ |  |  |
| IN | IN-1.2 | └ GET /assets/a.js をフィルターに通す |  | ◯ |  |
| IN | IN-1.3 | └ cacheControlFor("/")（画面） |  |  | ◯ |
| OU | OU-1 | **[Cache-Control]** |  |  |  |
| OU | OU-1.1 | └ no-store（元のパスの API で決まる） | ◯ |  |  |
| OU | OU-1.2 | └ immutable を含む |  | ◯ |  |
| OU | OU-1.3 | └ no-cache |  |  | ◯ |

### 1-3. JsonBody

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[本文（{"s":"x","n":1,"e":"","z":null,"a":[1],"l":"12","b":true}）の項目の読み]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ field("s")（文字列） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ field("n")（数） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ field("e")（空の文字列） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ field("z")（null） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ field("missing")（項目なし） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ field("s").toString() |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2 | **[整数の項目 longField]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ "n"（整数 1） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ "l"（数字の文字列 "12"） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ "z"（null） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ "s"（文字列） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3 | **[文字列の項目 textField]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ "b"（真偽 true） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ "z"（null） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.3 | └ "a"（並び） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4 | **[JsonBody.of の入力]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 並び [1] |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4.2 | └ null |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-5 | **[本文全体]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.1 | └ toString() |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-5.2 | └ node() |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[項目の読みの結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ stringOrNull が x | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ kind が OTHER・stringOrNull が null |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ isAbsentOrEmpty が true |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ kind が MISSING |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 値（x"）を含まない |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[longField・textField の戻り値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 1 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ null |  |  |  |  |  |  |  |  | ◯ |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.3 | └ "true"（真偽を文字にする） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-3 | **[例外]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ ApiException |  |  |  |  |  |  |  | ◯ |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |
| OU | OU-4 | **[本文全体]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ JsonBody[***]（値を出さない） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-4.2 | └ 元の木がオブジェクト |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

### 1-4. CodePoints

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C28 | C29 | C30 | C31 | C32 | C33 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[count]** |  |  |  |  |  |  |
| IN | IN-1.1 | └ null | ◯ |  |  |  |  |  |
| IN | IN-1.2 | └ 😀a（サロゲートペア＋1文字） |  | ◯ |  |  |  |  |
| IN | IN-2 | **[truncate]** |  |  |  |  |  |  |
| IN | IN-2.1 | └ null・上限 3 |  |  | ◯ |  |  |  |
| IN | IN-2.2 | └ abc・上限 5（上限より短い） |  |  |  | ◯ |  |  |
| IN | IN-2.3 | └ 😀😀・上限 3（上限より短い。char の数では 4） |  |  |  |  | ◯ |  |
| IN | IN-2.4 | └ 😀😀😀・上限 2（上限を超える） |  |  |  |  |  | ◯ |
| OU | OU-1 | **[count の戻り値]** |  |  |  |  |  |  |
| OU | OU-1.1 | └ 0 | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ 2（コードポイントで数える） |  | ◯ |  |  |  |  |
| OU | OU-2 | **[truncate の戻り値]** |  |  |  |  |  |  |
| OU | OU-2.1 | └ null |  |  | ◯ |  |  |  |
| OU | OU-2.2 | └ 元の文字列のまま |  |  |  | ◯ | ◯ |  |
| OU | OU-2.3 | └ 😀😀（ペアを分けずに先頭 2 コードポイント） |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `paths（pathWithinApplication）` — コンテキストパスを除いたパス
- C02: `paths（isApi /api）` — /api そのものは API
- C03: `paths（isApi /apix）` — /apix は API でない
- C04: `paths（isActuator）` — /actuator/health は actuator
- C05: `paths（isAdminArea /api/Admin/x）` — 管理の領域は大文字と小文字を区別する
- C06: `paths（isAssets null）` — null は assets でない
- C07: `paths（isApi null）` — null は API でない
- C08: `cacheControlUsesOriginalPathOnErrors（/error 転送）` — エラーの転送では元のパスで決める
- C09: `cacheControlUsesOriginalPathOnErrors（/assets/）` — assets は immutable
- C10: `cacheControlUsesOriginalPathOnErrors（/）` — 画面は no-cache
- C11: `jsonBody（field s）` — 文字列の項目の値
- C12: `jsonBody（field n）` — 数の項目は OTHER で文字列としては null
- C13: `jsonBody（field e）` — 空の文字列は値なし
- C14: `jsonBody（field z）` — null は値なし
- C15: `jsonBody（field missing）` — 無い項目は MISSING
- C16: `jsonBody（field の toString）` — 項目の toString に値を出さない
- C17: `jsonBody（longField n）` — 整数を読む
- C18: `jsonBody（longField l）` — 数字の文字列は整数でない（ROLE-003）
- C19: `jsonBody（longField z）` — null は null
- C20: `jsonBody（textField b）` — 真偽を文字にする
- C21: `jsonBody（textField z）` — null は null
- C22: `jsonBody（longField s）` — 文字列は整数でない
- C23: `jsonBody（textField a）` — 並びは文字列の項目にできない
- C24: `jsonBody（of 並び）` — オブジェクトでない本文は誤り
- C25: `jsonBody（of null）` — 本文なしは誤り
- C26: `jsonBody（toString）` — 本文の toString に値を出さない
- C27: `jsonBody（node）` — 元の木を返す
- C28: `codePoints（count null）` — null は 0
- C29: `codePoints（count 😀a）` — コードポイントで数える
- C30: `codePoints（truncate null）` — null は null
- C31: `codePoints（truncate abc,5）` — 短ければそのまま
- C32: `codePoints（truncate 😀😀,3）` — char の数でなくコードポイントで比べる
- C33: `codePoints（truncate 😀😀😀,2）` — ペアを分けずに切り詰める

## 3. 変換メモ・抜け漏れ/要確認事項

- 列が 33 あるので、対象のクラスごとに4つの表に分けた（列番号は通し、行の採番は表ごと）。
- 各テストの assert を1つずつ列にした。ただし `jsonBody` の field("n") の kind と stringOrNull の2つは同じ入力の結果なので1列（C12）にまとめた。
- C08（/error 転送）は「元のパスで決める」ことを、元のパス（API）の no-store になることで確かめている（/error 自身のパスで決めれば no-cache になるはずなので区別できる）。
- JsonBody の長さの上限・小数の扱い（ROLE-003 の小数）・対応表（オブジェクト）の textField は未網羅。AppPaths の isAdminArea の正の場合（/api/admin/...）、isAssets の正の場合も未網羅。
