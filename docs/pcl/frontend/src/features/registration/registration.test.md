# registration.test.tsx

- 対象: `frontend/src/features/registration/registration.test.tsx`
- 種別: 画面の単体テスト（Vitest・Testing Library・jsdom、API はモック）
- 対象（画面・部品・関数）: `frontend/src/features/registration/RegistrationPage.tsx`（登録の画面）、`frontend/src/app/display/displaySettings.ts`（表示の設定の保存）、ログインの画面
- 仕様メモ: 招待のリンク（`/register#token=…`）から開く登録の画面（UI-170〜UI-177）。トークンを `POST /api/registration/verify` で確かめ、招待の言語で画面の見本（preview）を描く。表示名・パスワード・確認と、表示の設定（言語・テーマ・文字の大きさ）を入れて `POST /api/registration/complete` で送り、成功したら表示の設定を保存（`mastersmith.display-settings`）し、ログイン前の値を読み直して、ログインの画面へ置き換えで移る（UI-061・UI-176）。補助: `renderApp` は本物の振り分けとシェルでアプリを描き、届いた要求を `calls` に記録する。`findHeading` は h1 の見出しを待つ。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 |
| :--- | :--- | :--- | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |
| IN | IN-1.1 | └ 未ログイン | ◯ | ◯ |
| IN | IN-1.2 | └ ブラウザの言語が `ja-JP`、保存した表示の設定が `ja`・`system`・`md` | ◯ | ◯ |
| IN | IN-1.3 | └ トークンの確かめの応答が、メールアドレスと招待の言語 `en` | ◯ | ◯ |
| IN | IN-1.4 | └ 登録の完了の応答が 204 | ◯ | ◯ |
| IN | IN-2 | **[操作]** |   |   |
| IN | IN-2.1 | └ 文字の大きさに「Large」を選び、パスワードと確認に同じ値を入れて［Complete registration］ | ◯ | ◯ |
| IN | IN-2.2 | └ ログインの画面へ移った後、登録の画面の見本が外れるのを待つ |   | ◯ |
| OU | OU-1 | **[画面]** |   |   |
| OU | OU-1.1 | └ 登録の画面が招待の言語（英語）で出る（見出し「Complete your registration」） | ◯ |   |
| OU | OU-1.2 | └ ログインの画面（見出し「Sign in」）へ移る | ◯ | ◯ |
| OU | OU-1.3 | └ 「Registration is complete. Log in with the password you set.」を出す | ◯ |   |
| OU | OU-1.4 | └ 文書の言語（`html` の `lang`）が `en` |   | ◯ |
| OU | OU-2 | **[送った要求]** |   |   |
| OU | OU-2.1 | └ 登録の完了に `language: 'en'`・`fontSize: 'lg'` を含む | ◯ |   |
| OU | OU-3 | **[保存]** |   |   |
| OU | OU-3.1 | └ `mastersmith.display-settings` が `language: 'en'`・`fontSize: 'lg'` |   | ◯ |
| OU | OU-3.2 | └ `design-system-font-size` が `lg` |   | ◯ |

## 2. 列（チェック項目）とテストの対応表

- C01: `登録の完了の後のログインの画面 > ブラウザの言語が ja でも、招待の言語 en で保存した値でログインの画面を描く（UI-061・UI-176）`（送信して移るまで）— 招待の言語で描き、選んだ設定を送ってログインの画面へ
- C02: `登録の完了の後のログインの画面 > ブラウザの言語が ja でも、招待の言語 en で保存した値でログインの画面を描く（UI-061・UI-176）`（見本が外れた後）— ログインの画面が保存した言語と文字の大きさのまま

## 3. 変換メモ・抜け漏れ/要確認事項

- テストは1つで、前の段を引き継ぐ一連のシナリオ。送信して移るまで（C01）と、登録の画面の見本が外れた後に保存した値のままであること（C02）の段で列を分けた。
- このファイルが確かめるのは「登録の完了の後のログインの画面」だけ。登録の画面のほかの振る舞い（無効なリンク・ログイン中・入力の確かめなど）は `frontend/src/features/auth/auth.test.tsx` の中にも `/register` を開くテストがあり、そちらの分担（このPCLでは扱わない）。登録の完了の失敗（404 の無効なリンク・400・そのほか）の出し分けがどこかで確かめられているかは、このファイルからは分からない。[要確認: 登録の完了の失敗の出し分けを確かめるテストがあるか]
- 送った要求は `language`・`fontSize` だけを `toMatchObject` で見ている。トークン・表示名（既定はメールアドレス）・パスワード・`theme` の中身は確かめていない。
- ログインの画面へメールアドレスを渡すこと（`giveLoginHandoff`）は確かめていない。
- 「Large」を選んだときに登録の画面の見本の文字の大きさが変わることは確かめていない（送った値と保存した値だけを見ている）。
