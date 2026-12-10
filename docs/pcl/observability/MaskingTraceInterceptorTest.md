# MaskingTraceInterceptorTest

- 対象: `backend/src/test/java/cherry/mastersmith/observability/MaskingTraceInterceptorTest.java`
- 種別: 単体テスト（Mockito で `MethodInvocation` と `Log` を差し替える）
- 対象クラス: `MaskingTraceInterceptor`
- 仕様メモ: メソッドの呼び出しの追跡（PLT-064）。`render` は引数・戻り値を文字列にする: `null` は `"null"`、数・真偽・列挙は値そのまま、`Collection`・`Map` は `{型の単純名}[size={要素数}]`、このアプリ（`cherry.mastersmith.` の下）の型で `toString` を自分で定義したもの（record を除く）はその `toString`、それ以外（文字列・record など）は `{型の単純名}[***]`。行の排他の失敗（`DbFailures.isLockFailure`。SQLState `55P03` など）の例外は、メッセージにクラスの名前だけを出し、スタックトレースを付けない。それ以外の例外はスタックトレースを付けて出す。テストの `Probe` は守られた `invokeUnderTrace` を呼ぶための包みで、入口・出口・例外の文を `ENTER $[methodName]($[arguments])` などに決める。テストの `Masked` はこのアプリの型で `toString` を自分で定義したもの、`Plain` はこのアプリの record。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[render の入力値]** | | | | | | | | | | | | |
| IN | IN-1.1 | └ `null` | ◯ | | | | | | | | | | | |
| IN | IN-1.2 | └ 数（`42`） | | ◯ | | | | | | | | | | |
| IN | IN-1.3 | └ 真偽（`true`） | | | ◯ | | | | | | | | | |
| IN | IN-1.4 | └ 列挙（`RED`） | | | | ◯ | | | | | | | | |
| IN | IN-1.5 | └ `List`（要素2つ） | | | | | ◯ | | | | | | | |
| IN | IN-1.6 | └ `Map`（要素1つ） | | | | | | ◯ | | | | | | |
| IN | IN-1.7 | └ このアプリの型で `toString` を自分で定義したもの（`Masked`） | | | | | | | ◯ | | | | | |
| IN | IN-1.8 | └ このアプリの record（`Plain`。`toString` は自動で作られる） | | | | | | | | ◯ | | | | |
| IN | IN-1.9 | └ 文字列（メールアドレスの形） | | | | | | | | | ◯ | | | |
| IN | IN-2 | **[追跡する呼び出し]** | | | | | | | | | | | | |
| IN | IN-2.1 | └ ロガーが TRACE を出せる | | | | | | | | | | ◯ | ◯ | ◯ |
| IN | IN-2.2 | └ 引数が文字列と数（`"password"`, `7`）で、戻り値が文字列 | | | | | | | | | | ◯ | | |
| IN | IN-2.3 | └ 呼び出しが行の排他の失敗（SQLState `55P03` の `SQLException`）を投げる | | | | | | | | | | | ◯ | |
| IN | IN-2.4 | └ 呼び出しがそれ以外の例外（`IllegalStateException`）を投げる | | | | | | | | | | | | ◯ |
| OU | OU-1 | **[render の結果]** | | | | | | | | | | | | |
| OU | OU-1.1 | └ `"null"` | ◯ | | | | | | | | | | | |
| OU | OU-1.2 | └ 値そのまま（`"42"`・`"true"`・`"RED"`） | | ◯ | ◯ | ◯ | | | | | | | | |
| OU | OU-1.3 | └ 末尾が `[size={要素数}]`（`[size=2]`・`[size=1]`） | | | | | ◯ | ◯ | | | | | | |
| OU | OU-1.4 | └ その型の `toString` の結果（`Masked[***]`） | | | | | | | ◯ | | | | | |
| OU | OU-1.5 | └ `{型の単純名}[***]`（`Plain[***]`・`String[***]`） | | | | | | | | ◯ | ◯ | | | |
| OU | OU-2 | **[呼び出しの結果]** | | | | | | | | | | | | |
| OU | OU-2.1 | └ 本来の戻り値をそのまま返す | | | | | | | | | | ◯ | | |
| OU | OU-2.2 | └ 投げられた例外と同じものをそのまま投げ直す | | | | | | | | | | | ◯ | ◯ |
| OU | OU-3 | **[TRACE のログ]** | | | | | | | | | | | | |
| OU | OU-3.1 | └ 入口を引数を伏せて出す（`ENTER length(String[***],7)`） | | | | | | | | | | ◯ | | |
| OU | OU-3.2 | └ 出口を戻り値を伏せて出す（`EXIT length(): String[***]`） | | | | | | | | | | ◯ | | |
| OU | OU-3.3 | └ 例外の文はクラスの名前だけ（`EXCEPTION length(): java.sql.SQLException`） | | | | | | | | | | | ◯ | |
| OU | OU-3.4 | └ 元の例外を付けた（スタックトレースの出る）形では出さない | | | | | | | | | | | ◯ | |
| OU | OU-3.5 | └ 元の例外を付けた（スタックトレースの出る）形で出す | | | | | | | | | | | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `rendersOnlySafeValues（null）` — `null` は `"null"`
- C02: `rendersOnlySafeValues（数）` — 数は値そのまま
- C03: `rendersOnlySafeValues（真偽）` — 真偽は値そのまま
- C04: `rendersOnlySafeValues（列挙）` — 列挙は名前そのまま
- C05: `rendersOnlySafeValues（List）` — 集まりは要素数だけ
- C06: `rendersOnlySafeValues（Map）` — 対応表は要素数だけ
- C07: `rendersOnlySafeValues（toString を定義したこのアプリの型）` — 自分で伏せる形にした `toString` を使う
- C08: `rendersOnlySafeValues（このアプリの record）` — record は型の名前と `***`
- C09: `rendersOnlySafeValues（文字列）` — 文字列は型の名前と `***`
- C10: `masksArgumentsAndReturnValue` — 入口・出口の行で引数と戻り値を伏せ、戻り値はそのまま返す
- C11: `lockFailureIsLoggedByClassNameWithoutStackTrace` — 行の排他の失敗はクラスの名前だけ、スタックトレース無しで出す
- C12: `otherFailureKeepsStackTrace` — それ以外の例外はスタックトレース付きで出す

## 3. 変換メモ・抜け漏れ/要確認事項

- `rendersOnlySafeValues` は入力の型ごとに独立した9つの確認なので、9列（C01〜C09）に分けた。
- OU-3.4 は `verify(log, never()).trace(anyString(), any(SQLException.class))`、OU-3.5 は `verify(log).trace(anyString(), eq(failure))` を根拠にした（`Log.trace(message, throwable)` の形で出すとスタックトレースが付く）。
- ロガーが TRACE を出せないとき（`isTraceEnabled()` が false）に何も出さないことは確かめていない。
- このアプリの型で `toString` を定義していないクラス、`Set` などほかの集まりの型は確かめていない。`render` の一部（文字列・`Long`・`List`・`null`）は `SanitizersTest.rendersOnlySafeValues` でも重ねて確かめている。
- 行の排他の失敗は SQLState `55P03` の場合だけで、例外の型の名前やエラーコードで判定する場合（`DbFailures`）は確かめていない。
