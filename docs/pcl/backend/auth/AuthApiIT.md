# AuthApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/auth/AuthApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: Spring Boot をランダムポートで起動し、組み込み H2（メモリ）と実際の HTTP で動かす。時計は `MutableClock` に差し替え）
- 対象クラス: `cherry.mastersmith.auth.AuthController`・`LoginService`・`SessionService`・`RefreshTokenCookies`・`AccessTokenService`・`BearerTokenAuthenticationFilter`（ほか共通の誤り応答・本文の大きさの制限）
- 仕様メモ: 認証の3つの API（`POST /api/auth/login`・`POST /api/auth/session/refresh`・`POST /api/auth/session/logout`。AUTH-010〜036）とアクセストークン（HS256 の JWT、有効期限 5 分。AUTH-040〜045）。リフレッシュトークンは Cookie `mastersmith_refresh`（Path=/api/auth/session・HttpOnly・Secure・SameSite=Strict、有効 24 時間）で渡し、更新のたびに回転する。refresh/logout は `Origin` が自分の配信元と一致することを求める（AUTH-013）。ログインの失敗は利用者の有無にかかわらず同じ応答にし、理由は監査 `audit_events` にだけ残す。補助: `TestUsers.create` で利用者を DB に直接作る（パスワードは見本値 `TestUsers.PASSWORD`）、`AuthHttp.login/loginOk/refresh/logout` が各 API を呼ぶ（refresh/logout は既定で正しい `Origin` を付ける）、`MutableClock` で時刻を進める（各テストの前後で実時刻に戻す）。

## 1. マトリクス型PCL

### 1-1. ログイン（`POST /api/auth/login`）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[メールアドレス]** |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 登録済み（前後に空白を付け、大文字にして入力） | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 登録済み（そのまま） |  | ◯ |  |  |  |  |  | ◯ |
| IN | IN-1.3 | └ 未登録 |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.4 | └ 空白だけ |  |  |  | ◯ |  |  |  |  |
| IN | IN-2 | **[パスワード]** |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 正しい | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 誤り |  | ◯ | ◯ |  |  |  |  |  |
| IN | IN-2.3 | └ 73 バイト（bcrypt の 72 バイトを超える） |  |  |  |  |  |  |  | ◯ |
| IN | IN-2.4 | └ 空 |  |  |  | ◯ |  |  |  |  |
| IN | IN-3 | **[要求の形]** |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ POST・`Content-Type: application/json`・正しい JSON | ◯ | ◯ | ◯ | ◯ |  |  |  | ◯ |
| IN | IN-3.2 | └ POST・JSON が途中で切れている |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.3 | └ POST・`Content-Type: text/plain` |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.4 | └ GET |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[応答の状態]** |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 401 |  | ◯ | ◯ |  |  |  |  | ◯ |
| OU | OU-1.3 | └ 400 |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-1.4 | └ 415 |  |  |  |  |  | ◯ |  |  |
| OU | OU-1.5 | └ 405 |  |  |  |  |  |  | ◯ |  |
| OU | OU-2 | **[応答の本文・ヘッダー]** |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `accessToken` が空でない | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `expiresAt` が秒までの UTC（`yyyy-MM-ddTHH:mm:ssZ`） | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `user.email` は正規化した値（前後の空白を除き小文字） | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ `user.admin` が false・`user.theme` が `system` | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `code` が `AUTHENTICATION_FAILED` |  | ◯ | ◯ |  |  |  |  | ◯ |
| OU | OU-2.6 | └ パスワード違いと未登録で本文が同じ（`instance`・`traceId` を除く） |  | ◯ | ◯ |  |  |  |  |  |
| OU | OU-2.7 | └ `code` が `VALIDATION_FAILED`、`fieldErrors` が email REQUIRED → password REQUIRED の順 |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.8 | └ `code` が `MALFORMED_REQUEST` |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.9 | └ `code` が `METHOD_NOT_ALLOWED`、`Allow` に POST を含む |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.10 | └ `code` が `UNSUPPORTED_MEDIA_TYPE` |  |  |  |  |  | ◯ |  |  |
| OU | OU-3 | **[リフレッシュの Cookie]** |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ `Set-Cookie: mastersmith_refresh=…`（`Path=/api/auth/session`・`Max-Age=86400`・`Secure`・`HttpOnly`・`SameSite=Strict`・`Domain` 無し） | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ Cookie の値は 43 文字 | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ `Set-Cookie` が無い |  | ◯ | ◯ |  |  |  |  |  |
| OU | OU-4 | **[監査]** |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ `LOGIN_SUCCEEDED` が1件 | ◯ |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ `LOGIN_FAILED`・理由 `PASSWORD_MISMATCH` |  | ◯ |  |  |  |  |  | ◯ |
| OU | OU-4.3 | └ `LOGIN_FAILED`・理由 `USER_NOT_FOUND`・`REQUEST_PATH` が空 |  |  | ◯ |  |  |  |  |  |

