# PlatformRoutingIT

- 対象: `backend/src/test/java/cherry/mastersmith/platform/PlatformRoutingIT.java`
- 種別: 結合テスト（Spring Boot を実際の HTTP の待ち受けで起動し、メモリの H2 を内部DB にして HTTP で呼ぶ）
- 対象クラス: `SpaRoutingConfig`・`CacheControlFilter`・`AppPaths`（`common.web`）、`SecurityConfig`（`config`）、`SecurityHeaders`（`common.security`）、Actuator の公開の設定（`application.yaml`）
- 仕様メモ: 画面の配信と道の振り分け（PLT-003・ERR-016）。`/api`・`/actuator` の外の道は画面（`index.html`）を返し、ファイルがあればそれを返す。`Cache-Control` はパスで決める（PLT-004・SEC-013）: API と Actuator は `no-store`、`/assets/` の下は `public, max-age=31536000, immutable`、それ以外は `no-cache`。Actuator は `health` だけを公開し、中身は状態だけ（部品の詳細を出さない）。すべての応答にセキュリティのヘッダー（CSP に `frame-ancestors 'none'`、`nosniff`、`DENY`、`same-origin`）を付け、HSTS と Cookie は付けない。他の生成元からの CORS は許さない。テストの資源 `backend/src/test/resources/static/index.html`（本文に `test index`）と `backend/src/test/resources/static/assets/app-test1234.js`（本文に `test asset`）を配信の見本に使う。`HttpTestClient` は待ち受けのポートへ要求を送る補助。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[Actuator（GET）]** | | | | | | | | | | | | | | | | |
| IN | IN-1.1 | └ `/actuator/health` | ◯ | | | | | | | | | | | | | ◯ | | |
| IN | IN-1.2 | └ `/actuator` | | ◯ | | | | | | | | | | | | | | |
| IN | IN-1.3 | └ `/actuator/info` | | | ◯ | | | | | | | | | | | | | |
| IN | IN-1.4 | └ `/actuator/env` | | | | ◯ | | | | | | | | | | | | |
| IN | IN-1.5 | └ `/actuator/health/db`（部品ごとの状態） | | | | | ◯ | | | | | | | | | | | |
| IN | IN-2 | **[画面の道（GET）]** | | | | | | | | | | | | | | | | |
| IN | IN-2.1 | └ `/` | | | | | | ◯ | | | | | | | ◯ | | | |
| IN | IN-2.2 | └ `/admin/users`（画面の道） | | | | | | | ◯ | | | | | | | | | |
| IN | IN-2.3 | └ `/login`（画面の道） | | | | | | | | ◯ | | | | | | | | |
| IN | IN-2.4 | └ `/apix`（`/api` と前方一致するが `/api` の下ではない） | | | | | | | | | ◯ | | | | | | | |
| IN | IN-2.5 | └ `/apis`（同上） | | | | | | | | | | ◯ | | | | | | |
| IN | IN-2.6 | └ `/no-such-screen`（ファイルも画面も無い道） | | | | | | | | | | | ◯ | | | | | |
| IN | IN-3 | **[静的資源（GET）]** | | | | | | | | | | | | | | | | |
| IN | IN-3.1 | └ `/assets/app-test1234.js` | | | | | | | | | | | | ◯ | | | ◯ | |
| IN | IN-4 | **[CORS の事前要求]** | | | | | | | | | | | | | | | | |
| IN | IN-4.1 | └ `OPTIONS /api/me/preferences`（`Origin` が他の生成元、`Access-Control-Request-Method: GET`） | | | | | | | | | | | | | | | | ◯ |
| OU | OU-1 | **[状態コード]** | | | | | | | | | | | | | | | | |
| OU | OU-1.1 | └ 200 | ◯ |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| OU | OU-1.2 | └ 404（公開しない） | | ◯ | ◯ | ◯ | ◯ | | | | | | | | | | | |
| OU | OU-2 | **[本文]** | | | | | | | | | | | | | | | | |
| OU | OU-2.1 | └ `{"status":"UP"}` だけ（詳細を出さない） | ◯ | | | | | | | | | | | | | | | |
| OU | OU-2.2 | └ `index.html`（`test index` を含む） | | | | | | ◯ | | | | | | | | | | |
| OU | OU-2.3 | └ `/` と同じ本文（`index.html`） | | | | | | | ◯ | ◯ | ◯ | ◯ | ◯ | | | | | |
| OU | OU-2.4 | └ 資源のファイル（`test asset` を含む） | | | | | | | | | | | | ◯ | | | | |
| OU | OU-2.5 | └ エラー応答の code が `NOT_FOUND` |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[Cache-Control（値が1つだけ）]** | | | | | | | | | | | | | | | | |
| OU | OU-3.1 | └ `no-store` | ◯ | | | | | | | | | | | | | | | |
| OU | OU-3.2 | └ `no-cache` | | | | | | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | | | | | |
| OU | OU-3.3 | └ `public, max-age=31536000, immutable` | | | | | | | | | | | | ◯ | | | | |
| OU | OU-4 | **[セキュリティのヘッダー]** | | | | | | | | | | | | | | | | |
| OU | OU-4.1 | └ `Content-Security-Policy` に `frame-ancestors 'none'` を含む | | | | | | | | | | | | | ◯ | ◯ | ◯ | |
| OU | OU-4.2 | └ `X-Content-Type-Options: nosniff` | | | | | | | | | | | | | ◯ | ◯ | ◯ | |
| OU | OU-4.3 | └ `X-Frame-Options: DENY` | | | | | | | | | | | | | ◯ | ◯ | ◯ | |
| OU | OU-4.4 | └ `Referrer-Policy: same-origin` | | | | | | | | | | | | | ◯ | ◯ | ◯ | |
| OU | OU-4.5 | └ `Strict-Transport-Security` が無い | | | | | | | | | | | | | ◯ | ◯ | ◯ | |
| OU | OU-4.6 | └ `Set-Cookie` が無い | | | | | | | | | | | | | ◯ | ◯ | ◯ | |
| OU | OU-5 | **[CORS]** | | | | | | | | | | | | | | | | |
| OU | OU-5.1 | └ `Access-Control-Allow-Origin` が無い | | | | | | | | | | | | | | | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `healthReturnsStatusOnly` — ヘルスは状態だけを `no-store` で返す
- C02: `actuatorEndpointsOtherThanHealthAreNotPublished（/actuator）` — 一覧は公開しない
- C03: `actuatorEndpointsOtherThanHealthAreNotPublished（/actuator/info）` — info は公開しない
- C04: `actuatorEndpointsOtherThanHealthAreNotPublished（/actuator/env）` — env は公開しない
- C05: `actuatorEndpointsOtherThanHealthAreNotPublished（/actuator/health/db）` — 部品ごとの状態は公開しない
- C06: `screenUrlsReturnIndexHtml（/）` — 根は `index.html` を `no-cache` で返す
- C07: `screenUrlsReturnIndexHtml（/admin/users）` — 画面の道は `index.html`
- C08: `screenUrlsReturnIndexHtml（/login）` — 画面の道は `index.html`
- C09: `screenUrlsReturnIndexHtml（/apix）` — `/api` の下でない道は画面の扱い
- C10: `screenUrlsReturnIndexHtml（/apis）` — `/api` の下でない道は画面の扱い
- C11: `screenUrlsReturnIndexHtml（/no-such-screen）` — 知らない道も `index.html`
- C12: `assetsAreServedWithImmutableCache` — 資源は長期の変わらないキャッシュ
- C13: `securityHeadersAreOnEveryResponse（/）` — 画面の応答のセキュリティのヘッダー
- C14: `securityHeadersAreOnEveryResponse（/actuator/health）` — Actuator の応答のセキュリティのヘッダー
- C15: `securityHeadersAreOnEveryResponse（/assets/app-test1234.js）` — 資源の応答のセキュリティのヘッダー
- C16: `noCorsHeadersForOtherOrigins` — 他の生成元の CORS を許さない

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 6（すべて `@Test`）→ 列 16。メソッドの中で道を並べて確かめるもの（`actuatorEndpointsOtherThanHealthAreNotPublished` 4 件、`screenUrlsReturnIndexHtml` 6 件、`securityHeadersAreOnEveryResponse` 3 件）は道ごとに列を分けた。C07〜C11 は C06 の本文と比べる。
- C13〜C15 は、もとは状態コードを確かめていなかった。200 であることの確かめを足した（OU-1.1）。C16 は状態コードを確かめていない。C16 は事前要求が拒まれる（403 など）か通るかを見ておらず、許可のヘッダーが無いことだけを見る。
- API の応答（`/api/...` の GET）の `Cache-Control: no-store` とセキュリティのヘッダーはこのクラスでは確かめていない（Actuator の `no-store` は C01 のみ）。
- `/api` の下の存在しない道が画面にならない（JSON の 404 になる）ことはこのクラスでは確かめていない。`[要確認: 他のクラスが受け持つか]`
- 404 の応答（C02〜C05）は、もとは状態コードだけを見ていた。C02〜C04 は本文の code が `NOT_FOUND` であることの確かめを足した（OU-2.5）。C05（`/actuator/health/db`）は Actuator 自身が本文の無い 404 を返すため code が無く、状態コードだけのまま。`[要確認: 部品ごとの状態の道の 404 も、ほかの道と同じ Problem Details（NOT_FOUND）にそろえるべきか]` 404 の応答の `Cache-Control` は確かめていない。
