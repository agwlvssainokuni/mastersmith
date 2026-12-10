# RowValuesTest

- 対象: `backend/src/test/java/cherry/mastersmith/business/RowValuesTest.java`
- 種別: 単体テスト（`ResultSet` を Mockito で模して `RowValues.read` を直接呼ぶ。Spring・DB は起こさない）
- 対象クラス: `cherry.mastersmith.business.RowValues`
- 仕様メモ: 対象DB から読んだ1つのセルを、DSL の型（`ValueType`）に従って応答の文字に直す（BIZ-059・BIZ-062・BIZ-065）。数の型は `getBigDecimal` で読み、INTEGER・BIG_INTEGER は端数があれば切り捨てずに「読めない値」（`UnreadableValueException`、API では要求全体を 409 `BUSINESS_TARGET_DB_MISMATCH` にする。BIZ-017）とする。DECIMAL は `toPlainString` で scale のまま返す。読み出しの `SQLException` は、SQLState が `08`（接続の断絶）で始まればそのまま投げ直し、それ以外（値の変換の失敗など）と実行時例外は読めない値にする。PostgreSQL の BOOLEAN は `getBoolean` で読む。ヘルパーの `number(v)` は `getBigDecimal(1)` が v を返す ResultSet、`failing(state)` は `getBigDecimal(1)`・`getBoolean(1)` が指定の SQLState の `SQLException` を投げる ResultSet。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[読む型（DSL の ValueType）]** | | | | | | | | | | | |
| IN | IN-1.1 | └ INTEGER | ◯ | | | ◯ | ◯ | | ◯ | | | ◯ | |
| IN | IN-1.2 | └ BIG_INTEGER | | ◯ | | | | ◯ | ◯ | | | | |
| IN | IN-1.3 | └ DECIMAL | | | ◯ | | | | ◯ | | ◯ | | |
| IN | IN-1.4 | └ BOOLEAN | | | | | | | | ◯ | | | ◯ |
| IN | IN-2 | **[DB 製品]** | | | | | | | | | | | |
| IN | IN-2.1 | └ PostgreSQL | ◯ | | ◯ | ◯ | ◯ | | ◯ | ◯ | | ◯ | ◯ |
| IN | IN-2.2 | └ MySQL | | ◯ | | | | | | | ◯ | | |
| IN | IN-2.3 | └ MariaDB | | | | | | ◯ | | | | | |
| IN | IN-3 | **[セルの値・読み出しの振る舞い]** | | | | | | | | | | | |
| IN | IN-3.1 | └ 整数の値（12） | ◯ | | | | | | | | | | |
| IN | IN-3.2 | └ 端数が 0 の小数（12.00） | | ◯ | | | | | | | | | |
| IN | IN-3.3 | └ 小数（1.50） | | | ◯ | | | | | | | | |
| IN | IN-3.4 | └ NULL | | | | ◯ | | | | | | | |
| IN | IN-3.5 | └ 端数のある値（1.5、-0.1） | | | | | ◯ | ◯ | | | | | |
| IN | IN-3.6 | └ 値の変換の失敗の `SQLException`（SQLState 22003・22P02） | | | | | | | ◯ | ◯ | | | |
| IN | IN-3.7 | └ 実行時例外（`NumberFormatException`） | | | | | | | | | ◯ | | |
| IN | IN-3.8 | └ 接続の断絶の `SQLException`（SQLState 08006・08003） | | | | | | | | | | ◯ | ◯ |
| OU | OU-1 | **[戻り値]** | | | | | | | | | | | |
| OU | OU-1.1 | └ 整数の文字 `"12"`（端数 0 は整数として読める） | ◯ | ◯ | | | | | | | | | |
| OU | OU-1.2 | └ scale を保った文字 `"1.50"` | | | ◯ | | | | | | | | |
| OU | OU-1.3 | └ `null` | | | | ◯ | | | | | | | |
| OU | OU-2 | **[例外]** | | | | | | | | | | | |
| OU | OU-2.1 | └ `RowValues.UnreadableValueException`（切り捨てない・400 でなく読めない値） | | | | | ◯ | ◯ | ◯ | ◯ | ◯ | | |
| OU | OU-2.2 | └ `SQLException` をそのまま投げ直す | | | | | | | | | | ◯ | ◯ |
| OU | OU-2.3 | └ 投げ直した例外の SQLState が元のまま（08006） | | | | | | | | | | ◯ | |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `readsNumbers（INTEGER・12・PostgreSQL）` — 整数をそのまま文字にする
- C02: `readsNumbers（BIG_INTEGER・12.00・MySQL）` — 端数が 0 なら整数として読める
- C03: `readsNumbers（DECIMAL・1.50・PostgreSQL）` — 小数は scale のまま
- C04: `readsNumbers（INTEGER・NULL・PostgreSQL）` — NULL は null
- C05: `fractionIsUnreadableAsInteger（INTEGER・1.5・PostgreSQL）` — 1 に切り捨てず読めない値
- C06: `fractionIsUnreadableAsInteger（BIG_INTEGER・-0.1・MariaDB）` — 負の端数も読めない値
- C07: `conversionFailureIsUnreadable（INTEGER・BIG_INTEGER・DECIMAL × 22003）` — 数の変換の失敗は読めない値
- C08: `conversionFailureIsUnreadable（BOOLEAN・22P02・PostgreSQL）` — 真偽の変換の失敗は読めない値
- C09: `conversionFailureIsUnreadable（DECIMAL・NumberFormatException・MySQL）` — 実行時例外も読めない値
- C10: `connectionFailureIsRethrown（INTEGER・08006）` — 接続の断絶はそのまま投げ、SQLState を保つ
- C11: `connectionFailureIsRethrown（BOOLEAN・08003）` — 真偽の読み出しでも接続の断絶はそのまま投げる

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4件。各メソッドの中の独立した入力の組を列に分けた（`readsNumbers` 4列、`fractionIsUnreadableAsInteger` 2列、`conversionFailureIsUnreadable` 3列、`connectionFailureIsRethrown` 2列、計 11列）。
- C07 は 3つの型をループで同じ SQLState（22003）で確かめており、IN・OU が同じなので 1列にまとめた。
- テストのコメントの「400 でなく 409」は API の応答の話で、このクラスでは例外の型までしか見ていない。409 `BUSINESS_TARGET_DB_MISMATCH` への写しは `BusinessReadPostgresIT`（`unreadableStoredValueIsMismatch`）と `BusinessReadMysqlFamilyTestBase`（`unreadableBooleanIsMismatch`）で確かめている。
- 未網羅: MySQL・MariaDB の BOOLEAN（`getString`・`getLong` で 0/1 以外を読めない値にする分岐）、日付・時刻の型（`temporal`）、STRING・OTHER は、このクラスでは扱っていない（MySQL 系の BOOLEAN は `BusinessReadMysqlFamilyTestBase` の結合テストで間接に確かめている）。
- 未網羅: SQLState が null の `SQLException`（実装では読めない値になる）。
