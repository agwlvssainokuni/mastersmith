# DbFailuresMoreTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/persistence/DbFailuresMoreTest.java`
- 種別: 単体テスト（Spring を起こさない）
- 対象クラス: `cherry.mastersmith.common.persistence.DbFailures`、`cherry.mastersmith.common.error.ErrorLogging`
- 仕様メモ: `DbFailures` は内部DB の失敗の見分け（IDB-035。排他の失敗は例外の単純名・SQLState HYT00・40001・55P03・40P01・エラーコード 50200・40001、一意の違反は 23505、外部キーの違反は 23503、整合の違反は DataIntegrityViolationException か一意の違反）。`ErrorLogging` はエラー応答に変えたときのログ（ERR-015）で、`expected` は WARN（スタックトレースなし）、`unexpected` は ERROR で、排他の失敗・整合の違反なら例外の文とスタックトレースを出さず例外のクラス名だけを出す。テストの中の `LockTimeoutException` は名前だけで当たることを見るための独自の例外。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[DbFailures で判定する例外]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ SQLException・SQLState HYT00 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ SQLException・SQLState 55P03 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ SQLException・SQLState 40P01 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ SQLException・SQLState なし・エラーコード 50200 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ RuntimeException の原因に単純名 LockTimeoutException の独自の例外 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ SQLException・SQLState 23505 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.7 | └ IllegalStateException（原因なし） |  |  |  |  |  |  | ◯ |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.8 | └ DataIntegrityViolationException の原因に SQLState 23505 の SQLException |  |  |  |  |  |  |  | ◯ | ◯ |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.9 | └ SQLException・SQLState 23503 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2 | **[判定の種類]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ isLockFailure | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ isUniqueViolation |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ isForeignKeyViolation |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ isIntegrityViolation |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |
| IN | IN-3 | **[ErrorLogging の呼び出し]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ expected（VALIDATION_FAILED・400）・例外なし |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3.2 | └ expected（VALIDATION_FAILED・400）・IllegalArgumentException |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.3 | └ unexpected（INTERNAL_ERROR・500）・排他の失敗（SQLState 55P03・文に row values） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.4 | └ unexpected（INTERNAL_ERROR・500）・IllegalStateException |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.5 | └ unexpected（INTERNAL_ERROR・500）・例外なし |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[判定の戻り値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ true | ◯ | ◯ | ◯ | ◯ | ◯ |  |  | ◯ |  | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-1.2 | └ false |  |  |  |  |  | ◯ | ◯ |  | ◯ |  |  | ◯ |  |  |  |  |  |
| OU | OU-2 | **[ErrorLogging のログ（ErrorLogging のロガーに付けた ListAppender で捕まえる）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ WARN・文 Request failed（呼び出しごとに1件、呼んだ順） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-2.2 | └ ERROR・文 Request failed（呼び出しごとに1件、呼んだ順） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| OU | OU-2.3 | └ キーと値の code（VALIDATION_FAILED・INTERNAL_ERROR） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  | ◯ |  | ◯ |
| OU | OU-2.4 | └ キーと値の status（400・500） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  | ◯ |  |  |
| OU | OU-2.5 | └ 例外（スタックトレース）を付けない |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  | ◯ |
| OU | OU-2.6 | └ exceptionType を出さない（例外なし） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.7 | └ exceptionType に例外のクラス名（IllegalArgumentException） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.8 | └ exceptionClass に例外のクラス名（SQLException）を出し、どの値にも例外の文（row values）を含まない |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.9 | └ 例外（IllegalStateException・文 boom）を付け、exceptionClass を出さない |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `detectsLockFailuresAndViolations（HYT00）` — H2 の待ちの上限切れ
- C02: `detectsLockFailuresAndViolations（55P03）` — PostgreSQL の排他の取得の失敗
- C03: `detectsLockFailuresAndViolations（40P01）` — 行き詰まり
- C04: `detectsLockFailuresAndViolations（50200）` — エラーコードで当てる
- C05: `detectsLockFailuresAndViolations（LockTimeoutException）` — 原因の例外の単純名で当てる
- C06: `detectsLockFailuresAndViolations（23505 は排他でない）` — 一意の違反は排他の失敗でない
- C07: `detectsLockFailuresAndViolations（IllegalStateException は排他でない）` — ただの例外は排他の失敗でない
- C08: `detectsLockFailuresAndViolations（isUniqueViolation）` — 包まれた 23505 は一意の違反
- C09: `detectsLockFailuresAndViolations（一意の違反は外部キーでない）` — 23505 は外部キーの違反でない
- C10: `detectsLockFailuresAndViolations（isForeignKeyViolation）` — 23503 は外部キーの違反
- C11: `detectsLockFailuresAndViolations（isIntegrityViolation）` — 一意の違反は整合の違反
- C12: `detectsLockFailuresAndViolations（IllegalStateException は整合でない）` — ただの例外は整合の違反でない
- C13: `logsFailuresWithoutExceptionTextForLocks（expected・例外なし）` — WARN・例外の型なし
- C14: `logsFailuresWithoutExceptionTextForLocks（expected・例外あり）` — WARN に例外の型だけを足す
- C15: `logsFailuresWithoutExceptionTextForLocks（unexpected・排他の失敗）` — 例外の文とスタックトレースを出さず、例外のクラス名だけ
- C16: `logsFailuresWithoutExceptionTextForLocks（unexpected・ほかの例外）` — 例外（文とスタックトレース）を付ける
- C17: `logsFailuresWithoutExceptionTextForLocks（unexpected・例外なし）` — 例外なしの ERROR

## 3. 変換メモ・抜け漏れ/要確認事項

- `detectsLockFailuresAndViolations` は 12 の assert を1つずつ列（C01〜C12）に、`logsFailuresWithoutExceptionTextForLocks` は5つの呼び出しを5列（C13〜C17）に分けた。
- `logsFailuresWithoutExceptionTextForLocks` は、もとは assert もログの捕捉も無く、名前にある「排他の失敗では例外の文を出さない」ことを確かめていなかった。`ErrorLogging` のロガーに Logback の `ListAppender` を付けてログを捕まえ、5件の水準・文・キーと値・例外の有無を確かめるように直した（OU-2.1〜OU-2.9）。
- C14・C16 は code・status を、C17 は status を確かめていない（OU-2.3・OU-2.4 の空欄）。整合の違反（一意の違反）で例外の文を出さない経路は、このテストでは確かめていない。
- 未網羅: SQLState 40001・エラーコード 40001、`getNextException` の連なり、Hibernate の ConstraintViolationException。
