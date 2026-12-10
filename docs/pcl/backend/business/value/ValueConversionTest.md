# ValueConversionTest

- 対象: `backend/src/test/java/cherry/mastersmith/business/value/ValueConversionTest.java`
- 種別: 単体テスト（`ColumnType`・`ValueCodec` の静的メソッドを直接呼ぶ。Spring・DB は起こさない）
- 対象クラス: `cherry.mastersmith.business.value.ColumnType`、`cherry.mastersmith.business.value.ValueCodec`、`cherry.mastersmith.business.value.ValueType`
- 仕様メモ: DSL のカラムの型名（`dbType.name`）・formPart・DB 製品から、値の扱いの種類（`ValueType`）を決め（`ColumnType.of(name, formPart, …, product).valueType()`）、画面・API から来た文字をその型で解釈する（`ValueCodec.parse` → `ok()`・`error()`・`value()`）。型名は前処理で「(」から後ろを除き、整数の `unsigned` と、`timestamp(n)`・`time(n)` の後ろの時差の語（`with/without time zone`）だけを残す（BIZ-057、`ColumnType.base`）。MySQL の `tinyint(1)` と formPart `checkbox` の `tinyint`、MariaDB の `bit(1)` は真偽、MySQL の `timestamp` は時差つき日時として扱う。DB 製品が分からないと DB に依る型（`timestamp`）は OTHER。解釈の失敗の理由は `OUT_OF_RANGE`（型の範囲外）・`INVALID_VALUE`（形が違う）。ヘルパーの `type(product, name, formPart)` は valueType を返し、`parse(product, name, text)` は formPart `text` で解釈する。

## 1. マトリクス型PCL

### 1-1. 型の判定（resolvesValueTypes）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[DB 製品]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ MySQL | ◯ | ◯ | ◯ |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ MariaDB |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ PostgreSQL |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ |  |  | ◯ | ◯ |
| IN | IN-1.4 | └ 未設定（null） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |
| IN | IN-2 | **[DB の型名]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ `tinyint(1)` | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ `tinyint` |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ `bit(1)` |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ `bit(8)` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ `int(10) unsigned` |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ `timestamp` |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.7 | └ `timestamp(3) with time zone` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ `timetz` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.9 | └ `character varying(20)` |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.10 | └ `varchar(10)` |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.11 | └ `uuid` |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.12 | └ `json` |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.13 | └ `timestamp(3)` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-3 | **[formPart]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ `text` | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.2 | └ `checkbox` |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ `datetime` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-3.4 | └ 指定なし（null） |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |
| OU | OU-1 | **[`valueType()` の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ BOOLEAN | ◯ | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ INTEGER |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ BINARY |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ DATETIME_TZ |  |  |  |  |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ DATETIME |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ TIME_TZ |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.7 | └ STRING |  |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ |  |  |
| OU | OU-1.8 | └ OTHER |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-2 | **[ColumnType のほかの性質]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `equalityUsable()` が false（等しいかの比較に使えない） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.2 | └ `fractionDigits()` が 3（型名の秒の端数の桁） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

### 1-2. 型名の前処理（preprocessesTypeNames・BIZ-057）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[型名の形]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 数の型 `(p,s)` の後ろに `unsigned`（`decimal(10,2) unsigned`） | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 整数の型 `(n)` の後ろに `unsigned zerofill`（`int(10) unsigned zerofill`） |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 整数の型 `(n)` の後ろに `unsigned`、大文字・空白の重なりあり（`BIGINT(20)  UNSIGNED`。型の判定は `bigint(20) unsigned`） |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ `tinyint(1) unsigned`（formPart `text`） |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 文字の型 `(n)` の後ろに `character set utf8mb4` |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.6 | └ 浮動小数の型 `(p,s)` の後ろに `zerofill`（`double(8,2) zerofill`） |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.7 | └ `timestamp(n)`・`time(n)` の後ろに `with time zone`・`without time zone` |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |
| IN | IN-1.8 | └ timestamp・time 以外の型の後ろに `with time zone`（`numeric(10,2) with time zone`） |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-1.9 | └ 括弧の無い名（`timestamp with time zone`・`int unsigned`） |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[DB 製品（型の判定・値の解釈のとき）]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ MySQL | ◯ | ◯ |  | ◯ | ◯ |  |  |  |  |  |  |
| IN | IN-2.2 | └ MariaDB |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ PostgreSQL |  |  |  |  |  |  |  | ◯ | ◯ |  |  |
| OU | OU-1 | **[`ColumnType.base` の結果]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 「(」から後ろを除いた名（`decimal`・`varchar`・`double`・`numeric`） | ◯ |  |  |  | ◯ | ◯ |  |  |  | ◯ |  |
| OU | OU-1.2 | └ 整数の `unsigned` だけ残す（`int unsigned`・`bigint unsigned`。`zerofill` は除く） |  | ◯ | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 小文字にし、空白の重なりを1つにする |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 時差の語を残す（`timestamp with time zone`・`time without time zone`） |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-1.5 | └ 変わらない |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[`valueType()` の結果]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ DECIMAL（数の型の unsigned は無視） | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ INTEGER |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ BIG_INTEGER |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ BOOLEAN（`tinyint(1)` は unsigned でも真偽） |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ STRING |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.6 | └ TIME |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.7 | └ TIME_TZ |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3 | **[値の解釈（`ValueCodec.parse`）]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ unsigned の整数に負の値（`-1`）は `OUT_OF_RANGE` |  | ◯ |  |  |  |  |  |  |  |  |  |

### 1-3. 整数の範囲（integerRanges）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 | C36 | C37 | C38 | C39 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[型名（formPart `text`）]** |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `tinyint unsigned`（MySQL） | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ `tinyint`（MySQL） |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ `int4`（PostgreSQL） |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ `int8`（PostgreSQL） |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |
| IN | IN-1.5 | └ `bigint unsigned`（MySQL） |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.6 | └ `int`（MySQL） |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| IN | IN-2 | **[入力の文字]** |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 上限ちょうど（255、9223372036854775807） | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ 上限 + 1（256、2147483648、9223372036854775808、18446744073709551616） |  | ◯ |  |  |  | ◯ |  | ◯ | ◯ |  |  |  |
| IN | IN-2.3 | └ 下限ちょうど（-128） |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 下限 - 1（unsigned の -1、-129） |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ long にも収まらない桁（99999999999999999999） |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.6 | └ 小数点を含む（12.0） |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.7 | └ 数字以外を含む（1a） |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[`ValueCodec.parse` の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ `ok()` が true | ◯ |  |  | ◯ |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ `error()` が `OUT_OF_RANGE` |  | ◯ | ◯ |  | ◯ | ◯ |  | ◯ | ◯ | ◯ |  |  |
| OU | OU-1.3 | └ `error()` が `INVALID_VALUE` |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |

### 1-4. ほかの型の解釈と整形（parsesOtherTypes）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C40 | C41 | C42 | C43 | C44 | C45 | C46 | C47 | C48 | C49 | C50 | C51 | C52 | C53 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[型名・呼び方]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `decimal(5,2)`（MySQL） | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ `boolean`（PostgreSQL） |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ `timestamptz`（PostgreSQL） |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ `date`（PostgreSQL） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.5 | └ `timestamp`（PostgreSQL） |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ |  |  |
| IN | IN-1.6 | └ `timetz`（PostgreSQL） |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| IN | IN-1.7 | └ `LocalDateTime` を `ValueCodec.formatLocal` に直接渡す |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-2 | **[入力]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 指数表記（`1e3`） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 末尾が小数点（`1.`） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 先頭が小数点（`.5`） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 大文字の真偽（`TRUE`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 小文字の真偽（`true`） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 時差つきの日時（`2026-01-01T09:00:00+09:00`） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ 時差の無い日時（`2026-01-01T09:00:00`） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ 存在しない日付（`2026-02-30`） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.9 | └ 秒を省いた日時（`2026-01-01T10:00`） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.10 | └ 時差つきの時刻（`10:00:00+05:45`） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.11 | └ 時差も秒も無い時刻（`10:00`） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.12 | └ 末尾に 0 のある小数秒（`.1230`） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.13 | └ 小数秒 2桁（`.12`）を 3桁で整形 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.14 | └ 小数秒の無い値を 0桁で整形 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[`ValueCodec.parse` の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ `ok()` が true |  | ◯ | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ `error()` が `INVALID_VALUE` | ◯ |  |  | ◯ |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.3 | └ `value()` が true |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ `value()` が UTC に直した時点（`2026-01-01T00:00:00Z`） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ `value()` が時差 0 とみなした時点（`2026-01-01T09:00:00Z`） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2 | **[整形・桁]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `format` が `10:00:00+05:45`（時差を保つ） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.2 | └ `format` が `10:00:00+00:00`（時差 0・秒を補う） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.3 | └ `fractionDigits` が 3（末尾の 0 を数えない） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.4 | └ `formatLocal` が `2026-03-08T02:30:00.120`（指定の桁まで 0 で埋める） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.5 | └ `formatLocal` が `2026-03-08T02:30:00`（0桁なら小数点を付けない） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `resolvesValueTypes（MySQL・tinyint(1)・text）` — tinyint(1) は formPart に依らず真偽
- C02: `resolvesValueTypes（MySQL・tinyint・checkbox）` — checkbox の tinyint は真偽
- C03: `resolvesValueTypes（MySQL・tinyint・text）` — 普通の tinyint は整数
- C04: `resolvesValueTypes（MariaDB・bit(1)）` — bit(1) は真偽
- C05: `resolvesValueTypes（MariaDB・bit(8)）` — bit(8) はバイナリ
- C06: `resolvesValueTypes（MySQL・int(10) unsigned）` — unsigned の int は整数
- C07: `resolvesValueTypes（MySQL・timestamp）` — MySQL の timestamp は時差つき日時
- C08: `resolvesValueTypes（PostgreSQL・timestamp）` — PostgreSQL の timestamp は時差なし日時
- C09: `resolvesValueTypes（PostgreSQL・timestamp(3) with time zone）` — 時差つき日時
- C10: `resolvesValueTypes（PostgreSQL・timetz）` — 時差つき時刻
- C11: `resolvesValueTypes（PostgreSQL・character varying(20)）` — 文字
- C12: `resolvesValueTypes（PostgreSQL・uuid）` — 扱いの決まっていない型は OTHER
- C13: `resolvesValueTypes（製品なし・timestamp）` — 製品に依る型は製品が分からなければ OTHER
- C14: `resolvesValueTypes（製品なし・varchar(10)）` — 製品に依らない型は判定できる
- C15: `resolvesValueTypes（PostgreSQL・json の equalityUsable）` — json は等しいかの比較に使えない
- C16: `resolvesValueTypes（PostgreSQL・timestamp(3) の fractionDigits）` — 秒の端数の桁を型名から取る
- C17: `preprocessesTypeNames（decimal(10,2) unsigned）` — base は decimal、型は DECIMAL
- C18: `preprocessesTypeNames（int(10) unsigned zerofill）` — base は int unsigned、型は INTEGER、-1 は範囲外
- C19: `preprocessesTypeNames（BIGINT(20)  UNSIGNED／bigint(20) unsigned）` — 小文字・空白の正規化、BIG_INTEGER
- C20: `preprocessesTypeNames（tinyint(1) unsigned・text）` — unsigned でも真偽
- C21: `preprocessesTypeNames（varchar(10) character set utf8mb4）` — base は varchar、型は STRING
- C22: `preprocessesTypeNames（double(8,2) zerofill）` — base は double
- C23: `preprocessesTypeNames（timestamp(3) with time zone）` — 時差の語を残す
- C24: `preprocessesTypeNames（time(6) without time zone）` — 時差の語を残し、型は TIME
- C25: `preprocessesTypeNames（time(6) with time zone）` — 型は TIME_TZ
- C26: `preprocessesTypeNames（numeric(10,2) with time zone）` — timestamp・time 以外は時差の語も除く
- C27: `preprocessesTypeNames（timestamp with time zone・int unsigned）` — 括弧が無ければ変わらない
- C28: `integerRanges（tinyint unsigned・255）` — 上限ちょうどは通る
- C29: `integerRanges（tinyint unsigned・256）` — 上限 + 1 は範囲外
- C30: `integerRanges（tinyint unsigned・-1）` — unsigned に負は範囲外
- C31: `integerRanges（tinyint・-128）` — 下限ちょうどは通る
- C32: `integerRanges（tinyint・-129）` — 下限 - 1 は範囲外
- C33: `integerRanges（int4・2147483648）` — int4 の上限 + 1 は範囲外
- C34: `integerRanges（int8・9223372036854775807）` — int8 の上限ちょうどは通る
- C35: `integerRanges（int8・9223372036854775808）` — int8 の上限 + 1 は範囲外
- C36: `integerRanges（bigint unsigned・18446744073709551616）` — unsigned bigint の上限 + 1 は範囲外
- C37: `integerRanges（int・99999999999999999999）` — long を超える桁も範囲外（形の誤りではない）
- C38: `integerRanges（int・12.0）` — 小数点は形の誤り
- C39: `integerRanges（int・1a）` — 数字以外は形の誤り
- C40: `parsesOtherTypes（decimal(5,2)・1e3）` — 指数表記は受けない
- C41: `parsesOtherTypes（decimal(5,2)・1.）` — 末尾の小数点は受ける
- C42: `parsesOtherTypes（decimal(5,2)・.5）` — 先頭の小数点は受ける
- C43: `parsesOtherTypes（boolean・TRUE）` — 大文字の真偽は受けない
- C44: `parsesOtherTypes（boolean・true）` — 小文字の true は true
- C45: `parsesOtherTypes（timestamptz・+09:00 つき）` — UTC に直す
- C46: `parsesOtherTypes（timestamptz・時差なし）` — 時差 0 とみなす
- C47: `parsesOtherTypes（date・2026-02-30）` — 存在しない日付は受けない
- C48: `parsesOtherTypes（timestamp・秒なし）` — 秒を省いた日時を受ける
- C49: `parsesOtherTypes（timetz・+05:45 つき → format）` — 時差を保って整形
- C50: `parsesOtherTypes（timetz・10:00 → format）` — 時差 0・秒を補って整形
- C51: `parsesOtherTypes（timestamp・.1230 → fractionDigits）` — 末尾の 0 を除いた桁
- C52: `parsesOtherTypes（formatLocal・.12 を 3桁）` — 0 で埋めて 3桁
- C53: `parsesOtherTypes（formatLocal・0桁）` — 小数点を付けない

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4件。各メソッドに多くの独立した assert があるため、入力の組ごとに列に分け、メソッドごとに表を分けた（`resolvesValueTypes` 16列、`preprocessesTypeNames` 11列、`integerRanges` 12列、`parsesOtherTypes` 14列、計 53列）。行の採番は表ごとに独立。
- `preprocessesTypeNames` は同じ型名について `base` と `valueType`（と `parse`）を続けて確かめているので、型名ごとに1列にまとめた（C17・C18・C21・C24）。C19 は `base` の入力が `BIGINT(20)  UNSIGNED`、`valueType` の入力が `bigint(20) unsigned`（MariaDB）と少し違うが、同じ型の前処理の確認として1列にした。C27 は括弧の無い名 2つ（どちらも「変わらない」）を1列にまとめた。
- C37（`int` に 20桁）は `INVALID_VALUE` でなく `OUT_OF_RANGE` になることを確かめている。桁あふれを範囲外として扱う仕様の確認。
- C45 の比較は `OffsetDateTime.equals`（時差まで比べる）なので、解釈した値が時差 `Z`（+00:00）に直されていることまで確かめている。
- C52・C53 の値（2026-03-08 02:30:00.120・桁 0 の 02:30:00）は `07-business-data.md` の BIZ-059 の AC（MySQL `datetime(3)`・`datetime`（桁 0））の値。`DATETIME` は DB の値のまま出し時間帯で変換しない（BIZ-059）ので、地域によっては夏時間の切り替えで飛ばされる時刻でも影響しない。直した: この意図をテストのコメントに書いた。
- 未網羅: `ValueType` のうち DATE・TIME（時差なし時刻）・BIG_INTEGER の解釈の成功例、BINARY の解釈、`float`・`double` の値の解釈、文字の長さの検査は、このクラスでは扱っていない（長さ・桁の検査は `BusinessWritePostgresIT` の `validation` で API 経由に確かめている）。
- 未網羅: MariaDB の `timestamp`、`bit(n)` の n が 1・8 以外。

