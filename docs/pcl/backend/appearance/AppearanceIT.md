# AppearanceIT

- 対象: `backend/src/test/java/cherry/mastersmith/appearance/AppearanceIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: H2 メモリDB・実際の HTTP 待ち受けで Spring Boot を起こす。入れ子クラスごとに設定を変えて起こす）＋単体（外側の `invalidFallsBack` は静的メソッドの直接呼び出し）
- 対象クラス: `cherry.mastersmith.appearance.AppearanceConfig`（`AppearanceController` の `GET /api/appearance`・`pick`）
- 仕様メモ: `GET /api/appearance` は認証を求めず、起動時に点検した見た目（`mastersmith.appearance.brand-color`・`font-family`）を `{"brandColor","fontFamily"}` で返す（UI-070・UI-071）。既定は blue・sans。許されない値は既定にする。API の応答には `Cache-Control: no-store` が付く（PLT-004）。補助: `ApiTestBase`（`http` で HTTP を送る、`call(method, path, token, body)`）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[起動時の設定 mastersmith.appearance.*]** |  |  |  |  |  |  |
| IN | IN-1.1 | └ 設定なし（既定） | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-1.2 | └ brand-color=green・font-family=serif |  |  |  | ◯ |  |  |
| IN | IN-2 | **[HTTP の要求]** |  |  |  |  |  |  |
| IN | IN-2.1 | └ GET /api/appearance・Authorization なし | ◯ |  |  | ◯ |  |  |
| IN | IN-2.2 | └ PUT /api/appearance・Authorization なし |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ GET /api/appearance・不正な Bearer トークン（abc） |  |  | ◯ |  |  |  |
| IN | IN-3 | **[pick の直接呼び出し（ブランドカラー・既定 blue）]** |  |  |  |  |  |  |
| IN | IN-3.1 | └ 許す値に無い値（pink） |  |  |  |  | ◯ |  |
| IN | IN-3.2 | └ 大文字と小文字だけ違う値（Green） |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP の応答]** |  |  |  |  |  |  |
| OU | OU-1.1 | └ 状態 200 | ◯ |  |  | ◯ |  |  |
| OU | OU-1.2 | └ 本文が {"brandColor":"blue","fontFamily":"sans"} | ◯ |  |  |  |  |  |
| OU | OU-1.3 | └ Cache-Control: no-store | ◯ |  |  |  |  |  |
| OU | OU-1.4 | └ 本文が {"brandColor":"green","fontFamily":"serif"} |  |  |  | ◯ |  |  |
| OU | OU-1.5 | └ 状態 401 |  | ◯ | ◯ |  |  |  |
| OU | OU-1.6 | └ エラー応答の code が AUTHENTICATION_REQUIRED |  | ◯ | ◯ |  |  |  |
| OU | OU-2 | **[pick の戻り値]** |  |  |  |  |  |  |
| OU | OU-2.1 | └ 既定 blue を返す |  |  |  |  | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `Defaults.returnsDefaultsWithoutAuthentication（GET・認証なし）` — 認証なしで既定の見た目を返す
- C02: `Defaults.returnsDefaultsWithoutAuthentication（PUT）` — 変更の要求は認証なしでは 401
- C03: `Defaults.returnsDefaultsWithoutAuthentication（不正なトークン）` — 公開の API でも不正なトークンが付けば 401
- C04: `Configured.returnsConfigured` — 設定した見た目を返す
- C05: `invalidFallsBack（pink）` — 許されない色は既定
- C06: `invalidFallsBack（Green）` — 大文字と小文字を区別し、Green は許されない

## 3. 変換メモ・抜け漏れ/要確認事項

- `returnsDefaultsWithoutAuthentication` は3つの要求（GET・PUT・不正なトークンの GET）を3列に、`invalidFallsBack` は2つの値を2列に分けた。
- C04 は、もとは本文だけを確かめていた。状態コード 200 の確かめを足した（Cache-Control は見ていない）。C02・C03 は、もとは状態コードだけを見ていた。code も確かめるように直した（OU-1.6）。
- PUT が 401 になるのは、`/api/appearance` で認証なしに許されるのが GET だけだからと読める（`ErrorResponsesIT` C06 でも同じ要求を確認している）。PUT の受け口があるかどうかはこのテストでは分からない。
- 許されない設定値で起動したときの応答（既定にして返すこと）と WARN の出力は、HTTP の段では検証していない（`pick` の直接呼び出しで代わりに確認）。