### 1-2. 更新とログアウト（`/api/auth/session/*`）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[操作]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `POST /api/auth/session/refresh` | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ |  |  |  |
| IN | IN-1.2 | └ `POST /api/auth/session/logout` |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ | ◯ | ◯ |
| IN | IN-2 | **[Cookie `mastersmith_refresh`]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ ログインで得た値（未使用） | ◯ |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |
| IN | IN-2.2 | └ 回転で得た新しい値 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 回転済みの古い値（再利用） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 無し |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2.5 | └ 発行していない値 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ ログアウト済みの値 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3 | **[`Origin`]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 自分の配信元 | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-3.2 | └ 無し |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.3 | └ ほかの配信元（`http://evil.example.com`） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.4 | └ 自分の配信元を大文字にした値 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4 | **[その他の条件]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 発行から 10 分たって期限の切れたアクセストークンを `Authorization` に付ける |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-4.2 | └ 発行から 24 時間 − 1 秒 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-4.3 | └ 発行から 24 時間ちょうど |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-4.4 | └ 同じ Cookie で2つの要求を同時に送る |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4.5 | └ 同じ利用者の別のセッション（ログイン2回目）がある |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ |  | ◯ |  |  | ◯ | ◯ |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 401 |  | ◯ |  | ◯ | ◯ |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 403 |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |
| OU | OU-1.4 | └ 204 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| OU | OU-1.5 | └ 200 と 401 が1つずつ（勝つのは一方だけ） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2 | **[本文・Cookie]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 新しい Cookie の値が元の値と違う（回転） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `code` が `REFRESH_FAILED` |  | ◯ |  | ◯ | ◯ |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `Set-Cookie` に `Max-Age=0`（Cookie を消す） |  | ◯ |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.4 | └ `code` が `ORIGIN_NOT_ALLOWED`、`Set-Cookie` が無い |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.5 | └ `code` が `ORIGIN_NOT_ALLOWED` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.6 | └ 負けた側（401）の `code` が `REFRESH_FAILED` |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3 | **[事後の状態]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ ログアウトした Cookie では更新できない（401・`REFRESH_FAILED`） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.2 | └ ログアウトした側のアクセストークンは引き続き使える（`/api/admin/check` が 204） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.3 | └ 別のセッションの Cookie は更新できる（200） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.4 | └ 監査 `LOGGED_OUT` が1件 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.5 | └ 監査 `LOGGED_OUT` は増えない（1件のまま） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |

