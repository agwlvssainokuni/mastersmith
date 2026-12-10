# ProblemsApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/common/error/ProblemsApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: H2 メモリDB・実際の HTTP 待ち受けで Spring Boot を起こし、認証なしで問題の説明の API を呼ぶ）
- 対象クラス: `cherry.mastersmith.common.error.ProblemsController`、`ProblemCodes`
- 仕様メモ: `GET /api/problems/{slug}` は認証なしで問題の種類の説明を返す（ERR-003・ERR-010）。既定は JSON（キーは code・status・title・description・resolution・language）で `Content-Language` 付き。Accept で text/html の方が好まれるときは HTML（script・style なし）を返す。言語は Accept-Language（既定は日本語）。未知の slug は 404 の Problem Details（NOT_FOUND）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[slug]** |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ ProblemCodes.all() の 63 種類すべての slug | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ validation-failed |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |
| IN | IN-1.3 | └ no-such-problem（未知） |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[Accept]** |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 指定なし | ◯ | ◯ |  |  |  |  | ◯ | ◯ |
| IN | IN-2.2 | └ text/html |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.3 | └ text/html;q=0.5, application/json |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.4 | └ */* |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.5 | └ image/png, text/*;q=0.2 |  |  |  |  |  | ◯ |  |  |
| IN | IN-3 | **[Accept-Language]** |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 指定なし | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ |
| IN | IN-3.2 | └ en |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[状態コード]** |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 | ◯ | ◯ | ◯ |  |  |  | ◯ |  |
| OU | OU-1.2 | └ 404 |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[応答のヘッダー]** |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ Content-Type が application/json で始まる |  | ◯ |  | ◯ | ◯ |  |  |  |
| OU | OU-2.2 | └ Content-Type が text/html;charset=UTF-8 |  |  | ◯ |  |  | ◯ |  |  |
| OU | OU-2.3 | └ Content-Type が application/problem+json |  |  |  |  |  |  |  | ◯ |
| OU | OU-2.4 | └ Content-Language: ja |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.5 | └ Content-Language: en |  |  |  |  |  |  | ◯ |  |
| OU | OU-3 | **[JSON の本文]** |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ code・status が定義と一致 | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ キーが code・status・title・description・resolution・language の順でちょうど |  | ◯ |  |  |  |  |  |  |
| OU | OU-3.3 | └ status 400・language ja・title が「入力の検証に失敗しました」 |  | ◯ |  |  |  |  |  |  |
| OU | OU-3.4 | └ title が英語 Validation failed |  |  |  |  |  |  | ◯ |  |
| OU | OU-3.5 | └ code が NOT_FOUND |  |  |  |  |  |  |  | ◯ |
| OU | OU-4 | **[HTML の本文]** |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ <html lang="ja"> とコードの欄（<dt>コード</dt><dd>VALIDATION_FAILED</dd>）を含む |  |  | ◯ |  |  |  |  |  |
| OU | OU-4.2 | └ <script・<style を含まない |  |  | ◯ |  |  |  |  |  |
| OU | OU-5 | **[前提の定義]** |  |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ ProblemCodes.all() が 63 件 | ◯ |  |  |  |  |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `allSixtyThreeProblemTypesAreDescribed（63 種類のループ）` — すべての種類の説明を返す
- C02: `returnsJsonByDefault` — 既定は日本語の JSON
- C03: `returnsHtmlWhenRequested` — text/html なら HTML
- C04: `negotiatesByQuality（html;q=0.5, json）` — q の大きい JSON を選ぶ
- C05: `negotiatesByQuality（*/*）` — 何でもよければ JSON
- C06: `negotiatesByQuality（image/png, text/*;q=0.2）` — 対応する形が text/* だけなら HTML
- C07: `usesEnglishWhenRequested` — 英語の求めには英語
- C08: `unknownSlugIsNotFound` — 未知の slug は 404 の Problem Details

## 3. 変換メモ・抜け漏れ/要確認事項

- `allSixtyThreeProblemTypesAreDescribed` は 63 種類のループだが IN・OU が同じなので1列にまとめた。`negotiatesByQuality` は3つの Accept を3列に分けた。
- C03・C07 は、もとは状態コードを見ていなかった。200 の確かめを足した（OU-1.1）。C04〜C06 は Content-Type だけを確認しており、状態コードは見ていない（成功の応答の取り決めの確かめなので、足していない）。
- 未網羅: 英語の HTML、Accept で JSON・HTML のどちらも受け付けないとき（406 になるかどうか）、resolution が null の種類の表し方。
