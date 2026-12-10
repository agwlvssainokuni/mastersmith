# DslWarningsTest

- 対象: `backend/src/test/java/cherry/mastersmith/dslmanage/DslWarningsTest.java`
- 種別: 単体テスト（Spring を起こさず、手で組んだスキーマの写しと見本の DSL を比べる）
- 対象クラス: `DslWarnings`
- 仕様メモ: DSL と対象DB のスキーマの写し（`SchemaSnapshot`）を照合して警告を作る（DSL-087）。警告は失敗にしない。警告は種類（kind）・パス・表示言語の文言を持つ。種類は TYPE_MISMATCH・COLUMN_MISSING・TABLE_MISSING・SCHEMA_MISMATCH、対象DB を使えないときは TARGET_UNCONFIGURED・TARGET_UNAVAILABLE の1件だけ（`unavailable`）。型の比較（`sameType`）は型名を小文字で比べ、DSL 側の ` unsigned` や `(…)` の付いた表記も受け、長さ・精度・桁は DSL に書いたものだけ比べる（DB の長さが int の範囲を超えるときは長さなしとみなす。精度は数値の精度が無ければ日時の精度を使う）。見本の DSL は `backend/src/test/resources/cherry/mastersmith/dsl/valid-sample.yaml`（`TestDsl.sample()` で読む）。補助の `col()` は型名と列の型を同じ値にした列を作る。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[照合する写し（DSL は見本）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ スキーマ sales（MySQL）。dept_name が varchar(30)、emp_mst に joined_on が無い、emp_view が無い | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ スキーマ名が DSL と違う（other・PostgreSQL・テーブルなし） |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2 | **[表示言語]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 日本語 | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 英語 |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ すべての表示言語 |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[対象DB を使えない理由]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 設定が無い（UNCONFIGURED） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 待ちの時間切れ（TIMEOUT） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 接続できない（CONNECTION_FAILED） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4 | **[型の比較（sameType）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ DSL `int unsigned` と DB `int` |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-4.2 | └ DSL `int(10) unsigned` と DB `int` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-4.3 | └ DSL numeric(10,2) と DB numeric(10,2) |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-4.4 | └ DSL numeric(10,2) と DB numeric(10,3)（桁が違う） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-4.5 | └ DSL numeric(10,2) と DB numeric(12,2)（精度が違う） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-4.6 | └ DSL timestamp（精度 3）と DB timestamp（日時の精度 3） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4.7 | └ DSL timestamp（精度 3）と DB text（日時の精度 3。型名が違う） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4.8 | └ DSL text（長さなし）と DB text（長さ 4,294,967,295） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-5 | **[型の表記（describe）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.1 | └ numeric・精度 10・桁なし |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-5.2 | └ numeric・精度 10・桁 2 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[照合の警告]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ TYPE_MISMATCH（dept_name）・COLUMN_MISSING（joined_on）・TABLE_MISSING（emp_view）の3件がこの順 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 型の違いの文言に「DSL: VARCHAR(40)」と「対象DB: varchar(30)」 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 列が無い文言に `does not exist in the table "emp_mst"` |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ テーブルが無い文言に `The table "emp_view" does not exist` |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ SCHEMA_MISMATCH の1件だけ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ 文言に「照合できませんでした」 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[対象DB を使えないときの警告]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 1件目の種類が TARGET_UNCONFIGURED |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ 1件目の種類が TARGET_UNAVAILABLE |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ 警告がちょうど1件で、文言が空でない |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[型の比較の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 同じ型とみなす（true） |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  | ◯ |  | ◯ |  |  |
| OU | OU-3.2 | └ 違う型とみなす（false） |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  | ◯ |  |  |  |
| OU | OU-4 | **[型の表記]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ "numeric(10)" |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-4.2 | └ "numeric(10,2)" |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `reportsMissingTablesColumnsAndTypeDifferences`（日本語） — 3種類の警告の順・パスと型の違いの文言
- C02: `reportsMissingTablesColumnsAndTypeDifferences`（英語） — 列・テーブルが無い警告の文言
- C03: `reportsSchemaMismatch`（英語） — スキーマ名の違いは1件だけ
- C04: `reportsSchemaMismatch`（日本語） — スキーマ名の違いの文言
- C05: `unavailableMessages`（UNCONFIGURED・全言語） — 設定なしの警告1件・文言あり
- C06: `unavailableMessages`（TIMEOUT・全言語） — 使えない警告1件・文言あり
- C07: `unavailableMessages`（CONNECTION_FAILED・全言語） — 使えない警告1件・文言あり
- C08: `comparesTypes`（int unsigned） — unsigned を受ける
- C09: `comparesTypes`（int(10) unsigned） — 括弧付きの表記を受ける
- C10: `comparesTypes`（numeric 一致） — 精度・桁が同じ
- C11: `comparesTypes`（numeric 桁違い） — 違う
- C12: `comparesTypes`（numeric 精度違い） — 違う
- C13: `comparesTypes`（timestamp 精度 3） — 日時の精度で比べる
- C14: `comparesTypes`（timestamp と text） — 型名が違う
- C15: `comparesTypes`（text の長さ 4,294,967,295） — 大きすぎる長さは比べない
- C16: `comparesTypes`（describe 精度だけ） — 表記
- C17: `comparesTypes`（describe 精度と桁） — 表記

## 3. 変換メモ・抜け漏れ/要確認事項

- `reportsMissingTablesColumnsAndTypeDifferences` は同じ写しを日本語・英語で照合しており、確かめる中身が違うので言語ごとに2列にした（種類・順の確認は日本語の結果だけ）。`reportsSchemaMismatch` も言語ごとに2列。
- `unavailableMessages` はすべての表示言語でループしており、言語ごとの列には分けず、理由ごとに3列にした。理由ごとに1件目の種類（UNCONFIGURED → TARGET_UNCONFIGURED、TIMEOUT・CONNECTION_FAILED → TARGET_UNAVAILABLE）と、警告がちょうど1件で文言が空でないことを確かめる（以前は CONNECTION_FAILED の種類と、UNCONFIGURED・TIMEOUT の文言を確かめていなかったのを直した）。言語ごとに文言が違うことまでは見ていない。
- `comparesTypes` は比較・表記の呼び出しごとに列を分けた。長さ（varchar の長さ）が違うときの false、`describe` の長さを持つ型・長さも精度も無い型は確かめていない（長さの違いは C01 の照合で間接的に確かめている）。
- C01 の型の違いの文言は、DSL 側は見本に書いたままの型名（VARCHAR）、対象DB 側は写しの型名（varchar）で出る。