### 1-3. アクセストークンと共通の応答

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 | C36 | C37 | C38 | C39 | C40 | C41 | C42 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[アクセストークン]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `Authorization: Bearer` に有効なトークン | ◯ |  |  |  |  |  |  |  | ◯ |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 発行から 5 分 − 1 秒 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 発行から 5 分ちょうど |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ クエリ `access_token=` で渡す（ヘッダー無し） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 形の壊れた値（`abc`） |  |  |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ 本文（`sub`・`exp`）を差し替えて署名の合わない値 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.7 | └ `alg: none` で署名の無い値 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2 | **[利用者]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 管理者でない・停止なし | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2.2 | └ 管理者・停止なし |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |  |
| IN | IN-2.3 | └ ログインの後に停止した |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[要求先]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ `GET /api/admin/check` | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ `GET /api/me/preferences` |  |  |  | ◯ |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 認証を求める未定義の道（`GET /api/appearance-x`） |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ 認証を求めない道（`GET /api/problems/not-found`） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.5 | └ `POST /api/auth/login`（正しいパスワード） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.6 | └ `POST /api/auth/session/refresh`（ログインで得た Cookie） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.7 | └ `GET /api/no-such-api` |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.8 | └ `GET /api/admin/no-such-api` |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.9 | └ `GET /api/admin/`（末尾が `/`） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.10 | └ `PUT /api/admin/check`（定義に無いメソッド） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3.11 | └ `PUT /api/me/preferences` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |
| IN | IN-3.12 | └ `POST /api/admin/dsl/preview` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.13 | └ `POST /api/tables/rows/search` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-4 | **[本文の大きさ]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 1,048,577 バイト（1 MiB を 1 バイト超える） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4.2 | └ 1,048,576 バイト（ちょうど 1 MiB） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-4.3 | └ 10,485,761 バイト（10 MiB を 1 バイト超える） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.4 | └ 65,537 バイト（64 KiB を 1 バイト超える） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 403（トークンは有効、管理者でない） | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.2 | └ 401 |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 404 |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |
| OU | OU-1.4 | └ 405 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.5 | └ 413 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ |
| OU | OU-1.6 | └ 413 にならない |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2 | **[本文・ヘッダー]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `code` が `AUTHENTICATION_REQUIRED` |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `code` が `NOT_FOUND` |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |
| OU | OU-2.3 | └ `Allow` に GET を含む |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.4 | └ `code` が `PAYLOAD_TOO_LARGE`、`Cache-Control` は `no-store` だけ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.5 | └ `code` が `ACCESS_DENIED` | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.6 | └ `code` が `AUTHENTICATION_FAILED` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ `code` が `REFRESH_FAILED` |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ `code` が `METHOD_NOT_ALLOWED` |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.9 | └ `code` が `PAYLOAD_TOO_LARGE` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-3 | **[監査・DB]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 監査 `LOGIN_FAILED`・理由 `ACCOUNT_SUSPENDED` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ `refresh_tokens` の失効済みの行が無い（停止しただけでは失効させない） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `loginSucceedsWithCookieAndAudit` — 前後の空白・大文字を含むメールで 200、本文・Cookie の属性・監査を確かめる
- C02: `loginFailuresLookTheSame`（パスワード違い）— 401・`AUTHENTICATION_FAILED`、Cookie 無し、`PASSWORD_MISMATCH` の監査
- C03: `loginFailuresLookTheSame`（未登録）— C02 と同じ本文、`USER_NOT_FOUND` の監査
- C04: `loginValidationErrors`（空のメール・パスワード）— 400・`VALIDATION_FAILED`・項目の誤りの順
- C05: `loginValidationErrors`（壊れた JSON）— 400・`MALFORMED_REQUEST`
- C06: `loginValidationErrors`（text/plain）— 415・`UNSUPPORTED_MEDIA_TYPE`
- C07: `loginValidationErrors`（GET）— 405・`METHOD_NOT_ALLOWED`・`Allow`
- C08: `passwordOver72BytesCountsAsMismatch` — 72 バイトを超えるパスワードはパスワード違いとして 401・`AUTHENTICATION_FAILED`
- C09: `refreshRotatesAndRejectsReuse`（初回の更新）— 200、Cookie が変わる
- C10: `refreshRotatesAndRejectsReuse`（古い Cookie の再利用）— 401・`REFRESH_FAILED`・Cookie を消す
- C11: `refreshRotatesAndRejectsReuse`（新しい Cookie）— 再利用の後も 200
- C12: `refreshRotatesAndRejectsReuse`（Cookie 無し）— 401・`REFRESH_FAILED`
- C13: `refreshRotatesAndRejectsReuse`（未知の値）— 401・`REFRESH_FAILED`
- C14: `refreshIgnoresExpiredAccessToken` — 期限切れのアクセストークンが付いていても更新は 200
- C15: `refreshExpiresExactlyAtTtl`（24 時間 − 1 秒）— 200
- C16: `refreshExpiresExactlyAtTtl`（24 時間ちょうど）— 401・`REFRESH_FAILED`
- C17: `refreshRequiresSameOrigin`（Origin 無し）— 403・`ORIGIN_NOT_ALLOWED`
- C18: `refreshRequiresSameOrigin`（ほかの Origin でログアウト）— 403・`ORIGIN_NOT_ALLOWED`
- C19: `refreshRequiresSameOrigin`（大文字の Origin）— 200（大文字小文字を区別しない）
- C20: `concurrentRefreshLetsExactlyOneWin` — 同じ Cookie の同時の更新は一方だけ成功、負けた側は `REFRESH_FAILED`
- C21: `logoutRevokesOnlyThatCookie`（ログアウト）— 204・Cookie を消す・監査、その Cookie だけ失効
- C22: `logoutRevokesOnlyThatCookie`（ログアウト済みの Cookie で再度）— 204、監査は増えない
- C23: `logoutRevokesOnlyThatCookie`（Cookie 無し）— 204、監査は増えない
- C24: `accessTokenValidation`（発行直後）— 有効で、管理者でないので 403・`ACCESS_DENIED`
- C25: `accessTokenValidation`（5 分 − 1 秒）— まだ有効で 403・`ACCESS_DENIED`
- C26: `accessTokenValidation`（5 分ちょうど）— 401・`AUTHENTICATION_REQUIRED`
- C27: `accessTokenValidation`（クエリで渡す）— 受け付けず 401・`AUTHENTICATION_REQUIRED`
- C28: `accessTokenValidation`（`abc`）— 401・`AUTHENTICATION_REQUIRED`
- C29: `accessTokenValidation`（改ざん）— 401・`AUTHENTICATION_REQUIRED`
- C30: `accessTokenValidation`（alg none）— 401・`AUTHENTICATION_REQUIRED`
- C31: `accessTokenValidation`（認証を求めない道に壊れたトークン）— 401・`AUTHENTICATION_REQUIRED`
- C32: `accessTokenValidation`（停止後のアクセストークン）— 401・`AUTHENTICATION_REQUIRED`
- C33: `accessTokenValidation`（停止後のログイン）— 401・`AUTHENTICATION_FAILED`・`ACCOUNT_SUSPENDED` の監査
- C34: `accessTokenValidation`（停止後の更新）— 401・`REFRESH_FAILED`、リフレッシュトークンの行は失効させていない
- C35: `loggedInRequestsGetNotFoundAndMethodNotAllowed`（`/api/no-such-api`）— 404・`NOT_FOUND`
- C36: `loggedInRequestsGetNotFoundAndMethodNotAllowed`（`/api/admin/no-such-api`）— 404・`NOT_FOUND`
- C37: `loggedInRequestsGetNotFoundAndMethodNotAllowed`（`/api/admin/`）— 404・`NOT_FOUND`
- C38: `loggedInRequestsGetNotFoundAndMethodNotAllowed`（PUT）— 405・`METHOD_NOT_ALLOWED`・`Allow: GET`
- C39: `largeBodyIsRejectedAfterAuthentication`（1 MiB 超え）— 413・`PAYLOAD_TOO_LARGE`・`no-store`
- C40: `largeBodyIsRejectedAfterAuthentication`（ちょうど 1 MiB）— 413 にならない
- C41: `largeBodyIsRejectedAfterAuthentication`（管理者でない者の DSL の 10 MiB 超え）— 認可が先で 403・`ACCESS_DENIED`
- C42: `largeBodyIsRejectedAfterAuthentication`（行の検索の 64 KiB 超え）— 413・`PAYLOAD_TOO_LARGE`

