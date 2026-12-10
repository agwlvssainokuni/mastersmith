# TraceLoggingIT

- 対象: `backend/src/test/java/cherry/mastersmith/observability/TraceLoggingIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`。Spring Boot をランダムポートで起動し、組み込み H2 と実際の HTTP で動かす。`OutputCaptureExtension` で標準出力を取り込む）
- 対象クラス: `TraceConfig`、`MaskingTraceInterceptor`（呼び出し先は `LoginService`）
- 仕様メモ: web（`@RestController`）・`@Service`・`@Repository` の層のこのアプリの部品のメソッドの呼び出しを、そのクラスの名前のロガーが TRACE のときだけ出す（PLT-064）。入口は `ENTER {クラスの短い名前}#{メソッド}({引数})`、出口は `EXIT  {クラスの短い名前}#{メソッド}(): {戻り値}`（`EXIT` の後ろは空白2つ。`application.yaml` の `mastersmith.trace.*` の既定）。引数・戻り値の文字列は `String[***]` のように伏せる。テストは `logging.level.cherry.mastersmith.auth=TRACE` にし、`TestUsers.create` で利用者を内部DB に直接作って、`AuthHttp.loginOk`（`POST /api/auth/login`、200 でなければ例外）でログインする。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 |
| :--- | :--- | :--- | :---: |
| IN | IN-1 | **[ログレベル]** | |
| IN | IN-1.1 | └ `cherry.mastersmith.auth` のロガーを TRACE にする | ◯ |
| IN | IN-2 | **[操作]** | |
| IN | IN-2.1 | └ 一般の利用者を作り、正しいメールアドレスとパスワードでログインする | ◯ |
| OU | OU-1 | **[ログイン]** | |
| OU | OU-1.1 | └ ログインが成功する（200 でアクセストークンを得る） | ◯ |
| OU | OU-2 | **[標準出力の追跡]** | |
| OU | OU-2.1 | └ `ENTER LoginService#` で始まる入口の行が出る | ◯ |
| OU | OU-2.2 | └ `EXIT  LoginService#` で始まる出口の行が出る | ◯ |
| OU | OU-3 | **[秘密を出さない]** | |
| OU | OU-3.1 | └ 標準出力にパスワードが出ない | ◯ |
| OU | OU-3.2 | └ 標準出力にログインしたメールアドレスが出ない | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `tracesWithoutSecrets` — TRACE のときログインの処理の入口・出口が出て、パスワードとメールアドレスは出ない

## 3. 変換メモ・抜け漏れ/要確認事項

- 1回のログインの結果を複数の観点で確かめる一連の検証なので、1列にまとめた。OU-1.1 は `AuthHttp.loginOk` が 200 以外で例外を投げることを根拠にした。
- TRACE でないとき（既定のログレベル）に追跡の行が出ないことは、このテストでは確かめていない。
- 例外の行（`EXCEPTION ...`）や、行の排他の失敗でスタックトレースを出さない動きは、`MaskingTraceInterceptorTest` が単体で受け持つ。
- `cherry.mastersmith.auth` 以外のパッケージ（`@Repository` など）の追跡は確かめていない。
