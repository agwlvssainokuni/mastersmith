# BizDslTest

- 対象: `backend/src/test/java/cherry/mastersmith/business/BizDslTest.java`
- 種別: 単体テスト（Spring を起こさない。同梱のスキーマで DSL を読み込むだけ）
- 対象クラス: `cherry.mastersmith.dsl.DslLoader`（`DslSchemaValidator.bundled()` を使う）。検証の対象は業務データのテスト用 DSL（`backend/src/test/resources/cherry/mastersmith/business/` の YAML 4本）
- 仕様メモ: 業務データ（`business`）の結合テストが `TestDsl.apply` で当てる DSL が、DSL のスキーマと内容の検査を通る（`load(...).errors()` が空）ことを先に確かめる、テストの前提の確認。DSL が壊れていると結合テストの失敗の原因が分かりにくくなるのを防ぐ。各 YAML の使い道は、`biz-postgresql.yaml` が `BusinessReadPostgresIT`、`biz-mysql.yaml` が `BusinessReadMysqlIT`・`BusinessReadMariadbIT`、`biz-write-postgresql.yaml` が `BusinessWritePostgresIT`、`biz-ref-postgresql.yaml` が `BusinessReferencePostgresIT`。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[読み込む DSL（テスト用リソース）]** | | | | |
| IN | IN-1.1 | └ `biz-postgresql.yaml`（読み取りの見本。PostgreSQL） | ◯ | | | |
| IN | IN-1.2 | └ `biz-mysql.yaml`（読み取りの見本。MySQL・MariaDB） | | ◯ | | |
| IN | IN-1.3 | └ `biz-write-postgresql.yaml`（書き込みの見本） | | | ◯ | |
| IN | IN-1.4 | └ `biz-ref-postgresql.yaml`（参照の見本） | | | | ◯ |
| IN | IN-2 | **[読み込み方]** | | | | |
| IN | IN-2.1 | └ 同梱のスキーマ（`DslSchemaValidator.bundled()`）を使う `DslLoader.load` | ◯ | ◯ | ◯ | ◯ |
| OU | OU-1 | **[読み込みの結果]** | | | | |
| OU | OU-1.1 | └ `errors()` が空（スキーマ・内容の誤りが無い） | ◯ | ◯ | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `testDslsAreValid（biz-postgresql.yaml）` — 読み取り用 DSL が誤りなく読める
- C02: `testDslsAreValid（biz-mysql.yaml）` — MySQL 系の DSL が誤りなく読める
- C03: `testDslsAreValid（biz-write-postgresql.yaml）` — 書き込み用 DSL が誤りなく読める
- C04: `testDslsAreValid（biz-ref-postgresql.yaml）` — 参照用 DSL が誤りなく読める

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 1件（`testDslsAreValid`）。中のループで 4つの YAML を順に確かめており、それぞれ独立した入力なので 4列に分けた（`as(name)` で失敗時にどの YAML か分かる）。
- 誤りのある DSL を読ませる異常系はこのクラスには無い（DSL の検査そのものは `dsl` パッケージのテストの分担）。
- DSL の中身（各カラムの定義）がテストの期待どおりかは、このクラスでは見ていない。各結合テストの結果で間接に確かめる形。