## 3. 変換メモ・抜け漏れ/要確認事項

- 列が 42 あるため、ログイン・更新とログアウト・アクセストークンと共通の応答の3つの表に分けた（行の採番は表ごと）。
- 1つのテストに独立した要求が並ぶもの（`loginFailuresLookTheSame`・`loginValidationErrors`・`refreshRotatesAndRejectsReuse`・`refreshRequiresSameOrigin`・`logoutRevokesOnlyThatCookie`・`accessTokenValidation`・`loggedInRequestsGetNotFoundAndMethodNotAllowed`・`largeBodyIsRejectedAfterAuthentication`）は要求ごとに列を分けた。C09〜C11、C21〜C23、C24〜C26、C32〜C34 は前の要求の状態を引き継ぐ一連のシナリオ。
- C28〜C30 はテスト内の `for` で同じ確認を3つの値に行っているもので、値ごとに列を分けた。
- C10・C11: 古い Cookie の再利用を検知しても 401 `REFRESH_FAILED` で断るだけで、回転で得た新しい Cookie（C11）は使える。これは仕様どおり（`03-auth.md` の AUTH-029 の「再利用の検出」・注 N2: 盗まれたトークンの再利用を検知しても、その利用者のほかのリフレッシュトークンは無効にしない）。テストにもその旨のコメントを足した。
- 直した: 以前は状態コードだけだった C06・C08・C12/C13・C16・C18・C24〜C27・C31〜C34・C36〜C38・C41・C42 で本文の `code` も確かめる。C20 は負けた側の `code`（`REFRESH_FAILED`）も確かめる。
- C20 の負けた側の Cookie の扱い（`Max-Age=0` か）は確かめていない。
- C40 は「413 にならない」ことだけで、ちょうど 1 MiB の本文（JSON として不正）の応答の状態は確かめていない。
- C41 は認可（管理者でない）が本文の大きさより先に効くことの確認。管理者が DSL のプレビューに 10 MiB を超える本文を送ったときの 413 はこのクラスでは見ていない。
- ログインの連続失敗とロックは `LoginLockIT`、管理の領域の拒否の監査は `AdminAreaIT` が受け持つ。
