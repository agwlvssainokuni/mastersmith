# UserAdminApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/user/UserAdminApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`＋`ApiTestBase`: Spring Boot をランダムポートで起動し、組み込み H2（メモリ）と実際の HTTP で動かす。時計は `MutableClock` に差し替え）
- 対象クラス: `cherry.mastersmith.user.UserAdminController`・`UserAdminService`
- 仕様メモ: 利用者の管理の API（USR-032〜042。管理者だけ）。一覧 `GET /api/admin/users?q=&page=`（USR-033・USR-034: メールアドレス・氏名の部分一致で大文字小文字を区別せず、`%`・`_` は文字として扱う。1ページ 20 件、1行 11 項目。ロック中かは `locked_until` と今の比較）。氏名と言語の変更 `PUT /api/admin/users/{id}/profile`（USR-035）。5つの操作 `POST /api/admin/users/{id}/{grant-admin|revoke-admin|suspend|resume|reset-login-failures}`（USR-036〜042）: 自分への操作・停止中の相手への管理者の付け外しや再開・変化の無い操作を拒み、最後の有効な管理者（管理者で停止なし）を残す。拒否と成功は監査に残す。停止ではリフレッシュトークンを全部失効させる。補助: `admin(prefix)` は管理者を作ってログインし（`Actor`: ID・メールアドレス・アクセストークン）、`q(v)` は URL の符号化、`auditReason(type, target)` は対象の最後の監査の失敗理由（無ければ結果）。`ApiTestBase.call` は Bearer と JSON を付けて送る。`assertProblem(r, status, code)` は誤りの応答の状態コードと `code` を両方確かめ、`assertRejected(op, actor, target, code)` は本体の `UserAdminService.operate` を直に呼んで `ApiException` の code を確かめる。`clearedAdmins` は管理者フラグを全部外したテストが外した利用者で、`@AfterEach` で管理者に戻す。

## 1. マトリクス型PCL

### 1-1. 利用者の一覧

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[検索の語 `q`]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ メールアドレスの一部を大文字にした値 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 氏名の一部（`%` を含む） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 氏名の一部の `%` の前に `_` を足した値 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ 空白だけ |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 254 文字 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ 255 文字 |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |
| IN | IN-1.7 | └ 登録済みの利用者のメールアドレス |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-2 | **[ページ `page`]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 指定なし | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  | ◯ | ◯ |
| IN | IN-2.2 | └ 範囲の外の数（`0`・`-1`・`1234567890`） |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |
| IN | IN-2.3 | └ 数でない（`a`・空） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.4 | └ 先頭に 0 の付いた `0001` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.5 | └ データより後ろ（`999999999`） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3 | **[検索される利用者のロックの状態]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 連続失敗 5・`locked_until` が今の 1 秒後 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.2 | └ 連続失敗 5・`locked_until` が今と同じ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ |  |  |  | ◯ |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.2 | └ 400 |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |
| OU | OU-2 | **[本文]** |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `total` が 1 | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `size` が 20 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ 行の項目は11個（`userId`・`email`・`displayName`・`language`・`admin`・`suspended`・`locked`・`lockedUntil`・`resettable`・`registeredAt`・`self` の順） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ 他人の行の `self` が false | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `total` が 0（`_` を1文字の代わりにしない） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ `total` が 2 以上（条件なしとして扱う） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ `fieldErrors` が q TOO_LONG |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ `fieldErrors` が無い（page の誤りとして返す） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.9 | └ `items` が 0 件 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.10 | └ `locked` が true・`lockedUntil` が `locked_until` の ISO 形式 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.11 | └ `locked` が false・`lockedUntil` が null |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2.12 | └ `resettable` が true（連続失敗が残っている） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2.13 | └ `code` が `VALIDATION_FAILED` |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |

