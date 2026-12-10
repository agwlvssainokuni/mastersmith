# DbFailuresTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/persistence/DbFailuresTest.java`
- 種別: 単体テスト（Spring を起こさない）
- 対象クラス: `cherry.mastersmith.common.persistence.DbFailures`
- 仕様メモ: 内部DB の失敗の見分け（IDB-035）。例外の原因の連なりを最後までたどる。排他の失敗は例外の単純名（CannotAcquireLockException など）・SQLState（HYT00・40001・55P03・40P01）・エラーコード（50200・40001）で見分ける。一意の違反は SQLState 23505、外部キーの違反は 23503。`...Of` は違反の文を大文字にして制約の名前（大文字にする）を含むかを見る（IDB-004）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[判定する例外]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ CannotAcquireLockException（Spring） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ RuntimeException の原因に SQLState 55P03 の SQLException |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ RuntimeException の原因に SQLState HY000・エラーコード 50200 の SQLException |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ 原因の無い RuntimeException |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.5 | └ DataIntegrityViolationException の原因に SQLState 23505・文に UK_USERS_EMAIL の SQLException |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |
| IN | IN-1.6 | └ SQLState 23503・文に fk_group_members_group の SQLException |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[判定の種類]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ isLockFailure | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ isUniqueViolation |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ isUniqueViolationOf("uk_users_email")（小文字で指定・文にある） |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.4 | └ isUniqueViolationOf("uk_roles_name_key")（文に無い） |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.5 | └ isIntegrityViolation |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.6 | └ isForeignKeyViolationOf("FK_GROUP_MEMBERS_GROUP")（大文字で指定・文は小文字） |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[戻り値]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ true | ◯ | ◯ | ◯ |  | ◯ | ◯ |  | ◯ | ◯ |
| OU | OU-1.2 | └ false |  |  |  | ◯ |  |  | ◯ |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `detectsLockFailures（CannotAcquireLockException）` — 例外の名前で排他の失敗
- C02: `detectsLockFailures（55P03）` — 原因の SQLState で排他の失敗
- C03: `detectsLockFailures（50200）` — 原因のエラーコードで排他の失敗
- C04: `detectsLockFailures（RuntimeException）` — ただの例外は排他の失敗でない
- C05: `detectsConstraintViolationsByName（isUniqueViolation）` — 包まれた 23505 は一意の違反
- C06: `detectsConstraintViolationsByName（isUniqueViolationOf 一致）` — 制約の名前は大文字と小文字を区別しない
- C07: `detectsConstraintViolationsByName（isUniqueViolationOf 不一致）` — ほかの制約の名前は当たらない
- C08: `detectsConstraintViolationsByName（isIntegrityViolation）` — 整合の違反に当たる
- C09: `detectsConstraintViolationsByName（isForeignKeyViolationOf）` — 外部キーの制約の名前で当てる

## 3. 変換メモ・抜け漏れ/要確認事項

- 1つの assert を1列にした（各 assert は入力と判定の種類の組が独立）。
- 排他の失敗の SQLState のうち HYT00・40P01、例外の名前による判定の独自クラスは `DbFailuresMoreTest` が受け持つ。
- 未網羅: SQLState 40001・エラーコード 40001、`getNextException` の連なり、isForeignKeyViolationOf の不一致。
