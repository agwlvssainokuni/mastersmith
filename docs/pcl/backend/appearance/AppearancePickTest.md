# AppearancePickTest

- 対象: `backend/src/test/java/cherry/mastersmith/appearance/AppearancePickTest.java`
- 種別: 単体テスト（Spring を起こさず静的メソッドを直接呼ぶ）
- 対象クラス: `cherry.mastersmith.appearance.AppearanceConfig`（`pick`）
- 仕様メモ: インスタンスの見た目（UI-070・UI-071）。`pick(名前, 値, 許す値の集合, 既定)` は、値が null・空なら既定、許す値に含まれればその値、それ以外は WARN を出して既定を返す。ブランドカラーの許す値は blue・green・purple・orange（既定 blue）、フォントは sans・serif（既定 sans）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[設定の種類]** |  |  |  |  |
| IN | IN-1.1 | └ ブランドカラー（BRAND_COLORS・既定 blue） | ◯ | ◯ | ◯ |  |
| IN | IN-1.2 | └ フォント（FONT_FAMILIES・既定 sans） |  |  |  | ◯ |
| IN | IN-2 | **[設定の値]** |  |  |  |  |
| IN | IN-2.1 | └ 許す値（green） | ◯ |  |  |  |
| IN | IN-2.2 | └ null |  | ◯ |  |  |
| IN | IN-2.3 | └ 空文字 |  |  | ◯ |  |
| IN | IN-2.4 | └ 許す値に無い値（comic） |  |  |  | ◯ |
| OU | OU-1 | **[戻り値]** |  |  |  |  |
| OU | OU-1.1 | └ 渡した値をそのまま返す | ◯ |  |  |  |
| OU | OU-1.2 | └ 既定の値を返す |  | ◯ | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `picksAllowedValueOrFallsBack（green）` — 許す値はそのまま使う
- C02: `picksAllowedValueOrFallsBack（null）` — null は既定 blue
- C03: `picksAllowedValueOrFallsBack（空文字）` — 空文字は既定 blue
- C04: `picksAllowedValueOrFallsBack（comic）` — フォントの許されない値は既定 sans

## 3. 変換メモ・抜け漏れ/要確認事項

- 1つの @Test の中の4つの assert をそれぞれ独立の入力パターンとして4列に分けた。
- 許されない値のときの WARN の出力は検証していない（null・空のときに WARN を出さないことも未検証）。
- フォントの許す値（sans・serif）をそのまま返す組み合わせ、ブランドカラーの許されない値は `AppearanceIT.invalidFallsBack` が受け持つ。
