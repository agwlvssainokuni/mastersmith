# JsonLineLogFormatterTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/logging/JsonLineLogFormatterTest.java`
- 種別: 単体テスト（Logback の LoggingEvent を組み立てて整形を直接呼ぶ）
- 対象クラス: `cherry.mastersmith.common.logging.JsonLineLogFormatter`（`format`・`appendString`）
- 仕様メモ: ログを1行1件の JSON にする（PLT-060）。項目は timestamp・level・logger・thread・message・traceId・spanId・キーと値の組の順。MDC は traceId・spanId だけを出す。メッセージの改行は ⏎ に置き換える。例外は exception に1行で載せる。文字列は制御文字・引用符・逆斜線をエスケープする。補助: `event(message, throwable[, mdc])`（WARN・thread main・時刻 0 のイベントを作る）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[ログのイベント（WARN・logger cherry.mastersmith.Test・thread main）]** |  |  |  |  |
| IN | IN-1.1 | └ MDC に traceId・spanId・それ以外のキー（other） | ◯ |  |  |  |
| IN | IN-1.2 | └ キーと値の組 code（文字列）・status（数 404） | ◯ |  |  |  |
| IN | IN-1.3 | └ メッセージに改行（CRLF・CR・LF） |  | ◯ |  |  |
| IN | IN-1.4 | └ 例外あり（IllegalStateException "boom"） |  |  | ◯ |  |
| IN | IN-2 | **[appendString の直接呼び出し]** |  |  |  |  |
| IN | IN-2.1 | └ 引用符・逆斜線・制御文字 U+0001・タブを含む文字列 |  |  |  | ◯ |
| OU | OU-1 | **[行の形]** |  |  |  |  |
| OU | OU-1.1 | └ 末尾が改行 | ◯ |  |  |  |
| OU | OU-1.2 | └ 末尾以外に改行を含まない（1行） | ◯ |  | ◯ |  |
| OU | OU-2 | **[項目]** |  |  |  |  |
| OU | OU-2.1 | └ 項目の順が timestamp・level・logger・thread・message・traceId・spanId・code・status でちょうど | ◯ |  |  |  |
| OU | OU-2.2 | └ timestamp がミリ秒まである ISO 8601 の形 | ◯ |  |  |  |
| OU | OU-2.3 | └ level が WARN | ◯ |  |  |  |
| OU | OU-2.4 | └ 数の値は数のまま（status 404） | ◯ |  |  |  |
| OU | OU-2.5 | └ MDC の traceId・spanId 以外（other）は出さない | ◯ |  |  |  |
| OU | OU-3 | **[メッセージ]** |  |  |  |  |
| OU | OU-3.1 | └ 改行を ⏎ に置き換える（a ⏎ b ⏎ c ⏎ d） |  | ◯ |  |  |
| OU | OU-4 | **[例外]** |  |  |  |  |
| OU | OU-4.1 | └ exception に例外のクラス名とメッセージを含む |  |  | ◯ |  |
| OU | OU-4.2 | └ exception にスタックの行（at …、投げたテストのメソッドの行を含む）が入る（複数行） |  |  | ◯ |  |
| OU | OU-5 | **[エスケープ]** |  |  |  |  |
| OU | OU-5.1 | └ \" \\ \u0001 \t にして引用符で囲む |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `writesOneJsonObjectPerLineWithFieldsInOrder` — 1行1件の JSON で項目の順が決まっている
- C02: `replacesNewlinesInMessage` — メッセージの改行を置き換える
- C03: `writesExceptionStackTrace` — 例外をスタックトレースごと1行で載せる
- C04: `escapesControlCharacters` — JSON の文字列のエスケープ

## 3. 変換メモ・抜け漏れ/要確認事項

- 1テスト1列。分ける必要のある独立の入力は無かった。
- `writesExceptionStackTrace` は、もとはクラス名とメッセージを含むことだけを見ていた。exception の値を行に分け、投げた所（このテストのメソッド）の `at …` の行が入ることを確かめるように直した（OU-4.2）。
- C02 は改行を含むメッセージの置き換えだけで、例外のスタックトレースの中の改行の扱いは C03 の「1行であること」で間接に確かめている。
- 未網羅: MDC に traceId・spanId が無いとき、logger・thread の値、WARN 以外の level。
