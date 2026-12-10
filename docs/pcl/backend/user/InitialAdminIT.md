# InitialAdminIT

- 対象: `backend/src/test/java/cherry/mastersmith/user/InitialAdminIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`＋`@TestPropertySource` で初期管理者の設定を与えて Spring Boot を起動し、組み込み H2（メモリ）と実際の HTTP で動かす。`OutputCaptureExtension` で標準出力のログを拾う）
- 対象クラス: `cherry.mastersmith.user.InitialAdminInitializer`
- 仕様メモ: 起動時の初期管理者の作成と救済（AUTH-082〜087・USR-003）。設定のメールアドレス（テストでは前後に空白・大文字を含む ` Admin@Example.com `）を正規化し、いなければ管理者として作る（氏名はメールアドレス、言語 ja）。いれば、停止中（SUSPENDED）・管理者でない（NO_ADMIN）・パスワードが設定と違う（PASSWORD）のどれかに当たるときだけ救済する: 停止を解き・管理者にし・パスワードを設定の値にし・連続失敗を戻し・リフレッシュトークンを全部失効させ、監査 `INITIAL_ADMIN_RESCUED` に当たった条件を `+` でつないで残す。ログにはパスワードを出さず、メールアドレスは伏せ字だけ。補助: `admin()` は初期管理者の `users` の行、`count(type)` は監査の種類ごとの件数。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| IN | IN-1 | **[設定]** |  |  |  |
| IN | IN-1.1 | └ メールアドレスは前後に空白・大文字を含む、パスワードは 12 文字以上 | ◯ | ◯ | ◯ |
| IN | IN-2 | **[契機]** |  |  |  |
| IN | IN-2.1 | └ アプリの起動 | ◯ |  |  |
| IN | IN-2.2 | └ 起動の後に `run()` をもう一度呼ぶ |  | ◯ | ◯ |
| IN | IN-3 | **[呼ぶ時点の初期管理者]** |  |  |  |
| IN | IN-3.1 | └ いない（新しい内部DB） | ◯ |  |  |
| IN | IN-3.2 | └ 設定どおりにいる（救済の条件に当たらない） |  | ◯ |  |
| IN | IN-3.3 | └ 停止中・管理者でない・パスワードが設定と違う・連続失敗 5 でロック中（`locked_until` が1日後）、ログイン済みのセッションあり |  |  | ◯ |
| OU | OU-1 | **[`users`]** |  |  |  |
| OU | OU-1.1 | └ 正規化したメールアドレス（`admin@example.com`）の行がある | ◯ |  |  |
| OU | OU-1.2 | └ `admin_flag` が true | ◯ |  | ◯ |
| OU | OU-1.3 | └ `display_name` がメールアドレス・`language` が `ja` | ◯ |  |  |
| OU | OU-1.4 | └ 同じメールアドレスの行は1件のまま |  | ◯ |  |
| OU | OU-1.5 | └ `suspended` が false |  |  | ◯ |
| OU | OU-2 | **[監査]** |  |  |  |
| OU | OU-2.1 | └ `INITIAL_ADMIN_CREATED` が1件（`SOURCE_IP` が `system`・`TARGET_USER_ID` が作った利用者） | ◯ |  |  |
| OU | OU-2.2 | └ `INITIAL_ADMIN_CREATED` は増えない |  | ◯ |  |
| OU | OU-2.3 | └ `INITIAL_ADMIN_RESCUED` が1件増える |  |  | ◯ |
| OU | OU-2.4 | └ `rejection_kind` が `SUSPENDED+NO_ADMIN+PASSWORD` |  |  | ◯ |
| OU | OU-3 | **[セッションとログイン]** |  |  |  |
| OU | OU-3.1 | └ 救済の前のリフレッシュ Cookie での更新が 401（失効） |  |  | ◯ |
| OU | OU-3.2 | └ 設定のパスワードでログインが 200 |  |  | ◯ |
| OU | OU-3.3 | └ `login_attempt_states` の `consecutive_failures` が 0・`locked_until` が空 |  |  | ◯ |
| OU | OU-4 | **[ログ（テストの間の出力）]** |  |  |  |
| OU | OU-4.1 | └ パスワードの値を出さない |  | ◯ | ◯ |
| OU | OU-4.2 | └ メールアドレスを引用符付きの生の値で出さない |  | ◯ |  |
| OU | OU-4.3 | └ 伏せ字 `a***@example.com` を出す |  | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `createdAtStartupAndNotDuplicated`（起動時の作成）— 管理者として作り、監査を残す
- C02: `createdAtStartupAndNotDuplicated`（`run()` の再実行）— 重ねて作らず、ログは伏せ字のメールアドレスで、パスワード・生のメールアドレスを出さない
- C03: `rescuesSuspendedNonAdminWithChangedPassword` — 3つの条件に当たるロック中の初期管理者を救済し、失敗回数とロックを戻す

## 3. 変換メモ・抜け漏れ/要確認事項

- `createdAtStartupAndNotDuplicated` は起動時の作成の結果と、その後の `run()` の再実行の2段を確かめるため、段ごとに列を分けた。
- ログの確認は `CapturedOutput`（テストのメソッドの間の出力）で、起動時の作成のログ（C01）は拾えない（Spring の文脈はテストのメソッドより前にできる）。C01 にはログの OU を付けない。作成のログに伏せ字のメールアドレスだけを出し、パスワード・メールアドレスそのものを出さないこと（`03-auth.md` の AUTH-084・AUTH-087）は、`InitialAdminFailureTest` が logback のログを直接拾って確かめる。直した: テストにその旨のコメントを書き、C02（`run()` の再実行の INFO）でも伏せ字が出ることを確かめる。
- 直した: C03 の前に `locked_until` も1日後にしてロック中にし、救済の後に `login_attempt_states` の `consecutive_failures` が 0・`locked_until` が空であることを直接確かめる（`03-auth.md` の AUTH-072・AUTH-085「ログインの失敗回数を 0・解除の予定の時刻を空にし」と AC「初期管理者がロック中で…救われる。失敗回数 0・ロックなし」）。ログインの 200 もロックが解けたことの裏付けになる。
- 救済の条件の一部だけに当たる場合（例: 停止中だけ）の `rejection_kind`、設定の誤り（未設定・形の誤り）で作らない場合はこのクラスでは確かめていない。
- 2つのテストは同じ Spring の文脈（同じ内部DB）を使い、C03 が初期管理者を書き換える。C01 は救済の後でも成り立つ確認だけなので実行順には依らない。
- 内部DB の失敗で起動を続けることは `InitialAdminFailureTest` が受け持つ。
