# AcceptLanguageResolverTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/i18n/AcceptLanguageResolverTest.java`
- 種別: 単体テスト（`@ParameterizedTest` を含む）
- 対象クラス: `cherry.mastersmith.common.i18n.AcceptLanguageResolver`（`resolve`）
- 仕様メモ: `Accept-Language` から表示言語（JA・EN）を決める（PLT-100・ERR-004）。項目を q 値の大きい順（同じ q は書かれた順）に並べ、q=0 の項目は除く。先頭の言語部分が最初に ja か en に当たったものを使う（大文字と小文字を区別しない）。形式の誤りの項目（言語の範囲・q 値。q は 0〜1 で小数3桁まで）は捨てる。見るのは先頭から 50 個まで。null・空・どれにも当たらなければ日本語。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[ヘッダーの有無]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ null |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.2 | └ 空文字 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2 | **[並べ替えと q 値]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ q の指定なしの先頭の項目が ja・en に当たる | ◯ |  |  |  |  | ◯ |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ q 値の大きい項目を、書かれた順より優先する |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 同じ q 値の ja・en（書かれた順） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.4 | └ q=0 の項目（除く） |  |  | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ q 値の形式の誤り（abc・1.0001） |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ q=1.000（小数3桁は有効） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3 | **[言語の範囲]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ ja・en 以外の言語だけ（fr・de） |  | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 先頭が ja・en 以外で、後ろに ja・en がある |  |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 大文字（EN-gb） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ 地域の付いた形（en-US・ja-JP・fr-FR） | ◯ | ◯ |  |  |  | ◯ | ◯ |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.5 | └ 形式の誤り（!!!） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.6 | └ ワイルドカード * |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-4 | **[項目の数]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ ja・en 以外 50 個の後の 51 個目に en |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.2 | └ ja・en 以外 49 個の後の 50 個目に en |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[表示言語]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ EN | ◯ |  | ◯ | ◯ |  | ◯ |  |  |  |  |  | ◯ |  |  | ◯ |  |  |  | ◯ |
| OU | OU-1.2 | └ JA |  | ◯ |  |  | ◯ |  | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ |  | ◯ | ◯ | ◯ |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `resolvesLanguageFromHeader（[1] en-US,en;q=0.9,ja;q=0.8）` — 先頭の en-US で英語
- C02: `resolvesLanguageFromHeader（[2] fr-FR,fr;q=0.9）` — 当たりなしは日本語
- C03: `resolvesLanguageFromHeader（[3] ja;q=0,en;q=0.5）` — q=0 の ja を除き英語
- C04: `resolvesLanguageFromHeader（[4] de,EN-gb;q=0.7）` — de を飛ばし大文字の EN-gb で英語
- C05: `resolvesLanguageFromHeader（[5] !!!）` — 形式の誤りは捨てて日本語
- C06: `resolvesLanguageFromHeader（[6] en-US,en;q=0.9）` — 先頭の en-US で英語
- C07: `resolvesLanguageFromHeader（[7] fr-FR, en;q=0.5, ja;q=0.8）` — q の大きい ja を en より優先
- C08: `resolvesLanguageFromHeader（[8] fr, de）` — 当たりなしは日本語
- C09: `resolvesLanguageFromHeader（[9] en;q=0, ja;q=0.1）` — q=0 の en を除き ja
- C10: `resolvesLanguageFromHeader（[10] en;q=abc）` — q の形式の誤りで項目を捨てる
- C11: `resolvesLanguageFromHeader（[11] en;q=1.0001）` — 小数4桁の q は誤り
- C12: `resolvesLanguageFromHeader（[12] en;q=1.000）` — 小数3桁の q=1.000 は有効
- C13: `resolvesLanguageFromHeader（[13] *）` — * は ja・en に当たらず日本語
- C14: `resolvesLanguageFromHeader（[14] ja-JP）` — ja-JP で日本語
- C15: `resolvesLanguageFromHeader（[15] en;q=0.5, ja;q=0.5）` — 同じ q は書かれた順で en
- C16: `defaultsToJapaneseWhenMissing（null）` — null は日本語
- C17: `defaultsToJapaneseWhenMissing（空文字）` — 空は日本語
- C18: `looksAtOnlyFirstFiftyEntries（51 個目）` — 51 個目は見ない
- C19: `looksAtOnlyFirstFiftyEntries（50 個目）` — 50 個目までは見る

## 3. 変換メモ・抜け漏れ/要確認事項

- `resolvesLanguageFromHeader` は `@CsvSource` の 15 組を1組1列（C01〜C15。括弧の番号は組の順）に、`defaultsToJapaneseWhenMissing`（`@NullAndEmptySource`）は2列に、`looksAtOnlyFirstFiftyEntries` は2つの assert を境界の両側として2列に分けた。
- C01 と C06 は IN の印が同じ（どちらも先頭の en-US で決まる）。2つ目以降の項目の違いは結果に効かない組で、重なっている。
- OU-1.2 の JA には「ja に当たった」場合（C07・C09・C14）と「当たりなしで既定」の場合が混ざる。テストは戻り値だけを見ており、区別していない。
- 未網羅: 空白だけのヘッダー（コードでは既定）、q=0.000 や q=1 の大文字 Q、ja と en の両方に当たる q なしの並び。
