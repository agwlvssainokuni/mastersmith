# InternalDbStartupFailureIT

- 対象: `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbStartupFailureIT.java`
- 種別: 結合テスト（`SpringApplicationBuilder` でアプリ全体を起動させて失敗させ、標準出力の JSON ログを捕まえる。移行の失敗は一時の置き場の H2 のファイルで、1度起動して移行を当てた後に履歴の表を書き換えて起こす）
- 対象クラス: `InternalDbConfig`、`InternalDbStartupFailure`、`InternalDbStartupFailureReporter`
- 仕様メモ: 内部DB の起動に失敗したら、起動を止め、ERROR を1件だけ記録する（PLT-031・IDB-038）。接続先の誤り（空・対応しない種類）は `failureKind`・`settingName`（`spring.datasource.url`）・`supportedKinds`（`H2,POSTGRESQL`）を、接続の失敗は `failureKind`・`sqlState` を、移行の失敗は `failureKind`・`exceptionTypes`・`migrationVersion` を出す。接続先・利用者名・パスワード・例外の文はどこにも出さない。Spring Boot の既定の「Application run failed」の ERROR は `InternalDbStartupFailureReporter` が抑える。起動を止める例外は `InternalDbStartupException`（文は `Internal DB startup failed: <failureKind>`）。ERROR の行は、標準出力のうち `"level":"ERROR"` を含む行として数える（移行の列は、2度目の起動の前からの増えた数で数える）。移行の失敗で Flyway の `DbMigrate` が自分で ERROR を出さないよう、`application.yaml` でそのロガーを `OFF` にしている。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[起動時の `spring.datasource.url`]** | | | | | |
| IN | IN-1.1 | └ 対応しない種類（`jdbc:mysql://` に接続先のホスト名を含む） | ◯ | | | | |
| IN | IN-1.2 | └ 空 | | ◯ | | | |
| IN | IN-1.3 | └ PostgreSQL で届かない接続先（`127.0.0.1:1`、DB 名・利用者名・パスワードを指定、接続の待ちは 1 秒） | | | ◯ | | |
| IN | IN-1.4 | └ 一時の置き場の H2 のファイル（1度起動して版 1 を当て済み） | | | | ◯ | ◯ |
| IN | IN-2 | **[内部DB の移行の状態（IN-1.4 のとき）]** | | | | | |
| IN | IN-2.1 | └ 移行の履歴の行を消した（表はあるのに版 1 が未適用に見える） | | | | ◯ | |
| IN | IN-2.2 | └ 版 1 の履歴の検査値（checksum）を書き換えた | | | | | ◯ |
| OU | OU-1 | **[起動]** | | | | | |
| OU | OU-1.1 | └ 起動が `InternalDbStartupException`（根の原因）で失敗し、文が `Internal DB startup failed: <failureKind>` | ◯ | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2 | **[ERROR ログ]** | | | | | |
| OU | OU-2.1 | └ ERROR の行がちょうど1件（移行の列は、2度目の起動で増えた ERROR の行が1件） | ◯ | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2.2 | └ `"message":"Internal DB startup failed"` | ◯ | ◯ | ◯ | ◯ | |
| OU | OU-2.3 | └ `"failureKind":"UNSUPPORTED_KIND"` | ◯ | | | | |
| OU | OU-2.4 | └ `"failureKind":"EMPTY_URL"` | | ◯ | | | |
| OU | OU-2.5 | └ `"failureKind":"CONNECTION_FAILED"` | | | ◯ | | |
| OU | OU-2.6 | └ `"settingName":"spring.datasource.url"` | ◯ | ◯ | | | |
| OU | OU-2.7 | └ `"supportedKinds":"H2,POSTGRESQL"` | ◯ | ◯ | | | |
| OU | OU-2.8 | └ `"sqlState"` が `08` で始まる | | | ◯ | | |
| OU | OU-2.9 | └ その ERROR の行が `InternalDbStartupFailure` のロガーの行（Flyway の ERROR ではない） | | | | ◯ | |
| OU | OU-2.10 | └ `"failureKind":"MIGRATION_FAILED"`・`"migrationVersion":"1"`・`exceptionTypes` に `FlywayMigrateException` | | | | ◯ | |
| OU | OU-2.11 | └ `"failureKind":"MIGRATION_VALIDATION_FAILED"`・`"migrationVersion":"1"`・`FlywayValidateException` を含む | | | | | ◯ |
| OU | OU-3 | **[秘匿]** | | | | | |
| OU | OU-3.1 | └ 出力全体に接続先のホスト名が出ない | ◯ | | | | |
| OU | OU-3.2 | └ 出力全体に DB 名・利用者名・パスワードが出ない | | | ◯ | | |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `stopsWithSingleErrorForUnsupportedKind` — 対応しない種類で止まり、設定名と対応する種類を1件の ERROR で出す
- C02: `stopsWithSingleErrorForEmptyUrl` — 空の URL で止まり、`EMPTY_URL` の ERROR を1件出す
- C03: `stopsWithConnectionFailureForUnreachablePostgresql` — 届かない PostgreSQL で止まり、`CONNECTION_FAILED` と SQLState を出す
- C04: `stopsWithMigrationFailedWhenMigrationCannotBeApplied` — 移行を当てられない（表がもうある）と止まり、`MIGRATION_FAILED` と版を出す
- C05: `stopsWithMigrationValidationFailedWhenAppliedMigrationDiffers` — 当て済みの移行と食い違うと止まり、`MIGRATION_VALIDATION_FAILED` と版を出す

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 5（すべて `@Test`）→ 列 5。
- もとは OU-1.1 の `assertThatThrownBy` に型の指定が無く、C02・C03 は `message`・`settingName`・`supportedKinds` を確かめていなかった。根の原因が `InternalDbStartupException` で文に `failureKind` が入ることを全列で、C02 の `message`・`settingName`・`supportedKinds` と C03 の `message` を確かめるように直した。C03 は接続の失敗なので `settingName`・`supportedKinds` は出さない（実装）。C02 には秘匿の確かめが無い（入力に秘匿する値が無いため）。
- 移行の失敗（`MIGRATION_FAILED`・`MIGRATION_VALIDATION_FAILED`）で止まる経路の結合テスト（C04・C05）を足した。どちらも1度起動して移行を当て、止めた後に `flyway_schema_history` を JDBC で書き換えて起こす（C04 は行を消して版 1 を当て直させ、最初の `CREATE TABLE` で失敗させる。C05 は検査値を変えて `validate-on-migrate` で食い違わせる）。それぞれ2回起動するので、ほかの列より時間がかかる。
- 直した: もとは C04 で、移行の失敗で Flyway（`DbMigrate`）も自分で ERROR を1件出し、ERROR の行が2件になっていた（「ERROR を1件だけ」と食い違う `[要確認]` だった）。`application.yaml` で `org.flywaydb.core.internal.command.DbMigrate` のログを `OFF` にして ERROR を1件だけにし、C04 は分類した行だけを数える補助（`startupFailureLines`）をやめ、ERROR の行の総数が1件増えること（OU-2.1）と、その行が `InternalDbStartupFailure` のロガーの行であること（OU-2.9）を確かめる形にした。C05 はロガーを確かめていない。
- C04・C05 は秘匿の確かめをしていない（接続先は一時の置き場の H2 のファイル）。C04 の `sqlState`（H2 では `42S01`）は確かめていない。C05 は `message` を確かめていない。
- `[要確認: C03 の届かない接続先は環境（127.0.0.1 の 1 番ポート）に依存する。接続拒否で SQLState 08001 が返る前提]`
