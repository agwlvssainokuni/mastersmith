# TransferParserTest

- 対象: `backend/src/test/java/cherry/mastersmith/roletransfer/TransferParserTest.java`
- 種別: 単体テスト（Spring を起こさず `TransferParser`・`TransferExporter` の static メソッドを直接呼ぶ）
- 対象クラス: `cherry.mastersmith.roletransfer.TransferParser`・`TransferExporter`
- 仕様メモ: 権限の受け渡しの YAML（`version: 1` と `roles:` の対応表。ロール → schemas → tables → columns の階層で main（NONE/READ/FULL）・create・delete を持つ）の読み込みと中身の検証（ROLE-092・ROLE-094）。結果は `Parsed`（正しい）・`Invalid`（誤りの一覧。理由と行・列）・`TooLarge`（上限超え）のいずれか。根の対応表の無い項目・根の型の誤りは根の位置（1 行 1 列）を指す（ROLE-092）。列には create・delete を書けない。ロール名は `NameRules`（ROLE-004）の規則で検証し、小文字化した鍵で重複を判定。書き出し（ROLE-091）では、YAML で特別な意味を持つ名前を二重引用符で囲みエスケープし、名前は `Target.compare` の順に並べる。補助：`parse`（上限 5,242,880 バイトで読む）、`reasons`（結果が `Invalid` であることを確かめ、理由の一覧を文字列にする）。

## 1. マトリクス型PCL

### 1-1. 読み込みと検証（TransferParser.parse）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[入力の YAML]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 正しいファイル（スキーマ・表・列の設定と、中身の無いロール {} を含む） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ YAML の構文の誤り（閉じない [） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ **根の形** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3.1 |  └ version が 2 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3.2 |  └ version が無い |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3.3 |  └ 根に知らない項目（extra） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3.4 |  └ roles が無い（version: 1 だけ） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-1.3.5 |  └ 根が対応表でない（xxx） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-1.3.6 |  └ roles が配列 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3.7 |  └ 空のファイル |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ **ロール** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4.1 |  └ 同じロール名のキーが2つ |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4.2 |  └ ロール名が空白だけ |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4.3 |  └ 大文字小文字だけ違う全角のロール名（Ａ と ａ） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4.4 |  └ ロールの中に知らない項目（unknown） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ **設定の値** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5.1 |  └ main が ALL |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5.2 |  └ create が maybe |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5.3 |  └ スキーマ名が空文字 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5.4 |  └ 列に create を書く |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5.5 |  └ 列の値が空（何も書かない） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.5.6 |  └ 列の値が null |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.5.7 |  └ 列の値が ~ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.6 | └ **YAML の機能** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6.1 |  └ タグ（!!str） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.6.2 |  └ アンカーとエイリアス（&x・*x） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2 | **[大きさの上限]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 5,242,880 バイト（上限内） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| IN | IN-2.2 | └ 5 バイト（ファイルが上限を超える） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[結果の種類]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ Parsed | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ Invalid |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| OU | OU-1.3 | └ TooLarge |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[誤りの理由]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ SYNTAX を含む |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ UNSUPPORTED_VERSION を含む |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ MISSING_KEY を含む |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ UNKNOWN_KEY を含む |  |  |  |  | ◯ |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ DUPLICATE_KEY を含む |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ INVALID_VALUE を含む |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ INVALID_ROLE_NAME を含む |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ INVALID_TARGET_NAME を含む |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.9 | └ COLUMN_AUX_NOT_ALLOWED を含む |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.10 | └ 誤りは DUPLICATE_ROLE の1件だけ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.11 | └ 誤りは INVALID_VALUE の1件だけ |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-2.12 | └ 誤りは TAG_NOT_ALLOWED の1件だけ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.13 | └ 誤りは TOO_MANY_ALIASES の1件だけ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-3 | **[誤りの位置]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 1件目の誤りが 1 行 1 列（根）を指す |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |

