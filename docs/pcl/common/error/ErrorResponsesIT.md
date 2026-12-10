# ErrorResponsesIT

- 対象: `backend/src/test/java/cherry/mastersmith/common/error/ErrorResponsesIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: H2 メモリDB・実際の HTTP 待ち受けで Spring Boot を起こし、未認証の要求を送る）
- 対象クラス: `cherry.mastersmith.common.error.ProblemResponder`・`ProblemErrorController`、`cherry.mastersmith.common.security.ProblemAuthenticationEntryPoint`・`ProblemRequestRejectedHandler`・`SecurityHeaders`、`cherry.mastersmith.common.web.CacheControlFilter`、`cherry.mastersmith.config.SecurityConfig`
- 仕様メモ: エラー応答は RFC 9457 Problem Details に `code` と `traceId` を足した形（ERR-001〜007）で、`Content-Type: application/problem+json`・`Content-Language` なし。`type` は `{ベースURL}/api/problems/{slug}`、`instance` は問い合わせを除いたパス、`title` は Accept-Language で日本語か英語（既定は日本語）。API は未認証なら（存在しない API でも）401、`/actuator/health` と画面（`/`）は認証なしで 200。正規化されていないパスは最初に 400 REQUEST_REJECTED。API・actuator の応答の Cache-Control は `no-store` の1つだけ。セッションの Cookie は作らない。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[認証]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 未認証（Authorization なし） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[要求先]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ GET /api/me/preferences?x=1（要認証の API・問い合わせ付き） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ GET /api/me/preferences |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.3 | └ GET /api/me/navigation |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ GET /api/admin/users |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ GET /api/registration/verify |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ PUT /api/appearance（JSON の本文 {}） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ GET /api/no-such-api（存在しない API） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ GET /api/Admin/check（管理の領域と大文字と小文字だけ違う） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.9 | └ GET /actuator/health |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.10 | └ GET /（画面） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.11 | └ PUT /api/me/preferences・本文 2,000,000 バイト |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.12 | └ GET /actuator/env（公開していない actuator） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.13 | └ GET /api/admin/..;/secret |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.14 | └ GET /api/admin/./check |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.15 | └ GET /api//admin/check |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.16 | └ GET /api/admin;x/check |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.17 | └ /error を直接（GET・POST・PUT・PATCH・DELETE） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.18 | └ GET /login（画面） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-3 | **[要求のヘッダー]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ Accept-Language: en |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1 | **[状態コード]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 400 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-1.3 | └ 401 | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 404 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 500 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2 | **[応答のヘッダー]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ Content-Type: application/problem+json | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.2 | └ Cache-Control が no-store の1つだけ | ◯ |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-2.3 | └ Content-Language が無い | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ CSP に frame-ancestors 'none'・X-Content-Type-Options: nosniff・X-Frame-Options: DENY・Referrer-Policy: same-origin |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-2.5 | └ Set-Cookie が無い |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-3 | **[エラー応答の本文]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ キーが type・title・status・detail・instance・code・traceId の順でちょうど | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ type が http://localhost:{port}/api/problems/authentication-required | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ status が 401・code が AUTHENTICATION_REQUIRED（本文の status） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.4 | └ instance が問い合わせを除いたパス /api/me/preferences | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.5 | └ traceId が 16 進 32 桁 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.6 | └ title が「ログインが必要です」（日本語） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.7 | └ title が "Authentication required"（英語） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.8 | └ code が NOT_FOUND |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.9 | └ code が REQUEST_REJECTED・type が /api/problems/request-rejected で終わる・traceId がある |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-3.10 | └ code が INTERNAL_ERROR |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.11 | └ code が AUTHENTICATION_REQUIRED |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[画面の本文]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 本文に test index を含む（画面の index を返す） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `unauthenticatedApiIsProblem401` — 未認証の API は 401 の Problem Details
- C02: `titleFollowsAcceptLanguage` — title は Accept-Language に従う
- C03: `accessLevelsForAnonymousRequests（/api/me/navigation）` — 利用者の API は 401
- C04: `accessLevelsForAnonymousRequests（/api/admin/users）` — 管理の API は 401
- C05: `accessLevelsForAnonymousRequests（/api/registration/verify）` — 登録の確かめの API も未認証では 401
- C06: `accessLevelsForAnonymousRequests（PUT /api/appearance）` — 見た目の API の PUT は 401
- C07: `accessLevelsForAnonymousRequests（/api/no-such-api）` — 存在しない API も 404 でなく 401
- C08: `accessLevelsForAnonymousRequests（/api/Admin/check）` — 大文字の違う管理風のパスも 401
- C09: `accessLevelsForAnonymousRequests（/actuator/health）` — ヘルスチェックは認証なしで 200
- C10: `accessLevelsForAnonymousRequests（/）` — 画面は認証なしで 200
- C11: `unauthenticatedLargeBodyIs401NotPayloadTooLarge` — 未認証では本文の上限より認証が先（413 でなく 401）
- C12: `actuatorUnknownIs404Problem` — 公開していない actuator は 404 NOT_FOUND
- C13: `nonNormalizedPathsAreRejectedFirst（/api/admin/..;/secret）` — 正規化されないパスは 400 REQUEST_REJECTED
- C14: `nonNormalizedPathsAreRejectedFirst（/api/admin/./check）` — 同上（. を含む）
- C15: `nonNormalizedPathsAreRejectedFirst（/api//admin/check）` — 同上（// を含む）
- C16: `nonNormalizedPathsAreRejectedFirst（/api/admin;x/check）` — 同上（; を含む）
- C17: `errorPathDirectlyIs500Problem（5つのメソッド）` — /error を直接呼ぶと 500 INTERNAL_ERROR
- C18: `sessionCookieIsNeverCreated（/api/me/preferences）` — API の応答で Cookie を作らない
- C19: `sessionCookieIsNeverCreated（/login）` — 画面の応答で Cookie を作らない

## 3. 変換メモ・抜け漏れ/要確認事項

- `accessLevelsForAnonymousRequests` は8つの要求を8列（C03〜C10）に、`nonNormalizedPathsAreRejectedFirst` は4つのパスを4列（C13〜C16）に、`sessionCookieIsNeverCreated` は2つの要求を2列に分けた。
- `errorPathDirectlyIs500Problem` は GET・POST・PUT・PATCH・DELETE のループだが、IN・OU が同じなので1列（C17）にまとめた。
- もとは C02 は title だけ、C03〜C11 は状態コードだけを確かめていた。誤りの応答（C02〜C08・C11）は、補助の `assertProblem` で状態コードと code の両方を確かめるように直した（OU-1.3・OU-3.11）。C09・C10 は成功の応答なので状態コードだけ。C18 は Set-Cookie だけを確認しており、それ以外の項目は見ていない。
- C13〜C16 の type はベースURL まで含めた値ではなく末尾だけ（endsWith）を確認している。
- C11 は認証が本文の上限（`RequestBodyLimitFilter` は認証と認可の後に置く）より先に効くことの確認。
- OU-4.1 の test index はテスト用の資源の index の内容と読める（テストの資源の中身はこのクラスからは分からない）。
- 未網羅: 403（権限不足）、`Content-Language` が付かないことの英語の場合、`/error` 以外の 500 の経路。