### 1-2. 氏名と言語の変更

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C14 | C15 | C16 | C17 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[対象の利用者 ID]** |  |  |  |  |
| IN | IN-1.1 | └ 存在する | ◯ |  |  |  |
| IN | IN-1.2 | └ 存在しない（`99999999`） |  | ◯ | ◯ |  |
| IN | IN-1.3 | └ 数でない（`abc`） |  |  |  | ◯ |
| IN | IN-2 | **[本文]** |  |  |  |  |
| IN | IN-2.1 | └ 氏名の前後に空白・言語 `en`・`admin` に true | ◯ |  |  |  |
| IN | IN-2.2 | └ 氏名 `x`・言語 `en` |  | ◯ |  | ◯ |
| IN | IN-2.3 | └ 氏名が空・言語 `en` |  |  | ◯ |  |
| OU | OU-1 | **[応答]** |  |  |  |  |
| OU | OU-1.1 | └ 204 | ◯ |  |  |  |
| OU | OU-1.2 | └ 404 |  | ◯ |  |  |
| OU | OU-1.3 | └ 400（入力の誤りを存在の確認より先に返す） |  |  | ◯ | ◯ |
| OU | OU-2 | **[`users` の行]** |  |  |  |  |
| OU | OU-2.1 | └ `display_name` が前後の空白を除いた値 | ◯ |  |  |  |
| OU | OU-2.2 | └ `language` が `en` | ◯ |  |  |  |
| OU | OU-2.3 | └ `admin_flag` が false のまま（本文の `admin` を無視） | ◯ |  |  |  |

