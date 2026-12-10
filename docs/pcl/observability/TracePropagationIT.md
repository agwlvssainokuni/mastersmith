# TracePropagationIT

- 対象: `backend/src/test/java/cherry/mastersmith/observability/TracePropagationIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`。Spring Boot の文脈を起動し、`TextMapPropagator` の部品を取り出す）
- 対象クラス: Spring Boot の自動設定で作られる `TextMapPropagator`（トレースの伝え方の設定）
- 仕様メモ: トレースの伝え方は W3C Trace Context だけで、バゲージ・B3 は使わない（PLT-062）。伝え方の部品はトレースの外部エクスポートが有効なときだけ作られるため、テストでは `management.tracing.export.enabled=true` にし、送り先を待ち受けの無い `127.0.0.1:1` にしている。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 |
| :--- | :--- | :--- | :---: |
| IN | IN-1 | **[起動設定]** | |
| IN | IN-1.1 | └ トレースの外部エクスポートを有効にする（送り先は `127.0.0.1:1`） | ◯ |
| IN | IN-2 | **[操作]** | |
| IN | IN-2.1 | └ 文脈から `TextMapPropagator` を取り出し、扱うヘッダーの名前（`fields`）を調べる | ◯ |
| OU | OU-1 | **[扱うヘッダー]** | |
| OU | OU-1.1 | └ `traceparent` を含む（W3C Trace Context） | ◯ |
| OU | OU-1.2 | └ `baggage` を含まない | ◯ |
| OU | OU-1.3 | └ `b3`・`x-b3` で始まるもの（大文字小文字を問わない）を含まない | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `usesW3cTraceContextWithoutBaggage` — 伝え方が W3C Trace Context で、バゲージ・B3 のヘッダーを扱わない

## 3. 変換メモ・抜け漏れ/要確認事項

- 1つの部品の `fields` に対する一連の確認なので1列にした。
- `tracestate` を含むかどうかは確かめていない。
- 外部エクスポートが無効なときに伝え方の部品が作られないこと（テストのコメントにある前提）は、このテストでは確かめていない。
- 実際の HTTP の要求・応答でヘッダーが伝わることは確かめていない（部品の設定だけを見る）。
