# ProblemResponderTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/error/ProblemResponderTest.java`
- 種別: 単体テスト（Spring を起こさず、Mock の要求・応答で直接呼ぶ）
- 対象クラス: `cherry.mastersmith.common.error.ProblemResponder`（`baseUrl`・`body`・`write`）
- 仕様メモ: エラー応答（ERR-001〜007）を組み立てて書く。ベースURL（ERR-002）は `mastersmith.web.base-url` が空白でなければ前後の空白と末尾の `/` を除いて使い、無ければ要求のスキーム（小文字にする）・ホスト（IPv6 は `[]` で囲む）・ポート（既定のポートと 0 以下は省く）から作る。本文の拡張の項目は予約のキー（type・title・status・detail・instance・code・traceId）を上書きできない。title・detail は Accept-Language の言語。応答が確定済みなら何もしない。補助: `responder(baseUrl)`（ベースURL の設定だけ変えた ProblemResponder を作る）、`request(scheme, host, port)`（GET /api/x の Mock の要求）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[設定のベースURL]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ " https://example.com/app// "（前後に空白・末尾に / が2つ） | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ null |  | ◯ |  |  | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ 空文字 |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ 空白だけ |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2 | **[要求のスキーム・ホスト・ポート]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ http・h・8080 | ◯ |  |  |  |  | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2.2 | └ http・h・80 |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ HTTPS（大文字）・h・443 |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.4 | └ https・::1・8443 |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.5 | └ http・[::1]・-1 |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3 | **[本文の組み立て body()]** |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ Accept-Language: en |  |  |  |  |  | ◯ | ◯ |  |  |
| IN | IN-3.2 | └ VALIDATION_FAILED・detail なし・拡張 {code: OTHER, fieldErrors: []} |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.3 | └ VALIDATION_FAILED・detail あり（詳しく / In detail）・拡張なし |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-4 | **[応答の書き出し write()（INTERNAL_ERROR）]** |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 応答が確定済み |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.2 | └ 応答が未確定 |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[ベースURL]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ https://example.com/app（空白と末尾の / を除く） | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ http://h（既定のポートを省く） |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ https://h（スキームを小文字にし、既定のポートを省く） |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.4 | └ https://[::1]:8443（IPv6 を [] で囲む） |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.5 | └ http://[::1]（囲み済みはそのまま・ポートが 0 以下なら省く） |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2 | **[本文]** |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ code は拡張で上書きされず VALIDATION_FAILED |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.2 | └ 予約でない拡張の項目 fieldErrors は載る |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.3 | └ title が英語 Validation failed |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.4 | └ detail が指定した文の英語 In detail |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3 | **[書き出し]** |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 何も書かない（本文が空） |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3.2 | └ 状態 500 |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-3.3 | └ Content-Type が application/problem+json で始まる |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `baseUrls（設定あり）` — 設定のベースURL を整えて使う
- C02: `baseUrls（null・http:80）` — 要求から作り既定のポートを省く
- C03: `baseUrls（空・HTTPS:443）` — スキームを小文字にする
- C04: `baseUrls（空白・IPv6）` — IPv6 のホストを [] で囲む
- C05: `baseUrls（null・[::1]:-1）` — 囲み済みの IPv6・ポートなし
- C06: `bodyKeepsReservedKeysAndLanguage（拡張）` — 予約のキーを守り、言語に従う
- C07: `bodyKeepsReservedKeysAndLanguage（detail）` — 指定の detail を言語で選ぶ
- C08: `doesNothingOnCommittedResponse（確定済み）` — 確定済みの応答には書かない
- C09: `doesNothingOnCommittedResponse（未確定）` — 対照: 未確定なら 500 の Problem Details を書く

## 3. 変換メモ・抜け漏れ/要確認事項

- `baseUrls` は5つの組を5列に、`bodyKeepsReservedKeysAndLanguage` と `doesNothingOnCommittedResponse` はそれぞれ2つの呼び出しを2列に分けた。
- C02〜C05 は「設定が null・空・空白なら要求から作る」と「要求からの組み立ての規則」を同時に確かめており、設定の種類と要求の種類の組み合わせは一通りずつしかない。
- 未網羅: detail を指定しないときの既定の description、instance（問い合わせ付きのとき出さない）、traceId の有無、Content-Language を消すこと、日本語の場合。