### 1-2. 書き出しの名前の書き方（TransferExporter）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[needsQuote に渡す名前]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 予約語（true・null・~） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 数字で始まる（1） |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 先頭が特別な文字（-x・#x・@a・'a） |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ 途中に特別な文字（a: b・a"b） |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.5 | └ 前後に空白（" x"・"x "） |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.6 | └ 空文字 |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.7 | └ 日本語だけ（営業） |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2 | **[quote に渡す名前]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 二重引用符を含む（a"b） |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3 | **[sorted に渡す名前]** |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ b・a・営 の順 |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[needsQuote の結果]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ true（引用符が要る） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-1.2 | └ false（引用符は要らない） |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2 | 二重引用符で囲み、バックスラッシュでエスケープした文字列 |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3 | a・b・営 の順に並ぶ |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `acceptsValidFile` — 正しいファイルは Parsed
- C02: `reportsErrors`（1つ目）— 構文の誤り
- C03: `reportsErrors`（2つ目）— 対応していない版
- C04: `reportsErrors`（3つ目）— version が無い
- C05: `reportsErrors`（4つ目）— 根の知らない項目
- C06: `reportsErrors`（5つ目）— キーの重複
- C07: `reportsErrors`（6つ目）— main の値の誤り
- C08: `reportsErrors`（7つ目）— create の値の誤り
- C09: `reportsErrors`（8つ目）— ロール名の誤り
- C10: `reportsErrors`（9つ目）— 対象の名前の誤り
- C11: `reportsErrors`（10個目）— 列に create
- C12: `reportsErrors`（11個目）— ロールの中の知らない項目
- C13: `reportsErrors`（12個目）— 大文字小文字違いのロール名は DUPLICATE_ROLE
- C14: `reportsErrors`（13個目）— roles の型の誤りは INVALID_VALUE
- C15: `reportsErrors`（14個目）— タグは TAG_NOT_ALLOWED
- C16: `reportsErrors`（15個目）— アンカーとエイリアスは TOO_MANY_ALIASES
- C17: `reportsErrors`（16個目）— 空のファイルは INVALID_VALUE（根が対応表でない）
- C18: `nullColumnIsOneError`（値 ""）— 誤りは1件
- C19: `nullColumnIsOneError`（値 " null"）— 誤りは1件
- C20: `nullColumnIsOneError`（値 " ~"）— 誤りは1件
- C21: `rootErrorsPointToRoot`（"version: 1\n"）— 根の位置
- C22: `rootErrorsPointToRoot`（"xxx\n"）— 根の位置
- C23: `rejectsTooLarge` — 上限超えは TooLarge
- C24: `quotesNamesThatNeedIt`（true・null・~）— 予約語
- C25: `quotesNamesThatNeedIt`（1）— 数字始まり
- C26: `quotesNamesThatNeedIt`（-x・#x・@a・'a）— 先頭の特別な文字
- C27: `quotesNamesThatNeedIt`（a: b・a"b）— 途中の特別な文字
- C28: `quotesNamesThatNeedIt`（" x"・"x "）— 前後の空白
- C29: `quotesNamesThatNeedIt`（""）— 空文字
- C30: `quotesNamesThatNeedIt`（営業）— 引用符は要らない
- C31: `quotesNamesThatNeedIt`（quote("a\"b")）— エスケープ
- C32: `quotesNamesThatNeedIt`（sorted）— 並べ替え

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 6 ／ 列 32。`reportsErrors` は 16 の独立した入力なので 16 列（C02〜C17）。`nullColumnIsOneError`・`rootErrorsPointToRoot` の繰り返しは要素ごとに列に分けた。`quotesNamesThatNeedIt` の 13 個の名前は、引用符が要る理由の種類ごとに6列（C24〜C29）にまとめた（同じ IN/OU になるため）。32 列あるので表を2つに分けた。
- 直した: C13〜C17 は以前は誤りが1件以上あることだけを見ていたが、理由の一覧（1件）まで確かめる。C13 は本体が全角の Ａ と ａ を正規化・小文字化した鍵で重複とし `DUPLICATE_ROLE` を返すことを確かめる。C16 はエイリアスを1つも許さない（上限 0）ため TOO_MANY_ALIASES、C17 は根が無い（対応表でない）ため INVALID_VALUE。
- 誤りの位置（行・列）を確かめるのは C21・C22 だけで、他の誤りの位置は確かめていない。
- C23 はファイル全体が上限を超える場合だけで、1行が長すぎる場合（`MAX_LINE`）の TooLarge は確かめていない。
- C01 は Parsed であることだけで、読み取った中身（ロール名・設定の値）は確かめていない。
- delete の値の誤り、列の delete の指定、表名・列名の誤りは確かめていない。