### 1-3. 5つの操作

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 | C36 | C37 | C38 | C39 | C40 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[操作]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `grant-admin` | ◯ | ◯ |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-1.2 | └ `revoke-admin` |  |  | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |  |  | ◯ | ◯ |  |  | ◯ |  |  |
| IN | IN-1.3 | └ `suspend` |  |  |  | ◯ |  |  |  |  |  | ◯ |  | ◯ | ◯ |  |  |  |  |  | ◯ | ◯ |  | ◯ |  |
| IN | IN-1.4 | └ `resume` |  |  |  |  |  | ◯ | ◯ |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ `reset-login-failures` |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |
| IN | IN-2 | **[対象]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 他人・管理者でない・停止なし | ◯ |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  | ◯ |
| IN | IN-2.2 | └ 他人・管理者・停止なし |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.3 | └ 他人・管理者でない・停止中 |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 他人・管理者・停止中 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.5 | └ 自分 |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 存在しない（ID `0`） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ 数でない（ID `abc`） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ 他人・5 回の失敗でロック中（正しいパスワードでも 401） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.9 | └ 有効な管理者どうしで互いを対象にする |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.10 | └ 最後の有効な管理者（A） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| IN | IN-3 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 対象はログイン済み（アクセストークンとリフレッシュ Cookie を持つ） | ◯ |  | ◯ | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 自分に連続失敗が無い |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 有効な管理者が A・B の2人だけ（ほかの利用者の管理者フラグは外し、テストの後に戻す） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  | ◯ |  |  |  |
| IN | IN-3.4 | └ 2つの要求を同時に送る |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.5 | └ 有効な管理者は A だけ（B は管理者を外された） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| IN | IN-3.6 | └ 自分に連続失敗が1回ある（誤ったパスワードで1回ログインに失敗） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-4 | **[呼び方]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ HTTP（管理者のアクセストークン） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-4.2 | └ 本体のサービス `UserAdminService.operate` を直に呼ぶ（要求した者は管理者でない B） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 204 | ◯ |  | ◯ | ◯ |  | ◯ |  |  |  |  |  |  |  |  | ◯ | ◯ |  | ◯ | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 409・`code` が `USER_ADMIN_NO_CHANGE` |  | ◯ |  |  |  |  | ◯ |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 409・`code` が `USER_ADMIN_TARGET_SUSPENDED` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.4 | └ 409・`code` が `USER_ADMIN_SELF_OPERATION` |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 404・`code` が `USER_NOT_FOUND` |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ 400 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.7 | └ 204 が1つあり、2つの状態コードが重ならない |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.8 | └ 負けた側は 409 `USER_ADMIN_LAST_ADMIN`・409 `USER_ADMIN_BUSY`・401 `AUTHENTICATION_REQUIRED` のどれか |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.9 | └ `ApiException` の code が `USER_ADMIN_LAST_ADMIN` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-1.10 | └ `ApiException` の code が `ACCESS_DENIED` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[監査（対象の最後の行の理由、無ければ結果）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `USER_ADMIN_GRANTED`・`SUCCESS` | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `USER_ADMIN_GRANTED`・理由 `NO_CHANGE` |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `USER_SUSPENDED`・理由 `USER_NOT_FOUND`（対象 ID 0） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ `LOGIN_FAILURES_RESET`・`SUCCESS` |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `USER_ADMIN_REVOKED`・`SUCCESS` |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ `USER_SUSPENDED`・`SUCCESS` |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ `USER_ADMIN_GRANTED`・理由 `TARGET_SUSPENDED` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ `USER_RESUMED`・`SUCCESS` |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.9 | └ `USER_RESUMED`・理由 `NO_CHANGE` |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.10 | └ 操作の種類（`USER_ADMIN_GRANTED`・`USER_ADMIN_REVOKED`・`USER_SUSPENDED`・`USER_RESUMED`）ごとに理由 `SELF_OPERATION` |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.11 | └ `USER_ADMIN_REVOKED`・理由 `LAST_ACTIVE_ADMIN` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.12 | └ `USER_SUSPENDED`・理由 `LAST_ACTIVE_ADMIN` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.13 | └ `USER_ADMIN_GRANTED`・理由 `NOT_ADMIN` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2.14 | └ `LOGIN_FAILURES_RESET`・理由 `NO_CHANGE`（自分） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[対象への効き目]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 対象の既存のアクセストークンで `/api/admin/check` が 204（すぐ管理者になる） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 対象の既存のアクセストークンで `/api/admin/users` が 403 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ 対象の既存のアクセストークンで `/api/me/preferences` が 200 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.4 | └ 対象の既存のアクセストークンが 401 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.5 | └ 対象の既存のリフレッシュ Cookie での更新が 401（失効、再開しても戻らない） |  |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.6 | └ 対象が正しいパスワードでログインして 200 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.7 | └ 有効な管理者がちょうど1人残る |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.8 | └ A の `admin_flag` が true・`suspended` が false のまま |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-3.9 | └ 自分の `login_attempt_states` の `consecutive_failures` が 0 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |

### 1-4. 管理者でない者の拒否

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C41 | C42 | C43 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |
| IN | IN-1.1 | └ 管理者でない利用者でログインし、管理者でない・停止なしの他人を対象にする | ◯ | ◯ | ◯ |
| IN | IN-2 | **[要求]** |  |  |  |
| IN | IN-2.1 | └ 一覧 `GET /api/admin/users` | ◯ |  |  |
| IN | IN-2.2 | └ 氏名と言語の変更（氏名 `x`） |  | ◯ |  |
| IN | IN-2.3 | └ `grant-admin`・`suspend` |  |  | ◯ |
| OU | OU-1 | **[結果]** |  |  |  |
| OU | OU-1.1 | └ 403・`code` が `ACCESS_DENIED` | ◯ | ◯ | ◯ |
| OU | OU-1.2 | └ 対象の `display_name` が `x` でなく、`admin_flag`・`suspended` が false のまま |  | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `listsUsersWithSearchAndPaging`（大文字のメールアドレスで検索）— 1件、ページの大きさ、行の項目
- C02: `listsUsersWithSearchAndPaging`（`%` を含む氏名で検索）— 1件
- C03: `listsUsersWithSearchAndPaging`（`_` を足した語）— 0件
- C04: `listsUsersWithSearchAndPaging`（空白だけ）— 全件
- C05: `listsUsersWithSearchAndPaging`（254 文字）— 200
- C06: `listsUsersWithSearchAndPaging`（255 文字）— q TOO_LONG
- C07: `listsUsersWithSearchAndPaging`（`page=0` と 255 文字の q）— 400・`VALIDATION_FAILED`、`fieldErrors` 無し
- C08: `listsUsersWithSearchAndPaging`（範囲の外の page）— 400
- C09: `listsUsersWithSearchAndPaging`（数でない page）— 400
- C10: `listsUsersWithSearchAndPaging`（`page=0001`）— 200
- C11: `listsUsersWithSearchAndPaging`（大きすぎる page）— 0件
- C12: `showsLockStateWithExactBoundary`（期限の 1 秒前）— ロック中
- C13: `showsLockStateWithExactBoundary`（期限ちょうど）— ロックでない、戻せる
- C14: `updatesProfile`（存在する利用者）— 204、氏名・言語を変え、管理者フラグは変えない
- C15: `updatesProfile`（存在しない ID）— 404
- C16: `updatesProfile`（存在しない ID・空の氏名）— 400
- C17: `updatesProfile`（数でない ID）— 400
- C18: `grantRevokeSuspendResumeWithAudit`（管理者にする）— 204・監査・すぐ効く
- C19: `grantRevokeSuspendResumeWithAudit`（もう一度管理者にする）— 409・`USER_ADMIN_NO_CHANGE`・監査
- C20: `grantRevokeSuspendResumeWithAudit`（管理者を外す）— 204・監査、管理の API は 403、自分の設定は使える
- C21: `grantRevokeSuspendResumeWithAudit`（停止）— 204・監査、アクセストークンもリフレッシュ Cookie も 401
- C22: `grantRevokeSuspendResumeWithAudit`（停止中の相手を管理者にする）— 409・`USER_ADMIN_TARGET_SUSPENDED`・監査
- C23: `grantRevokeSuspendResumeWithAudit`（再開）— 204・監査、ログインできるが古い Cookie は戻らない
- C24: `grantRevokeSuspendResumeWithAudit`（もう一度再開）— 409・`USER_ADMIN_NO_CHANGE`・監査
- C25: `rejectsSelfAndMissingTargets`（自分を管理者にする）— 409・`USER_ADMIN_SELF_OPERATION`・監査 `SELF_OPERATION`
- C26: `rejectsSelfAndMissingTargets`（自分の管理者を外す）— 409・`USER_ADMIN_SELF_OPERATION`・監査 `SELF_OPERATION`
- C27: `rejectsSelfAndMissingTargets`（自分を停止）— 409・`USER_ADMIN_SELF_OPERATION`・監査 `SELF_OPERATION`
- C28: `rejectsSelfAndMissingTargets`（自分を再開）— 409・`USER_ADMIN_SELF_OPERATION`・監査 `SELF_OPERATION`
- C29: `rejectsSelfAndMissingTargets`（存在しない ID の停止）— 404・`USER_NOT_FOUND`・監査
- C30: `rejectsSelfAndMissingTargets`（数でない ID の停止）— 400
- C31: `rejectsSelfAndMissingTargets`（連続失敗の無い自分の連続失敗を戻す）— 409・`USER_ADMIN_NO_CHANGE`・監査 `NO_CHANGE`
- C32: `rejectsSelfAndMissingTargets`（連続失敗のある自分の連続失敗を戻す）— 自分にも許し 204・監査 `SUCCESS`・連続失敗 0
- C33: `resetsLoginFailures` — ロック中の利用者を戻すとログインでき、監査が残る
- C34: `protectsLastActiveAdmin`（停止中の管理者の管理者を外す）— 409・`USER_ADMIN_TARGET_SUSPENDED`
- C35: `protectsLastActiveAdmin`（2人のうち1人の管理者を外す）— 204
- C36: `protectsLastActiveAdmin`（管理者でなくなった B を停止）— 204
- C37: `protectsLastActiveAdmin`（A と B が同時に互いを停止）— 一方だけ成功し、負けた側は決まった3つの応答のどれか、有効な管理者が1人残る
- C38: `protectsLastActiveAdmin`（サービスを直に呼び、管理者でない B が最後の管理者 A の管理者を外す）— `USER_ADMIN_LAST_ADMIN`・監査 `LAST_ACTIVE_ADMIN`、A は変わらない
- C39: `protectsLastActiveAdmin`（サービスを直に呼び、B が A を停止）— `USER_ADMIN_LAST_ADMIN`・監査 `LAST_ACTIVE_ADMIN`、A は変わらない
- C40: `protectsLastActiveAdmin`（サービスを直に呼び、B が管理者でない D を管理者にする）— `ACCESS_DENIED`・監査 `NOT_ADMIN`
- C41: `rejectsNonAdmin`（一覧）— 403・`ACCESS_DENIED`
- C42: `rejectsNonAdmin`（氏名と言語の変更）— 403・`ACCESS_DENIED`、対象は変わらない
- C43: `rejectsNonAdmin`（`grant-admin`・`suspend`）— 403・`ACCESS_DENIED`、対象は変わらない

## 3. 変換メモ・抜け漏れ/要確認事項

- 列が 43 あるため、一覧・氏名と言語の変更・5つの操作・管理者でない者の拒否の4つの表に分けた（行の採番は表ごと）。
- 1つのテストに独立した要求が並ぶものは要求ごとに列を分けた。C08/C09 はテスト内の `for`（5つの page の値）を、範囲の外の数と数でない値の2列にまとめた。C25〜C28 は `for` の4つの操作を1列ずつにした。C43 は `for` の2つの操作（同じ IN/OU）を1列にまとめた。
- C18〜C24（`grantRevokeSuspendResumeWithAudit`）、C34〜C40（`protectsLastActiveAdmin`）、C12/C13 は前の段の状態を引き継ぐ一連のシナリオ。テストの中の順は C34・C35・C38・C39・C40・C36・C37（C38〜C40 は B の管理者を外した直後、B を停止する前）。
- C38〜C40 は HTTP では届かない経路: 管理者でない者の要求は手前の認可で 403 になり、有効な管理者が要求した者と対象の2人いれば数は 2 以上になるため、1人で順に送って `USER_ADMIN_LAST_ADMIN` になることは HTTP では起きない（受け付けた後に要求した者が管理者でなくなった場合に当たる）。そこで本体のサービス `UserAdminService.operate` を直に呼んで確かめる。最後の有効な管理者の判定は、要求した者が管理者かどうかの判定より先に効く。OU-3.8（A が変わらない）は C39 の後にまとめて確かめている。
- 直した: C07 の `code`（`VALIDATION_FAILED`）、C37 の負けた側の `code`、1人で順に送ったときの `USER_ADMIN_LAST_ADMIN` と監査 `LAST_ACTIVE_ADMIN`、C19・C22・C24・C25〜C28・C31・C34 の状態コード、成功・失敗の監査（C20〜C28）、管理者でない者の拒否（C41〜C43）。
- 直した: `protectsLastActiveAdmin` は始めにすべての利用者の管理者フラグを外す（`UPDATE users SET admin_flag = FALSE`）が、外した利用者を覚えておき `@AfterEach` で管理者に戻す。テストで作った A・B・C・D の状態（停止など）は戻さないが、ほかのテストは自分で作った利用者を使う。
- C31・C32: 自分への `reset-login-failures` は `USER_ADMIN_SELF_OPERATION` にしない（`04-users.md` の USR-036 の表の順 2「reset-login-failures は自分自身にも許す」）。連続失敗が無ければ順 4 の `USER_ADMIN_NO_CHANGE`（`resettable` が偽）、あれば 204 で戻す。直した: 連続失敗のある自分を対象にした場合（C32）と、C31 の監査 `NO_CHANGE` を足した。C31・C32 は前の段の状態を引き継ぐ一連のシナリオ。
- C30 は状態コード 400 だけで `code` を確かめていない。C15〜C17 も状態コードだけ。
- 未認証の者からの各 API の拒否、監査の `actor_user_id` などの項目、一覧の並び順・2ページ目以降の中身、`registeredAt` の形はこのクラスでは確かめていない。
