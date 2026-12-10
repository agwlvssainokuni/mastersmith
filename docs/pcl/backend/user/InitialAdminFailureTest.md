# InitialAdminFailureTest

- 対象: `backend/src/test/java/cherry/mastersmith/user/InitialAdminFailureTest.java`
- 種別: 単体テスト（Mockito で `UserRepository`・`PasswordHasher` などを差し替え、`InitialAdminInitializer.run()` を直接呼ぶ。ログは logback の `ListAppender` で拾う）
- 対象クラス: `cherry.mastersmith.user.InitialAdminInitializer`
- 仕様メモ: 起動時の初期管理者の作成と救済（AUTH-082〜087・USR-003）。内部DB の失敗でも起動を続ける（AUTH-082）: 例外は捕まえて、伏せ字のメールアドレスと例外のクラスの名前だけを ERROR のログに出す。作成できたら INFO（伏せ字のメールアドレスだけ。AUTH-084）、作成の直前にほかの起動が作っていたら（メールアドレスの一意の違反）作らずに INFO（AUTH-084）。ログにはメールアドレスそのもの・パスワードを出さない（AUTH-087）。テストの設定は初期管理者のメールアドレス `admin@example.com` と 12 文字以上のパスワードで、検証は通る。補助: `onlyLog()` は出たログがちょうど1件であることを確かめてそれを返す。`assertNoSecrets` は、ログの文とキーと値にメールアドレスそのもの・パスワード・例外のメッセージ（`down`）が無く、`maskedEmail` が `a***@example.com` であることを確かめる。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[設定]** |  |  |  |  |
| IN | IN-1.1 | └ 初期管理者のメールアドレス・パスワードが正しい | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[内部DB の振る舞い]** |  |  |  |  |
| IN | IN-2.1 | └ メールアドレスでの検索（`findByEmail`）が `DataAccessResourceFailureException` | ◯ |  |  |  |
| IN | IN-2.2 | └ 検索では見つからず、作成（`insert`）が `DataAccessResourceFailureException` |  | ◯ |  |  |
| IN | IN-2.3 | └ 検索では見つからず、作成が成功する |  |  | ◯ |  |
| IN | IN-2.4 | └ 検索では見つからず、作成がメールアドレスの一意の違反（SQLState `23505`・制約 `UK_USERS_EMAIL`） |  |  |  | ◯ |
| OU | OU-1 | **[結果]** |  |  |  |  |
| OU | OU-1.1 | └ `run()` が例外を出さない（起動を続ける） | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2 | **[ログ（ちょうど1件）]** |  |  |  |  |
| OU | OU-2.1 | └ ERROR で、`exceptionType` が `DataAccessResourceFailureException` のクラスの名前 | ◯ | ◯ |  |  |
| OU | OU-2.2 | └ INFO「初期管理者を作りました」 |  |  | ◯ |  |
| OU | OU-2.3 | └ INFO「初期管理者はほかの起動で作られていたため、作りませんでした」 |  |  |  | ◯ |
| OU | OU-2.4 | └ `maskedEmail` が `a***@example.com` | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2.5 | └ メールアドレスそのもの・パスワード・例外のメッセージを出さない | ◯ | ◯ | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `lookupFailureDoesNotStopStartup` — 検索の失敗でも例外を出さず、ERROR を1件
- C02: `createFailureDoesNotStopStartup` — 作成の失敗でも例外を出さず、ERROR を1件
- C03: `createdLogsOnlyMaskedEmail` — 作成の INFO は伏せ字のメールアドレスだけ
- C04: `createdByAnotherStartupEndsWithInfo` — ほかの起動が作っていたら INFO で終える

## 3. 変換メモ・抜け漏れ/要確認事項

- 直した: 以前はログの中身を確かめていなかった。logback の `ListAppender` でログを直接拾い、件数・水準・文・キーと値を確かめる（標準出力の取り込みに頼らない）。C03 は、`InitialAdminIT` の C01 では拾えない起動時の作成のログの確かめを受け持つ（`03-auth.md` の AUTH-084・AUTH-087）。
- 直した: 作成の一意の違反（ほかの起動で作られていた）で INFO で終えること（C04）を足した。根拠は `03-auth.md` の AUTH-084「同時の起動などで作成の直前に別の作成が確定していたら、作らずに INFO を出します」。
- C01・C02 の ERROR の形（伏せ字のメールアドレスと例外のクラスの名前だけ）は、仕様では救済の失敗（AUTH-086）について決まっている。検索・作成の失敗も本体が同じ形にそろえている（AUTH-082 の「起動は続ける」・AUTH-087 のログの決まりには合う）。
- 救済（既存の利用者の更新）の失敗はこのクラスでは確かめていない（巻き戻しの確かめには実際の内部DB が要る）。
- 設定の誤り（メールアドレス・パスワードの未設定や形の誤り）で作らずに警告する場合もこのクラスでは確かめていない。
- 正常な作成・救済は `InitialAdminIT` が受け持つ。
