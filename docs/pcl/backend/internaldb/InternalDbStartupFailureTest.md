# InternalDbStartupFailureTest

- 対象: `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbStartupFailureTest.java`
- 種別: 単体テスト
- 対象クラス: `InternalDbStartupFailure`
- 仕様メモ: 内部DB の起動の失敗を例外の連なりから分類し、ERROR を1件だけ記録する（PLT-031・IDB-038）。分類の順は、(1) 連なりの中で最初に見つかった `SQLException` の SQLState が `08`・`28`・`3D` で始まれば `CONNECTION_FAILED`、(2) 単純名が `FlywayMigrateException` の例外があれば `MIGRATION_FAILED`（文の `V{n}__` から版を取る）、(3) SQLState が `55P03`（ロック待ちの上限切れ）なら版なしの `MIGRATION_FAILED`、(4) 単純名が `FlywayValidateException` なら `MIGRATION_VALIDATION_FAILED`（文の `migration version {n}` から版を取る）、(5) それ以外は `UNKNOWN`。連なりは 10 段まで辿る。`report` は ERROR を出し、原因を持たない `InternalDbStartupException` を返す（接続先や例外の文を外へ持ち出さないため）。テストの中の `FlywayMigrateException`・`FlywayValidateException` は、単純名で判定する実装に合わせた Flyway の例外の代わり。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[`classify` に渡す例外の連なり]** | | | | | | | | | |
| IN | IN-1.1 | └ 包んだ `SQLException` の SQLState が `08001` | ◯ | | | | | | | | |
| IN | IN-1.2 | └ 包んだ `SQLException` の SQLState が `28P01` | | ◯ | | | | | | | |
| IN | IN-1.3 | └ 包んだ `SQLException` の SQLState が `3D000` | | | ◯ | | | | | | |
| IN | IN-1.4 | └ `FlywayMigrateException`（文に `V9__`、原因は SQLState `42S22` の `SQLException`） | | | | ◯ | | | | | |
| IN | IN-1.5 | └ 包んだ `SQLException` の SQLState が `55P03`（Flyway の例外なし） | | | | | ◯ | | | | |
| IN | IN-1.6 | └ `FlywayValidateException`（文に `migration version 3`、`SQLException` なし） | | | | | | ◯ | | | |
| IN | IN-1.7 | └ どれにも当たらない例外（`IllegalStateException`、`SQLException` なし） | | | | | | | ◯ | | |
| IN | IN-2 | **[`exceptionTypes` に渡す例外]** | | | | | | | | | |
| IN | IN-2.1 | └ 16 段の連なり（`RuntimeException` 15 段の奥に `IllegalStateException`） | | | | | | | | ◯ | |
| IN | IN-3 | **[`report` に渡す例外]** | | | | | | | | | |
| IN | IN-3.1 | └ SQLState が `08001` の `SQLException` | | | | | | | | | ◯ |
| OU | OU-1 | **[分類の区分]** | | | | | | | | | |
| OU | OU-1.1 | └ `CONNECTION_FAILED` | ◯ | ◯ | ◯ | | | | | | |
| OU | OU-1.2 | └ `MIGRATION_FAILED` | | | | ◯ | ◯ | | | | |
| OU | OU-1.3 | └ `MIGRATION_VALIDATION_FAILED` | | | | | | ◯ | | | |
| OU | OU-1.4 | └ `UNKNOWN` | | | | | | | ◯ | | |
| OU | OU-2 | **[分類の SQLState]** | | | | | | | | | |
| OU | OU-2.1 | └ 連なりの中の SQLState をそのまま持つ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |
| OU | OU-2.2 | └ `null` |  |  |  |  |  | ◯ | ◯ |  |  |
| OU | OU-3 | **[分類の移行の版]** | | | | | | | | | |
| OU | OU-3.1 | └ 移行のファイル名から取った版（`9`） | | | | ◯ | | | | | |
| OU | OU-3.2 | └ 検証の失敗の文から取った版（`3`） | | | | | | ◯ | | | |
| OU | OU-3.3 | └ `null`（版なし） | | | | | ◯ | | | | |
| OU | OU-4 | **[例外の型の一覧]** | | | | | | | | | |
| OU | OU-4.1 | └ 10 件で打ち切る | | | | | | | | ◯ | |
| OU | OU-4.2 | └ 外側から並べる（先頭が `java.lang.RuntimeException`） | | | | | | | | ◯ | |
| OU | OU-5 | **[`report` の戻り値]** | | | | | | | | | |
| OU | OU-5.1 | └ 文が `Internal DB startup failed: CONNECTION_FAILED` | | | | | | | | | ◯ |
| OU | OU-5.2 | └ 原因の例外を持たない（`getCause()` が `null`） | | | | | | | | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `classifiesConnectionFailuresBySqlState（08001）` — 接続の失敗
- C02: `classifiesConnectionFailuresBySqlState（28P01）` — 認証の失敗も接続の失敗
- C03: `classifiesConnectionFailuresBySqlState（3D000）` — DB が無いのも接続の失敗
- C04: `classifiesMigrationFailureWithVersion` — 移行の失敗と版・SQLState
- C05: `classifiesLockTimeoutAsMigrationFailureWithoutVersion` — ロック待ちの上限切れは版なしの移行の失敗
- C06: `classifiesValidationFailureWithVersion` — 移行の検証の失敗と版
- C07: `classifiesOthersAsUnknown` — どれにも当たらなければ `UNKNOWN`
- C08: `listsExceptionTypesUpToDepthTen` — 例外の型の一覧は 10 段まで
- C09: `reportReturnsExceptionWithoutCause` — `report` は原因を持たない例外を返す

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 7（すべて `@Test`）→ 列 9。`classifiesConnectionFailuresBySqlState` はループの中の 3 つの SQLState が独立した入力なので 3 列に分けた。
- C05 の SQLState（`55P03`）と C06 の SQLState（`null`）は、もとは確かめていなかった。確かめを足した（OU-2.1・OU-2.2）。
- C09 の `report` が出す ERROR ログの中身（`failureKind`・`exceptionTypes`・`sqlState`）はこのテストでは確かめていない。ログの1件・秘匿は `InternalDbStartupFailureIT` が受け持つ（ただし移行の失敗の版 `migrationVersion` のログは IT にも無い）。
- 分類の優先順（接続の失敗が Flyway の例外より先）を突き合わせる組み合わせ（例: `FlywayMigrateException` の原因が SQLState `08xxx`）は無い。
- 例外の連なりが輪になっている場合（同じ例外を2度辿らない処理）は確かめていない。
