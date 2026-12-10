# DslGeneratorTest

- 対象: `backend/src/test/java/cherry/mastersmith/dslmanage/DslGeneratorTest.java`
- 種別: 単体テスト（Spring を起こさず、手で組んだスキーマの写しから DSL を作り、`DslLoader` で読み戻す）
- 対象クラス: `DslGenerator`（読み戻しに `DslLoader`）
- 仕様メモ: 対象DB のスキーマの写しから既定の DSL を作る（DSL-100〜110）。同じ写しからはいつも同じバイト列を作る。表示名（DSL-103）は日本語が列・テーブルのコメント（無ければ名前）、英語が名前。型を分類し（DSL-106）、分類ごとの初期値（DSL-107）で入力部品・検索・一覧・検証を決める。コメントは制御文字を除き、空白だけなら無しとし、4,096 文字で切る（`cleanComment`）。日時の精度は既定と違うときだけ書く（`precision`）。テーブルは大文字小文字を区別せずに並べ、同じなら文字コードの順。補助の `shop()` は MySQL のスキーマ shop（テーブル emp・dept）の写しを作る。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[写し（MySQL のスキーマ shop）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ テーブル emp・dept をこの順で渡す（emp から dept への外部キーあり） | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 同じ写しからもう一度生成する |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ dept.code: varchar(10)・NOT NULL・主キー・コメント「部署コード」 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ dept.note: varchar(300)・NULL 可・コメントなし |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ emp.no: int(10) unsigned・NOT NULL・主キー |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ emp.dept_code: varchar(10)・NOT NULL・dept.code への外部キー |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.7 | └ emp.active: tinyint(1)・NOT NULL・既定値あり |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.8 | └ emp.meta: json・NULL 可・長さ 4,294,967,295 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2 | **[テーブルの並び]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ テーブル b・A・a をこの順で渡す |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[コメントの整え]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 制御文字（BEL）を含む |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 空白だけ |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.3 | └ 5,000 文字 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.4 | └ 列のコメントに改行（LF） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3.5 | └ テーブルのコメントに改行（CRLF） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4 | **[日時の精度]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ MySQL の datetime(3)（精度 3） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-4.2 | └ MySQL の datetime（精度 0） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.3 | └ PostgreSQL の timestamptz（精度 6） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[文書全体]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 先頭が「# generated from the target database schema by MasterSmith」の行と `version: 2` | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 生成した DSL を読み込むと誤りが 0 件 | ◯ |  |  |  |  |  |  |  | ◯ |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-1.3 | └ スキーマ名と日本語の表示名が shop | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ メニューがテーブル名の順（dept・emp） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 生成し直してもハッシュが同じ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[表示名]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 日本語はコメント「部署コード」、英語は列名 code |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[型]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 型名 `int unsigned` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 長さを書かない（null） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[入力部品（formPart）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ text |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ textarea |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ select |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.4 | └ checkbox |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5 | **[検索]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ 演算子 EQUALS |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.2 | └ 演算子 CHOICE |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.3 | └ 検索しない（enabled が false） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-6 | **[一覧・詳細]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.1 | └ 一覧の順 1・既定の並び ASC |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.2 | └ 一覧に出さない（visible が false・順なし） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.3 | └ 一覧の書式 NUMBER_GROUPED |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.4 | └ 一覧の順 2 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.5 | └ 一覧の順 3 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.6 | └ 詳細に出さない |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-7 | **[検証]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.1 | └ required・maxLength の順 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.2 | └ maxLength だけ |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.3 | └ 検証なし |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-8 | **[選択肢・外部キー]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-8.1 | └ 選択肢の出どころ REFERENCE、表示の列 code |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-8.2 | └ emp の外部キーが1件 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-9 | **[テーブルの並び]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-9.1 | └ A・a・b の順 |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-10 | **[コメントの整え]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-10.1 | └ 制御文字を除いた「部署コード」 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-10.2 | └ null |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-10.3 | └ 4,096 文字に切る |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-10.4 | └ 列の日本語の表示名に改行が残る |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-10.5 | └ テーブルの日本語の表示名は CR を除いて LF だけ残る |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-11 | **[日時の精度]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-11.1 | └ 3 を書く |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-11.2 | └ 書かない（null） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `generatesDefaultDslFromMysqlSchema`（文書全体） — 先頭・検証・スキーマ・メニューの順
- C02: `generatesDefaultDslFromMysqlSchema`（決まった出力） — 生成し直しても同じハッシュ
- C03: `generatesDefaultDslFromMysqlSchema`（dept.code） — 主キーの文字列の列の初期値
- C04: `generatesDefaultDslFromMysqlSchema`（dept.note） — 長い文字列の列の初期値
- C05: `generatesDefaultDslFromMysqlSchema`（emp.no） — 符号なし整数の列の初期値
- C06: `generatesDefaultDslFromMysqlSchema`（emp.dept_code） — 外部キーの列の初期値
- C07: `generatesDefaultDslFromMysqlSchema`（emp.active） — tinyint(1) の列の初期値
- C08: `generatesDefaultDslFromMysqlSchema`（emp.meta） — json の列の初期値
- C09: `sortsTablesCaseInsensitivelyThenByCodePoint` — テーブルの並び
- C10: `cleansComments`（制御文字） — 除く
- C11: `cleansComments`（空白だけ） — 無しにする
- C12: `cleansComments`（5,000 文字） — 切る
- C13: `cleansComments`（列のコメントの改行） — 表示名に残る
- C14: `cleansComments`（テーブルのコメントの CRLF） — CR を除く
- C15: `datetimePrecisionOnlyWhenDifferentFromDefault`（datetime(3)） — 書く
- C16: `datetimePrecisionOnlyWhenDifferentFromDefault`（datetime） — 書かない
- C17: `datetimePrecisionOnlyWhenDifferentFromDefault`（timestamptz） — 書かない

## 3. 変換メモ・抜け漏れ/要確認事項

- `generatesDefaultDslFromMysqlSchema` は1つの写しから作った DSL を列ごとに確かめているので、文書全体・決まった出力・列ごとに分けて8列にした。`cleansComments`・`datetimePrecisionOnlyWhenDifferentFromDefault` は入力ごとに列を分けた。
- C09・C13・C14 は生成した DSL を読み込んで使い、誤りが 0 件であることも確かめる（補助の `loadWithoutErrors`。以前は C01 だけだったのを直した）。
- C04 で note が一覧に出ない（順なし）ため、emp の dept_code・active の順が 2・3 になる。本体では長さが 255 を超える文字列を長い文字列（textarea・一覧に出さない）に分類しており、C04 はその分類の確認にあたる（255 ちょうどの境界は確かめていない）。
- 日時の精度の既定は本体で MySQL・MariaDB が 0、PostgreSQL が 6。C17 は PostgreSQL の既定と同じなので書かない。PostgreSQL で既定と違う精度（例: 3）は `backend/src/test/java/cherry/mastersmith/targetdb/SchemaSnapshotReaderIT.java` が確かめる。
- MySQL 以外（MariaDB・PostgreSQL）の型の分類は、このクラスでは C17 の精度のほかは確かめていない（`backend/src/test/java/cherry/mastersmith/targetdb/SchemaSnapshotReaderIT.java` が実際の DB で確かめる）。
