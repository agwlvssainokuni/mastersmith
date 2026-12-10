# AdminAreaIT

- 対象: `backend/src/test/java/cherry/mastersmith/auth/AdminAreaIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: Spring Boot をランダムポートで起動し、組み込み H2（メモリ）と実際の HTTP で動かす。時計は `MutableClock` に差し替え）
- 対象クラス: `cherry.mastersmith.auth.AuthSecurityConfig`・`cherry.mastersmith.auth.BearerTokenAuthenticationFilter`・`cherry.mastersmith.auth.AdminCheckController`（管理の領域 `/api/admin/**` のアクセスの決まりと拒否の監査）
- 仕様メモ: 管理の領域（`/api/admin` 以下）へのアクセスを拒んだときだけ、監査 `audit_events` に `ACCESS_DENIED` を1要求1行で残す（AUTH-094 ほか）。`GET /api/admin/check` は管理の領域を見せてよいかの確かめで、通れば 204。管理者フラグはトークンに入れず要求ごとに DB から読む。停止中・期限切れのトークンは 401 だが監査しない。各テストの前に監査の行の番号の最大を覚え、それより後の `ACCESS_DENIED` の行だけを見る（ほかのテストの行は消さない）。時計は実時刻に戻す。補助: `TestUsers.create(email, admin)` で利用者を直接作る（パスワードは共通の見本値）、`AuthHttp.loginOk` でログインしてアクセストークンを得る、`TestUsers.setAdmin`/`setSuspended` で DB を直接書き換える。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[要求先のパス]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `/api/admin/check?x=1`（クエリ付き） | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ `/api/admin/check` |  | ◯ |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ `/api/admin/users?q=a` |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ `/api/admin`（領域の根） |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.5 | └ `/api/Admin/check`（大文字小文字が違う） |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.6 | └ 管理の領域の外（`/api/me/preferences`） |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2 | **[アクセストークン]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 無し | ◯ |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 形の壊れた値（`abc`） |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ ログインで得た有効なトークン |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| IN | IN-2.4 | └ 発行から 6 分たったトークン（有効期限 5 分を過ぎた） |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-3 | **[利用者の状態（要求の時点）]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 管理者でない |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |
| IN | IN-3.2 | └ 管理者・停止なし |  |  |  |  |  |  | ◯ |  |  |  | ◯ |
| IN | IN-3.3 | └ トークン発行の後に管理者フラグを外した |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.4 | └ 外した管理者フラグを同じトークンのまま戻した |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.5 | └ 管理者だがトークン発行の後に停止した |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 401 | ◯ | ◯ | ◯ |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-1.2 | └ 403 |  |  |  | ◯ | ◯ |  |  | ◯ |  |  |  |
| OU | OU-1.3 | └ 本文の `code` が `ACCESS_DENIED` |  |  |  | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-1.4 | └ 404 |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.5 | └ 204（管理の領域を見てよい） |  |  |  |  |  |  | ◯ |  | ◯ |  |  |
| OU | OU-1.6 | └ 本文の `code` が `AUTHENTICATION_REQUIRED` | ◯ | ◯ |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-2 | **[監査（`event_type = ACCESS_DENIED`）]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `FAILURE_REASON` が `TOKEN_MISSING` | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `REQUEST_PATH` はクエリを除いたパス | ◯ | ◯ |  | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-2.3 | └ `RESULT` が `FAILURE` | ◯ | ◯ |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.4 | └ `ENTERED_EMAIL` が空 | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `FAILURE_REASON` が `TOKEN_MALFORMED` |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ `FAILURE_REASON` が `NOT_ADMIN` |  |  |  | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-2.7 | └ `ENTERED_EMAIL` がトークンの本人のメールアドレス |  |  |  | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-2.8 | └ 1要求につき1行記録される（行の数で確かめる） | ◯ | ◯ |  | ◯ | ◯ |  |  | ◯ |  |  |  |
| OU | OU-2.9 | └ 記録されない |  |  | ◯ |  |  | ◯ | ◯ |  | ◯ | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `anonymousAndInvalidTokensAreAudited`（トークン無し）— クエリ付きの `/api/admin/check` に無認証で 401、`TOKEN_MISSING` の監査
- C02: `anonymousAndInvalidTokensAreAudited`（形の壊れたトークン）— 401、`TOKEN_MALFORMED` の監査（2要求で2行）
- C03: `outsideAdminAreaIsNotAudited` — 管理の領域の外の 401 は監査しない
- C04: `nonAdminGets403WithEmailInAudit`（`/api/admin/users`）— 管理者でない者は 403・`ACCESS_DENIED`、`NOT_ADMIN` とメールアドレスを監査
- C05: `nonAdminGets403WithEmailInAudit`（`/api/admin`）— 領域の根も 403 で、`NOT_ADMIN`・メールアドレス・`REQUEST_PATH` `/api/admin` を監査
- C06: `nonAdminGets403WithEmailInAudit`（`/api/Admin/check`）— 大文字小文字の違う道は管理の領域でなく 404、監査しない
- C07: `adminFlagIsReadPerRequest`（管理者）— 204
- C08: `adminFlagIsReadPerRequest`（フラグを外した後）— 同じトークンで 403、監査1行
- C09: `adminFlagIsReadPerRequest`（フラグを戻した後）— 同じトークンで再び 204
- C10: `expiredAndSuspendedAreNotAudited`（停止中）— 401・`AUTHENTICATION_REQUIRED`、監査しない
- C11: `expiredAndSuspendedAreNotAudited`（期限切れ）— 停止を解いてから 6 分進めると 401、監査しない

## 3. 変換メモ・抜け漏れ/要確認事項

- C01/C02 は1つのテストの2要求、C04〜C06 は1つのテストの3要求で、監査の行の数（2行）を合わせて確かめているため、OU-2.8/OU-2.9 は「行の数から導ける」ことを根拠に付けた。
- C07〜C09 と C10/C11 は同じトークンを使い回す一連のシナリオで、状態ごとに列を分けた（前段の状態を引き継ぐ）。
- 直した: C05（`/api/admin` への 403）の監査行の中身（`FAILURE_REASON` `NOT_ADMIN`・`RESULT` `FAILURE`・`ENTERED_EMAIL` 本人・`REQUEST_PATH` `/api/admin`）を確かめる。根拠は `02-errors-security.md` の SEC-002 の 3・SEC-025、`03-auth.md` の AUTH-091（`/api/admin` そのものも管理の領域）・AUTH-110（403 は `NOT_ADMIN` とその利用者のメールアドレス）・AUTH-113（要求のパスは問い合わせを除く）。
- 直した: C02 の監査の `REQUEST_PATH`・`RESULT`・`ENTERED_EMAIL`、C01/C02/C10/C11 の 401 の `code`（`AUTHENTICATION_REQUIRED`）、C05 の 403 の `code` を確かめるようにした。
- 直した: 以前は各テストの前に `ACCESS_DENIED` の監査行を全部消していた（同じ内部DB を使うほかのテストの行も消えた）。今はテストの始めの `audit_event_id` の最大より後の行だけを見る。
- 管理の領域で認証済み・管理者の要求の未定義の道（404）や 405 は `AuthApiIT` が受け持つ。
