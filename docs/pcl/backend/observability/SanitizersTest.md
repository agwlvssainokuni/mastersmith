# SanitizersTest

- 対象: `backend/src/test/java/cherry/mastersmith/observability/SanitizersTest.java`
- 種別: 単体テスト（Micrometer の `KeyValues` と OpenTelemetry の `TestSpanData` を直接作って渡す）
- 対象クラス: `Sanitizers`、`MaskingTraceInterceptor`（`render`）
- 仕様メモ: 観測の記録から問い合わせの文字・例外の文を取り除く（`01-platform.md` の PLT-062）。URL を値に持つキー（`http.url`・`url.full`・`url.path`・`http.target`・`uri`）は値を `?` の前までにし、問い合わせだけを表すキー（`url.query`・`http.query`）は消す。外部へ送るスパンでは、名前の問い合わせも取り除き、例外の出来事から `exception.message`・`exception.stacktrace` を消し、状態が ERROR なら説明を空にする。`render` は追跡のログで値を伏せる（`MaskingTraceInterceptorTest` の仕様メモを参照）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[観測のキーと値（`keyValues`）]** | | | | | | | | | | |
| IN | IN-1.1 | └ URL を値に持つキー（`http.url`）の値に問い合わせ `?token=x` がある | ◯ | | | | | | | | | |
| IN | IN-1.2 | └ 問い合わせだけを表すキー（`url.query`） | | ◯ | | | | | | | | |
| IN | IN-1.3 | └ それ以外のキー（`method`） | | | ◯ | | | | | | | |
| IN | IN-2 | **[外部へ送るスパン（`span`）]** | | | | | | | | | | |
| IN | IN-2.1 | └ スパンの名前と属性 `url.full` に問い合わせがあり、属性 `url.query` もある | | | | ◯ | | | | | | |
| IN | IN-2.2 | └ `exception` の出来事に `exception.type`・`exception.message`・`exception.stacktrace` がある | | | | | ◯ | | | | | |
| IN | IN-2.3 | └ 状態が ERROR で、説明に例外の文がある | | | | | | ◯ | | | | |
| IN | IN-3 | **[render の入力値]** | | | | | | | | | | |
| IN | IN-3.1 | └ 文字列 | | | | | | | ◯ | | | |
| IN | IN-3.2 | └ 数（`Long`） | | | | | | | | ◯ | | |
| IN | IN-3.3 | └ `List`（要素2つ） | | | | | | | | | ◯ | |
| IN | IN-3.4 | └ `null` | | | | | | | | | | ◯ |
| OU | OU-1 | **[keyValues の結果]** | | | | | | | | | | |
| OU | OU-1.1 | └ キーは残り、値は `?` の前まで（`/api/no-such-api`） | ◯ | | | | | | | | | |
| OU | OU-1.2 | └ キーごと消える | | ◯ | | | | | | | | |
| OU | OU-1.3 | └ キーが残る | | | ◯ | | | | | | | |
| OU | OU-2 | **[span の結果]** | | | | | | | | | | |
| OU | OU-2.1 | └ `url.full` は `?` の前まで（`http://h/api/x`） | | | | ◯ | | | | | | |
| OU | OU-2.2 | └ スパンの文字列の表現に `token=x` が出ない（名前・`url.query` を含めて） | | | | ◯ | | | | | | |
| OU | OU-2.3 | └ `exception.type` は残る | | | | | ◯ | | | | | |
| OU | OU-2.4 | └ スパンの文字列の表現に例外の文（`secret value`）が出ない | | | | | ◯ | ◯ | | | | |
| OU | OU-2.5 | └ 状態のコードは ERROR のまま | | | | | | ◯ | | | | |
| OU | OU-2.6 | └ 状態の説明は空 | | | | | | ◯ | | | | |
| OU | OU-2.7 | └ スパンの名前は `?` の前まで（`GET /api/x`） | | | | ◯ | | | | | | |
| OU | OU-2.8 | └ 属性 `url.query` が無い | | | | ◯ | | | | | | |
| OU | OU-2.9 | └ 例外の出来事の属性に `exception.message`・`exception.stacktrace` が無く、`exception.type` の1つだけ | | | | | ◯ | | | | | |
| OU | OU-3 | **[render の結果]** | | | | | | | | | | |
| OU | OU-3.1 | └ `String[***]` | | | | | | | ◯ | | | |
| OU | OU-3.2 | └ 値そのまま（`"42"`） | | | | | | | | ◯ | | |
| OU | OU-3.3 | └ 末尾が `[size=2]` | | | | | | | | | ◯ | |
| OU | OU-3.4 | └ `"null"` | | | | | | | | | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `stripsQueriesFromKeyValues（http.url）` — URL の値から問い合わせを取り除く
- C02: `stripsQueriesFromKeyValues（url.query）` — 問い合わせだけのキーを消す
- C03: `stripsQueriesFromKeyValues（method）` — 関係の無いキーは残す
- C04: `removesExceptionDetailsFromSpans（問い合わせ）` — スパンの名前・URL の属性から問い合わせを取り除き、問い合わせの属性を消す
- C05: `removesExceptionDetailsFromSpans（例外の出来事）` — 例外の型は残し、例外の文を消す
- C06: `removesExceptionDetailsFromSpans（状態）` — ERROR は残し、説明を空にする
- C07: `rendersOnlySafeValues（文字列）` — 文字列は型の名前と `***`
- C08: `rendersOnlySafeValues（Long）` — 数は値そのまま
- C09: `rendersOnlySafeValues（List）` — 集まりは要素数だけ
- C10: `rendersOnlySafeValues（null）` — `null` は `"null"`

## 3. 変換メモ・抜け漏れ/要確認事項

- `stripsQueriesFromKeyValues` は1回の呼び出しに3つのキーを入れ、キーごとに扱いが違うので3列に分けた。C03 はキーが残ることだけを確かめ、値（`GET`）は確かめていない。
- `removesExceptionDetailsFromSpans` は1つのスパンに問い合わせ・例外の出来事・状態を入れ、確かめる観点が独立しているので3列に分けた。`secret value` は `exception.message` と状態の説明の両方に入れてあり、文字列の表現に出ないことの確認（OU-2.4）は C05・C06 の両方の根拠にした。
- 直した: OU-2.2・OU-2.4 はスパンの `toString` に頼ったまとめての確認なので、項目ごとの確認を足した（OU-2.7〜OU-2.9）。`url.query` の消去・`exception.message`・`exception.stacktrace` の消去は `01-platform.md` の PLT-062（「問い合わせだけを表す属性（`url.query`・`http.query`）は消します」「`exception.message`・`exception.stacktrace` を取り除き、`exception.type` だけを残します」）。スパンの名前の問い合わせの取り除き（OU-2.7）は仕様が属性についてだけ決めているもので、本体の作りを確かめている（テストのコメントにそう書いた）。
- `rendersOnlySafeValues` は `MaskingTraceInterceptor.render` の確認で、`MaskingTraceInterceptorTest.rendersOnlySafeValues` と重なる。4つの入力ごとに4列（C07〜C10）に分けた。
- `Sanitizers.attributes` の、URL を値に持つキーで値が文字列でない場合、`url.path`・`http.target`・`uri`・`http.query` の各キー、ERROR 以外の状態がそのまま残ること、ログの記録の伏せ字（`redactLogAttributes`・`logRecord`）は、このクラスでは確かめていない（伏せ字は `RedactingLogRecordExporterTest` が受け持つ）。
