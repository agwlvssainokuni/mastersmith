# EmailAndPasswordRulesTest

- 対象: `backend/src/test/java/cherry/mastersmith/user/EmailAndPasswordRulesTest.java`
- 種別: 単体テスト（静的メソッドを直接呼ぶ）
- 対象クラス: `cherry.mastersmith.user.EmailAddresses`・`cherry.mastersmith.user.Passwords`
- 仕様メモ: メールアドレスの正規化と形（USR-005）: `normalize` は前後の U+0020 以下の文字を除き `Locale.ROOT` で小文字にする（全角空白は除かない）。`violation` は REQUIRED → INVALID_CHARACTER（CR・LF）→ REQUIRED（正規化後に空）→ TOO_LONG（254 文字超え）→ INVALID_VALUE（`x@y.z` の形でない）の順に判定し、誤りが無ければ null。`mask` はローカル部の先頭1文字＋`***`＋`@`＋ドメイン。パスワードの決まり（USR-008）: `Passwords.violation` は REQUIRED（空）→ TOO_SHORT（12 コードポイント未満）→ TOO_LONG（UTF-8 で 72 バイト超え）。`confirmationViolation` は確かめの値が空なら REQUIRED、完全一致でなければ MISMATCH。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[呼ぶメソッド]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ `EmailAddresses.normalize` | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ `EmailAddresses.violation` |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ `EmailAddresses.mask` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ `Passwords.violation` |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |
| IN | IN-1.5 | └ `Passwords.confirmationViolation`（パスワード `abc`） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| IN | IN-2 | **[メールアドレスの値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 前後に半角空白・大文字を含む | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 先頭が全角空白 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ null |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 半角空白だけ |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 末尾に改行 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ ドメインに `.` が無い（`user@example`） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ 254 文字（上限ちょうど） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ 255 文字 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.9 | └ 普通の形（`admin@example.com`） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.10 | └ 末尾に CR |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.11 | └ 301 文字で末尾に改行（長さと改行の両方の誤り） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.12 | └ 258 文字でドメインに `.` が無い（長さと形の両方の誤り） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-3 | **[パスワードの値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ ASCII 11 文字 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ ASCII 12 文字 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ ASCII 72 文字（72 バイト） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ ASCII 73 文字（73 バイト） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.5 | └ `あ` 24 文字（UTF-8 で 72 バイト） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.6 | └ `あ` 25 文字（UTF-8 で 75 バイト） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.7 | └ 空 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-4 | **[確かめの値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ パスワードの末尾に空白を足した値 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4.2 | └ 空 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1 | **[戻り値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ `user@example.com`（前後の空白を除き小文字） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 入力のまま（全角空白を除かない） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ `REQUIRED` |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  | ◯ |  | ◯ |  |  |  |
| OU | OU-1.4 | └ `INVALID_CHARACTER` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-1.5 | └ `INVALID_VALUE` |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ null（誤りなし） |  |  |  |  |  |  | ◯ |  |  |  | ◯ | ◯ |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.7 | └ `TOO_LONG` |  |  |  |  |  |  |  | ◯ |  |  |  |  | ◯ |  | ◯ |  |  |  |  |  | ◯ |
| OU | OU-1.8 | └ `a***@example.com` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.9 | └ `TOO_SHORT` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.10 | └ `MISMATCH` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `normalizesEmail`（半角空白・大文字）— 除いて小文字にする
- C02: `normalizesEmail`（全角空白）— 除かない
- C03: `validatesEmailInOrder`（null）— REQUIRED
- C04: `validatesEmailInOrder`（空白だけ）— REQUIRED
- C05: `validatesEmailInOrder`（末尾の改行）— INVALID_CHARACTER（正規化より先に判定）
- C06: `validatesEmailInOrder`（`.` の無いドメイン）— INVALID_VALUE
- C07: `validatesEmailInOrder`（254 文字）— 誤りなし
- C08: `validatesEmailInOrder`（255 文字）— TOO_LONG
- C09: `masksEmail` — 伏せ字
- C10: `validatesNewPassword`（11 文字）— TOO_SHORT
- C11: `validatesNewPassword`（12 文字）— 誤りなし
- C12: `validatesNewPassword`（72 バイト）— 誤りなし
- C13: `validatesNewPassword`（73 バイト）— TOO_LONG
- C14: `validatesNewPassword`（多バイト文字で 72 バイト）— 誤りなし
- C15: `validatesNewPassword`（多バイト文字で 75 バイト）— TOO_LONG
- C16: `validatesNewPassword`（空）— REQUIRED
- C17: `validatesNewPassword`（確かめの不一致）— MISMATCH
- C18: `validatesNewPassword`（確かめが空）— REQUIRED
- C19: `validatesEmailInOrder`（末尾の CR）— INVALID_CHARACTER
- C20: `validatesEmailInOrder`（長すぎて改行も含む）— INVALID_CHARACTER（改行が長さより先）
- C21: `validatesEmailInOrder`（長すぎて形も誤り）— TOO_LONG（長さが形より先）

## 3. 変換メモ・抜け漏れ/要確認事項

- 各テストの中の独立した呼び出しを1列ずつにした。
- 直した: `validatesEmailInOrder` の名前のとおり判定の順を見るため、複数の誤りを同時に持つ値を足した（C20: 改行と長さ、C21: 長さと形）。C05（末尾の改行は正規化で消えるため、正規化より先に判定していることが分かる）と合わせて、改行 → 長さ → 形の順を確かめる。CR（C19）も確かめる。
- 足した列（C19〜C21）は表の末尾に続けて採番した（表の列の並びはメソッドの順と一致しない）。
- `mask` のローカル部が空・`@` の無い値・先頭がサロゲートペアの値、`isValidNormalized` はこのクラスでは確かめていない。
- パスワードは null、12 コードポイント未満だが多バイト（例: `あ` 11 文字）、サロゲートペアの数え方は確かめていない。
