# ProblemCatalogTest

- 対象: `backend/src/test/java/cherry/mastersmith/common/error/ProblemCatalogTest.java`
- 種別: 単体テスト（Spring を起こさない）
- 対象クラス: `cherry.mastersmith.common.error.ProblemCatalog`・`ProblemType`・`ProblemCodes`
- 仕様メモ: 問題の種類（ERR-010）。`ProblemType` の code は `^[A-Z][A-Z0-9_]*$`、status は 400〜599、名前などの文は空にできない（違えば IllegalArgumentException）。slug は code を小文字にし `_` を `-` にした値（ERR-003）、`toCode` はその逆。`ProblemCatalog` は code・slug が重なれば IllegalStateException で作れない（起動を失敗させる）。本番の定義（`ProblemCodes.all()`）は 63 種類。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[ProblemCatalog の組み立て]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ ProblemCodes.all()（本番の定義一式） | ◯ | ◯ |  |  |  |  |  |
| IN | IN-1.2 | └ 同じ ProblemType を2つ並べた一覧 |  |  |  | ◯ |  |  |  |
| IN | IN-2 | **[引き当て・変換]** |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ get("BUSINESS_ROW_NOT_FOUND") の slug |  | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ ProblemType.toCode("validation-failed") |  |  | ◯ |  |  |  |  |
| IN | IN-3 | **[ProblemType の生成]** |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ code が小文字（lower） |  |  |  |  | ◯ |  |  |
| IN | IN-3.2 | └ status が 399（400 未満） |  |  |  |  |  | ◯ |  |
| IN | IN-3.3 | └ title の日本語が空 |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[結果]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ all() が 63 件（重なりで失敗せずに作れる） | ◯ |  |  |  |  |  |  |
| OU | OU-1.2 | └ slug が business-row-not-found |  | ◯ |  |  |  |  |  |
| OU | OU-1.3 | └ code が VALIDATION_FAILED |  |  | ◯ |  |  |  |  |
| OU | OU-2 | **[例外]** |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ IllegalStateException |  |  |  | ◯ |  |  |  |
| OU | OU-2.2 | └ IllegalArgumentException |  |  |  |  | ◯ | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `containsSixtyThreeUniqueCodes（件数）` — 本番の定義は 63 種類
- C02: `containsSixtyThreeUniqueCodes（slug）` — code から slug を作る
- C03: `containsSixtyThreeUniqueCodes（toCode）` — slug から code に戻す
- C04: `rejectsDuplicateCodes` — code の重なりは作れない
- C05: `rejectsInvalidDefinitions（小文字の code）` — code の形式の誤り
- C06: `rejectsInvalidDefinitions（status 399）` — status の範囲の外
- C07: `rejectsInvalidDefinitions（空の title）` — 空の文

## 3. 変換メモ・抜け漏れ/要確認事項

- `containsSixtyThreeUniqueCodes` は件数・slug・toCode の3つの検証を3列に、`rejectsInvalidDefinitions` は3つの誤りを3列に分けた。
- 「重なりが無い」ことは assert ではなく、`new ProblemCatalog(...)` が例外を出さずに作れることで暗に確かめている（OU-1.1 に含めた）。
- 未網羅: slug だけの重なり（code が同じだと code の検査で先に失敗するため、slug の検査には届かない）、status 600 以上、英語の文や description が空の場合、未知の code の get（IllegalArgumentException）。
