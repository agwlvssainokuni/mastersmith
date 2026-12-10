# ExportEnabledIT

- 対象: `backend/src/test/java/cherry/mastersmith/observability/ExportEnabledIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`。Spring Boot をランダムポートで起動し、組み込み H2（メモリ）と実際の HTTP で動かす）
- 対象クラス: `ObservabilityConfig`（`openTelemetryLogbackInstaller`）、アプリ全体の HTTP 応答
- 仕様メモ: トレース・ログ・指標の外部エクスポート（OTLP）を有効にしても、受け手が止まっていればアプリの応答は変わらない（PLT-063）。ログの外部エクスポートが有効（`management.logging.export.enabled=true`）なときだけ、Logback のルートロガーに名前 `OPEN_TELEMETRY` の OpenTelemetry アペンダーを足し、標準出力はそのまま残す。テストでは送り先をすべて `127.0.0.1:1`（待ち受けの無いポート）にしている。`ApiTestBase` は HTTP の送り手（`HttpTestClient`）と時計のリセットを用意する土台。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[起動設定]** | | | |
| IN | IN-1.1 | └ トレース・ログ・指標の外部エクスポートをすべて有効にする | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 送り先（トレース・ログ・指標）は待ち受けていない `127.0.0.1:1` | ◯ | ◯ | ◯ |
| IN | IN-2 | **[操作]** | | | |
| IN | IN-2.1 | └ `GET /api/appearance` をトークン無しで呼ぶ | ◯ | | |
| IN | IN-2.2 | └ 存在しない API `GET /api/no-such-api?token=x` をトークン無しで呼ぶ | | ◯ | |
| IN | IN-2.3 | └ 起動後の Logback のルートロガーのアペンダーを調べる | | | ◯ |
| OU | OU-1 | **[HTTP 応答]** | | | |
| OU | OU-1.1 | └ 200 を返す（受け手が止まっていても応答が変わらない） | ◯ | | |
| OU | OU-1.2 | └ 401 を返す | | ◯ | |
| OU | OU-2 | **[ログの外部送信]** | | | |
| OU | OU-2.1 | └ ルートロガーに名前 `OPEN_TELEMETRY` のアペンダーが付いている | | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `appKeepsWorkingAndSendsLogsThroughOpenTelemetry（GET /api/appearance）` — 外部エクスポートの受け手が止まっていても、通常の API が 200 を返す
- C02: `appKeepsWorkingAndSendsLogsThroughOpenTelemetry（存在しない API・問い合わせ付き）` — 受け手が止まっていても、認証の無い存在しない API への呼び出しが 401 になる
- C03: `appKeepsWorkingAndSendsLogsThroughOpenTelemetry（OPEN_TELEMETRY アペンダー）` — ログの外部エクスポートが有効なときに OpenTelemetry のアペンダーが入る

## 3. 変換メモ・抜け漏れ/要確認事項

- 1つの `@Test` に、独立した3つの確認（2つの HTTP 呼び出しとアペンダーの確認）があるため、3列に分けた。起動設定（IN-1）は3列で共通。
- C02 の `?token=x` は、外部へ送るスパン・指標から問い合わせが取り除かれること（`Sanitizers`）を起こすための入力と見えるが、このテストでは受け手が無いため送った中身は確かめていない。問い合わせの取り除きは `SanitizersTest` が単体で受け持つ。
- 外部エクスポートが無効なときに `OPEN_TELEMETRY` アペンダーが付かないこと、標準出力のアペンダーが残ることは、このテストでは確かめていない。
- `GET /api/appearance` が認証無しで 200 を返すのは `02-errors-security.md` の SEC-002 の 5（このメソッドだけ認証を求めない）、`/api/no-such-api` が認証無しで 401 になるのは SEC-002 の 6（それ以外の `/api/**` はログインが要る）。直した: テストにその旨のコメントを書いた。受け手が止まっていても応答が変わらないことは `01-platform.md` の PLT-063 の AC。送信の失敗の WARN が出ることはこのテストでは確かめていない。
