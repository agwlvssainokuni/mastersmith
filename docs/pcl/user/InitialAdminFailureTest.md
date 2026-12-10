# InitialAdminFailureTest

- 対象: `backend/src/test/java/cherry/mastersmith/user/InitialAdminFailureTest.java`
- 種別: 単体テスト（Mockito で `UserRepository`・`PasswordHasher` などを差し替え、`InitialAdminInitializer.run()` を直接呼ぶ）
- 対象クラス: `cherry.mastersmith.user.InitialAdminInitializer`
- 仕様メモ: 起動時の初期管理者の作成と救済（AUTH-082〜087・USR-003）。内部DB の失敗でも起動を続ける（AUTH-082）: 例外は捕まえて、伏せ字のメールアドレスと例外のクラスの名前だけをログに出す。テストの設定は初期管理者のメールアドレス `admin@example.com` と 12 文字以上のパスワードで、検証は通る。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 |
| :--- | :--- | :--- | :---: | :---: |
| IN | IN-1 | **[設定]** |  |  |
| IN | IN-1.1 | └ 初期管理者のメールアドレス・パスワードが正しい | ◯ | ◯ |
| IN | IN-2 | **[内部DB の失敗]** |  |  |
| IN | IN-2.1 | └ メールアドレスでの検索（`findByEmail`）が `DataAccessResourceFailureException` | ◯ |  |
| IN | IN-2.2 | └ 検索では見つからず、作成（`insert`）が `DataAccessResourceFailureException` |  | ◯ |
| OU | OU-1 | **[結果]** |  |  |
| OU | OU-1.1 | └ `run()` が例外を出さない（起動を続ける） | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `lookupFailureDoesNotStopStartup` — 検索の失敗でも例外を出さない
- C02: `createFailureDoesNotStopStartup` — 作成の失敗でも例外を出さない

## 3. 変換メモ・抜け漏れ/要確認事項

- ログの中身（伏せ字のメールアドレス・例外のクラスの名前だけを出すこと）は確かめていない。
- 救済（既存の利用者の更新）の失敗、作成の一意制約違反（ほかの起動で作られていた）の扱いはこのクラスでは確かめていない。[要確認: 一意制約違反のときに info で終えることのテストの有無]
- 設定の誤り（メールアドレス・パスワードの未設定や形の誤り）で作らずに警告する場合もこのクラスでは確かめていない。
- 正常な作成・救済は `InitialAdminIT` が受け持つ。
