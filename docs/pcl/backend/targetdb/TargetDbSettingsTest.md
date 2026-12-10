# TargetDbSettingsTest

- 対象: `backend/src/test/java/cherry/mastersmith/targetdb/TargetDbSettingsTest.java`
- 種別: 単体テスト（Spring を起こさず、設定の値（`TargetDbProperties`）を組んで点検の関数を呼ぶ）
- 対象クラス: `TargetDbSettings`
- 仕様メモ: 対象DB の設定を点検する（BIZ-002・BIZ-003）。起動時に1回だけ決め、動いている間は変わらない。必須の7項目（type・host・port・database・schema・username・password）がすべて空なら使わない（NOT_USED）。それ以外は項目ごとに点検し、誤りがあれば設定の名前（`mastersmith.target-db.…`）を並べて INVALID、無ければ USABLE。type は mysql・mariadb・postgresql（大文字小文字を区別しない）、port は 1〜65535、host にポートなどを含めない、database に `/?&;#@=:\'"`・空白・制御文字を含めない、接続の待ちは 250ms 以上、文の待ちは 1 秒以上、接続プールの空きの待ちは 10 秒以上。書き込み（BIZ-003）は利用者とパスワードの両方があるときだけ有効で、片方だけなら書き込みの誤りの項目に出す。接続情報は文字列にするとき伏せる（BIZ-007）。補助の `props()` はスキーマ app・読み取りの利用者 reader とそのパスワードを固定し、残りを引数で渡す。`ok(type)` はホスト db.example.com・ポート 5432・データベース app の正しい設定。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[必須の項目]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ すべて空（空白・空文字・null） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ type が postgresql、ほかも正しい |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ type が POSTGRESQL（大文字） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ type が mysql、port が 65535（上限ちょうど） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ type が oracle（対応しない） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ port が 0 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.7 | └ port が 65536 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.8 | └ port が abc |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.9 | └ host にポートを含む（db.example.com:5432） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.10 | └ database に `?` を含む（app?user=x） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2 | **[待ちの時間]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 接続の待ち 250ms、接続プールの空きの待ち 10s（下限ちょうど） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 接続の待ち 249ms |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.3 | └ 一覧の文の待ち 999ms |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.4 | └ 接続プールの空きの待ち 9s |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3 | **[書き込みの設定（読み取りの設定は正しい）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 書き込みの利用者・パスワードともに無し |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.2 | └ 書き込みの利用者だけ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.3 | └ 書き込みの利用者とパスワードの両方 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-4 | **[文字列にする]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ ホスト db.example.com・ポート 3306・読み取りと書き込みの資格情報のある設定を toString する |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[状態]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ NOT_USED、誤りの項目なし | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 使える（usable） |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[誤りの項目（その1件だけ）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `mastersmith.target-db.type` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `mastersmith.target-db.port` |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `mastersmith.target-db.host` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.4 | └ `mastersmith.target-db.database` |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `mastersmith.target-db.connect-timeout` |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.6 | └ `mastersmith.target-db.query-timeout.list` |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.7 | └ `mastersmith.target-db.pool.idle-timeout` |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-3 | **[書き込み]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 書き込みは無効、書き込みの誤りの項目なし |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.2 | └ 書き込みは無効、書き込みの誤りの項目は `mastersmith.target-db.write.password` だけ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.3 | └ 書き込みは有効 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-4 | **[秘密の伏せ字]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 文字列にホスト名・ポート・読み取りと書き込みの利用者名・読み取りと書き込みのパスワードが出ない |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `notUsedWhenAllBlank` — すべて空なら使わない
- C02: `usableWithValidValues`（postgresql） — 使える
- C03: `usableWithValidValues`（POSTGRESQL） — 型の大文字小文字を区別しない
- C04: `usableWithValidValues`（mysql・境界の値） — ポート・待ちの境界の値で使える
- C05: `reportsInvalidItemsByName`（oracle） — 型の誤り
- C06: `reportsInvalidItemsByName`（ポート 0） — ポートの誤り
- C07: `reportsInvalidItemsByName`（ポート 65536） — ポートの誤り
- C08: `reportsInvalidItemsByName`（ポート abc） — ポートの誤り
- C09: `reportsInvalidItemsByName`（ホストにポート） — ホストの誤り
- C10: `reportsInvalidItemsByName`（データベースに `?`） — データベースの誤り
- C11: `reportsInvalidItemsByName`（接続の待ち 249ms） — 下限未満
- C12: `reportsInvalidItemsByName`（一覧の文の待ち 999ms） — 下限未満
- C13: `reportsInvalidItemsByName`（空きの待ち 9s） — 下限未満
- C14: `writeSettings`（書き込みの設定なし） — 無効・誤りなし
- C15: `writeSettings`（利用者だけ） — 無効・パスワードの誤り
- C16: `writeSettings`（両方あり） — 有効
- C17: `toStringHidesSecrets` — 接続情報を伏せる

## 3. 変換メモ・抜け漏れ/要確認事項

- 各メソッドの中の入力ごとに列を分けた（`reportsInvalidItemsByName` のポートのループも値ごとに3列）。
- C17 は書き込みの利用者とパスワードの両方がある設定で、書き込みが有効であることを確かめたうえで、書き込みの利用者名（"write-user"）とパスワードが文字列に出ないことを確かめる（以前は書き込みが有効か、書き込みの利用者名が出ないかを見ていなかったのを直した）。
- C04 は待ちの下限ちょうど（250ms・10s）とポートの上限（65535）を一度に確かめている。ポートの下限ちょうど（1）は C09〜C13 の入力に使われているが、そこでは別の項目の誤りを確かめている。
- 必須の項目のうち schema・username・password が空のとき、文の待ちのうち一覧以外（generate・compare・detail・reference・write）、接続プールの最大数、待ちの値の書式の誤り（数値でない）、読み取りの設定が誤りのときに書き込みを無効にすること、書き込みのパスワードだけの場合は確かめていない。
