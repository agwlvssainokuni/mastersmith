# AuthSettingsTest

- 対象: `backend/src/test/java/cherry/mastersmith/auth/AuthSettingsTest.java`
- 種別: 単体テスト（Spring を起こさず `AuthSettings` を直接生成する）
- 対象クラス: `cherry.mastersmith.auth.AuthSettings`（入力は `AuthProperties`）
- 仕様メモ: 認証の設定の検証（AUTH-002・AUTH-003）。`AuthProperties` の値を確かめ、範囲の外なら `IllegalStateException` で起動を止める。誤りの文には設定の名前と範囲だけを載せ、値（署名鍵など）は載せない。署名鍵は Base64 で、復号して 32 バイト以上。ロックの閾値は 1 以上、bcrypt のコストは 4〜31。補助: `props(key, threshold, cost)` はアクセストークン 5 分・リフレッシュ 24 時間・ロック 30 分・保持 7 日の固定値に、鍵・閾値・コストだけを変えた設定を作る。`key(n)` は n バイトの 0 を Base64 にした値。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[署名鍵]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 空文字 | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ Base64 で 31 バイト |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ Base64 でない文字列 |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ Base64 で 32 バイト |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[ロックの閾値]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 0 |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ 1（下限） |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.3 | └ 5 | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ |  | ◯ | ◯ |
| IN | IN-3 | **[bcrypt のコスト]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 3 |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3.2 | └ 4（下限） |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.3 | └ 12 | ◯ | ◯ | ◯ | ◯ | ◯ |  |  | ◯ |  |  |
| IN | IN-3.4 | └ 31（上限） |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-3.5 | └ 32 |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1 | **[結果]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ `IllegalStateException` が出る | ◯ | ◯ | ◯ |  | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-1.2 | └ 生成でき、`lockThreshold()` が指定の値（5・1） |  |  |  | ◯ |  |  |  | ◯ |  |  |
| OU | OU-1.3 | └ 生成でき、`bcryptCost()` が指定の値（4・31） |  |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-2 | **[誤りの文]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 設定の名前 `MASTERSMITH_AUTH_SIGNING_KEY` を含む | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `32`（必要なバイト数）を含む |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ 署名鍵の値を含まない |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ 設定の名前 `MASTERSMITH_AUTH_LOCK_THRESHOLD` を含む |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.5 | └ 設定の名前 `MASTERSMITH_AUTH_PASSWORD_BCRYPT_COST` を含む |  |  |  |  |  | ◯ | ◯ |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `requiresSigningKeyOfAtLeast32Bytes`（空の鍵）— `IllegalStateException`、誤りの文に設定の名前
- C02: `requiresSigningKeyOfAtLeast32Bytes`（31 バイト）— `IllegalStateException`、誤りの文に 32 を含み、鍵の値を含まない
- C03: `requiresSigningKeyOfAtLeast32Bytes`（Base64 でない）— `IllegalStateException`
- C04: `requiresSigningKeyOfAtLeast32Bytes`（32 バイト）— 生成でき、閾値が読める
- C05: `rejectsOutOfRangeValues`（閾値 0）— `IllegalStateException`、文に設定の名前
- C06: `rejectsOutOfRangeValues`（コスト 3）— `IllegalStateException`、文に設定の名前
- C07: `rejectsOutOfRangeValues`（コスト 32）— `IllegalStateException`、文に設定の名前
- C08: `acceptsBoundaryValues`（閾値 1）— 生成でき、閾値が 1
- C09: `acceptsBoundaryValues`（コスト 4）— 生成でき、コストが 4
- C10: `acceptsBoundaryValues`（コスト 31）— 生成でき、コストが 31

## 3. 変換メモ・抜け漏れ/要確認事項

- 各テストの中の独立した生成を1列ずつにした。
- 直した: C01/C02 で例外の型を、C05〜C07 で誤りの文（設定の名前）も確かめる。境界の内側の値（閾値 1、コスト 4・31）が通ることを `acceptsBoundaryValues`（C08〜C10）で確かめる。
- C03（Base64 でない鍵）は型だけで、誤りの文は確かめていない。
- アクセストークン・リフレッシュトークン・ロックの長さ（0 以下を拒む）、保持期間（負を拒む）、未指定のときの既定値（閾値 5・コスト 12 など）はこのクラスでは確かめていない。
