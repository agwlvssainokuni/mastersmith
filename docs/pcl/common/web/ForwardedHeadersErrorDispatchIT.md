# ForwardedHeadersErrorDispatchIT

- 対象: `backend/src/test/java/cherry/mastersmith/common/web/ForwardedHeadersErrorDispatchIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: H2 メモリDB・実際の HTTP 待ち受けで Spring Boot を起こす。テストだけのフィルターで 404 のエラーの転送を起こす）
- 対象クラス: `cherry.mastersmith.common.error.ProblemResponder`（`baseUrl`）・`ProblemErrorController`、転送元のヘッダーの反映の設定（`mastersmith.web.trust-forwarded-headers`）
- 仕様メモ: 転送元のヘッダーを信頼する設定では、エラー応答の `type` のベースURL に X-Forwarded-Proto・X-Forwarded-Host や標準の Forwarded ヘッダーを反映する。`/error` に回ったエラー応答でも同じ（ERR-002・ERR-014・PLT-025）。補助: `SendErrorFilterConfig`（`/test-only/send-error` に来たら `sendError(404)` する、転送元のヘッダーの反映の後・認証の前に置くテストだけのフィルター）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[設定]** |  |  |  |
| IN | IN-1.1 | └ mastersmith.web.trust-forwarded-headers=true | ◯ | ◯ | ◯ |
| IN | IN-2 | **[要求]** |  |  |  |
| IN | IN-2.1 | └ GET /test-only/send-error（フィルターの段で 404 を起こし /error に転送） | ◯ | ◯ |  |
| IN | IN-2.2 | └ GET /api/me/preferences・未認証（通常の要求の段で 401） |  |  | ◯ |
| IN | IN-3 | **[転送元のヘッダー]** |  |  |  |
| IN | IN-3.1 | └ X-Forwarded-Proto: https・X-Forwarded-Host: app.example.com | ◯ |  | ◯ |
| IN | IN-3.2 | └ Forwarded: proto=https;host=std.example.com |  | ◯ |  |
| OU | OU-1 | **[状態コード]** |  |  |  |
| OU | OU-1.1 | └ 404 | ◯ | ◯ |  |
| OU | OU-1.2 | └ 401 |  |  | ◯ |
| OU | OU-2 | **[エラー応答の本文]** |  |  |  |
| OU | OU-2.1 | └ code が NOT_FOUND | ◯ | ◯ |  |
| OU | OU-2.2 | └ type が https://app.example.com/api/problems/not-found | ◯ |  |  |
| OU | OU-2.3 | └ type が https://std.example.com/api/problems/not-found |  | ◯ |  |
| OU | OU-2.4 | └ type が https://app.example.com/api/problems/authentication-required |  |  | ◯ |
| OU | OU-2.5 | └ code が AUTHENTICATION_REQUIRED |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `errorDispatchUsesXForwardedHeaders` — エラーの転送でも X-Forwarded-* を反映
- C02: `errorDispatchUsesStandardForwardedHeader` — エラーの転送でも Forwarded を反映
- C03: `requestDispatchUsesForwardedHeaders` — 対照: 通常の要求の段でも反映

## 3. 変換メモ・抜け漏れ/要確認事項

- 1テスト1列。
- C02・C03 は、もとは code を確かめていなかった（type の末尾で同じことを暗に見ていた）。状態コードと code の両方を確かめるように直した（OU-2.1・OU-2.5）。
- 未網羅: 設定が false（既定）のときに転送元のヘッダーを無視すること、ポート（X-Forwarded-Port）の反映、通常の要求で Forwarded ヘッダーを使う場合。
