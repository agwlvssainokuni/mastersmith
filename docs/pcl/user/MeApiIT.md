# MeApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/user/MeApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`＋`ApiTestBase`: Spring Boot をランダムポートで起動し、組み込み H2（メモリ）と実際の HTTP で動かす）
- 対象クラス: `cherry.mastersmith.user.MeController`・`MeService`・`UserInputRules`・`Passwords`
- 仕様メモ: 自分の設定とパスワード（USR-043〜048）。対象はアクセストークンの本人だけ。`GET/PUT /api/me/preferences` は氏名・言語・テーマ・文字の大きさ・表示のタイムゾーンを読み書きする（USR-006・USR-007・USR-047。氏名は前後の空白を除いて保存し、表示のタイムゾーンは省略で前の値のまま・null で消す）。`POST /api/me/password` は現在のパスワードを確かめて新しいパスワードにする（USR-008。既存のセッションはそのまま）。入力の誤りは 400 と `fieldErrors`（項目の順）で返す。補助: `ApiTestBase.loginNew(prefix, admin)` は利用者を作ってログインしアクセストークンを返す、`call(method, path, token, body)` は Bearer と JSON を付けて送る（本文が文字列ならそのまま）、`fieldErrors(r)` は `fieldErrors` の JSON 文字列。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[API]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `GET /api/me/preferences` | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ `PUT /api/me/preferences` |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |
| IN | IN-1.3 | └ `POST /api/me/password` |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[設定の本文]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ （読み出し）作ったばかりの利用者 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 全項目が正しい値（氏名の前後に半角空白、表示のタイムゾーン `Asia/Tokyo`） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 変えられない項目（`admin`・`email`）を含む |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 表示のタイムゾーンを省略 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 表示のタイムゾーンに null |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 氏名が空・言語が大文字 `JA`・テーマは正しい・文字の大きさ `xl`・表示のタイムゾーン `+09:00`（複数の誤り） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ 表示のタイムゾーンが文字列でない（`9`・`true`・`{}`） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ 表示のタイムゾーンが IANA の名前と完全一致しない文字列（`asia/tokyo`・先頭に空白・`Z`・空） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.9 | └ 本文が JSON でない（`nope`） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[氏名]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 前後に全角空白・タブ |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 絵文字 254 文字（コードポイントで上限ちょうど） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 255 文字 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ ゼロ幅空白（U+200B）を含む |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.5 | └ 改行を含む |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.6 | └ 全角空白だけ |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4 | **[パスワードの変更の本文]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 現在のパスワードが正しい・新しいパスワードが 12 文字以上・確かめが一致 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4.2 | └ 現在のパスワードが誤り（ほかは正しい） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-4.3 | └ 現在のパスワードが 73 バイト（ほかは正しい） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.4 | └ 現在のパスワードが空・新しいパスワードが短い・確かめが不一致 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 |  | ◯ |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 204 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.3 | └ 400 |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ | ◯ |
| OU | OU-2 | **[本文]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 項目は `displayName`・`language`・`theme`・`fontSize`・`displayTimeZone` の5つ（この順） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `displayTimeZone` が null | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `displayName` は前後の空白を除いた値 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ `displayTimeZone` が `Asia/Tokyo`（保存した値／前の値のまま） |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `fieldErrors` が displayName REQUIRED → language INVALID_VALUE → fontSize INVALID_VALUE → displayTimeZone INVALID_VALUE の順（theme は無い） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ `fieldErrors` は displayTimeZone INVALID_VALUE だけ |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ `code` が `MALFORMED_REQUEST` |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ `fieldErrors` が displayName TOO_LONG だけ |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.9 | └ `fieldErrors` が displayName INVALID_CHARACTER だけ |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |
| OU | OU-2.10 | └ `fieldErrors` が displayName REQUIRED だけ |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.11 | └ `code` が `PASSWORD_CURRENT_MISMATCH` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-2.12 | └ `fieldErrors` が currentPassword REQUIRED → newPassword TOO_SHORT → newPasswordConfirmation MISMATCH の順 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2.13 | └ `code` が `VALIDATION_FAILED` |  |  |  |  | ◯ | ◯ | ◯ |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  | ◯ |
| OU | OU-2.14 | └ `language` が `en`・`theme` が `dark`・`fontSize` が `lg`（送った値） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[事後の状態]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 読み直した氏名が絵文字 254 文字（そのまま保存） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 保存済みの氏名が誤りの要求で変わらない（読み直しで確かめる） |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |  |
| OU | OU-3.3 | └ 新しいパスワードでログインが 200 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.4 | └ 古いパスワードでログインが 401 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.5 | └ 変更前のアクセストークンで設定を読める（200） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.6 | └ 変更前のリフレッシュ Cookie で更新できる（200） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.7 | └ 監査 `PASSWORD_CHANGED`・`SUCCESS`（実行者も対象も本人） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.8 | └ 監査 `PASSWORD_CHANGED`・理由 `CURRENT_PASSWORD_MISMATCH`（2要求で2件） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-3.9 | └ ログインの連続失敗は 0 のまま |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-3.10 | └ 内部DB の `email` と `admin_flag`（false）は変わらない |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.11 | └ 管理の領域の確かめ（`/api/admin/check`）は 403 のまま |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `readsAndSavesPreferences`（初期の読み出し）— 5項目、タイムゾーンは null
- C02: `readsAndSavesPreferences`（全項目の保存）— 200、氏名の前後の空白を除き、送った言語・テーマ・文字の大きさを返す。`admin`・`email` は無視され内部DB で変わらない
- C03: `readsAndSavesPreferences`（タイムゾーンの省略）— 前の値のまま
- C04: `readsAndSavesPreferences`（タイムゾーンに null）— 消える
- C05: `validatesPreferencesInOrder`（複数の誤り）— 400・`VALIDATION_FAILED`、項目の順の `fieldErrors`
- C06: `validatesPreferencesInOrder`（タイムゾーンが文字列でない）— 400・`VALIDATION_FAILED`・INVALID_VALUE
- C07: `validatesPreferencesInOrder`（タイムゾーンの綴りの誤り）— 400・`VALIDATION_FAILED`・INVALID_VALUE
- C08: `validatesPreferencesInOrder`（JSON でない）— 400・`MALFORMED_REQUEST`
- C09: `displayNameRules`（前後の全角空白・タブ）— 200
- C10: `displayNameRules`（絵文字 254 文字）— 200、そのまま保存
- C11: `displayNameRules`（255 文字）— 400・`VALIDATION_FAILED`・TOO_LONG
- C12: `displayNameRules`（ゼロ幅空白）— 400・`VALIDATION_FAILED`・INVALID_CHARACTER
- C13: `displayNameRules`（改行）— 400・`VALIDATION_FAILED`・INVALID_CHARACTER
- C14: `displayNameRules`（全角空白だけ）— 400・`VALIDATION_FAILED`・REQUIRED
- C15: `changesPassword` — 204、新旧のパスワードでのログイン、既存のセッションはそのまま、監査
- C16: `rejectsWrongCurrentPassword`（誤った現在のパスワード）— 400・`PASSWORD_CURRENT_MISMATCH`、監査、ログインの失敗に数えない
- C17: `rejectsWrongCurrentPassword`（73 バイトの現在のパスワード）— C16 と同じ
- C18: `rejectsWrongCurrentPassword`（入力の誤り）— 400・`VALIDATION_FAILED`、項目の順の `fieldErrors`

## 3. 変換メモ・抜け漏れ/要確認事項

- C01〜C04 は同じ利用者の設定を順に書き換える一連のシナリオで、段ごとに列を分けた。
- C06/C07 はテスト内の `for` で7つの値を同じ確認にかけているもので、文字列でない値（3つ）と文字列の綴りの誤り（4つ）の2列にまとめた。
- C09〜C14 はテスト内の表（`cases`）の行ごとに列を分けた。C11〜C14 の OU-3.2 は、最後の読み出しが C10 の値であることから導いた。C09 の保存後の値（前後の空白の除き方）は確かめていない。
- 直した: C02 で変えられない項目 `admin`・`email` を送ったあと、内部DB の `email`・`admin_flag` が変わらず、管理の領域にも入れないことを確かめる。C02 の応答の `language`・`theme`・`fontSize` も確かめる。C05〜C07・C11〜C14・C18 で状態コード 400 と `code` `VALIDATION_FAILED` も確かめる。
- C16/C17 の監査は2つの要求を合わせた件数（2件）で確かめている。
- 未認証・他人の設定の扱い、新しいパスワードが現在と同じ場合はこのクラスでは確かめていない。
