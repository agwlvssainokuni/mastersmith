# TargetDbErrorsTest

- 対象: `backend/src/test/java/cherry/mastersmith/targetdb/TargetDbErrorsTest.java`
- 種別: 単体テスト（Spring・DB を使わず、例外を作って分類の関数を呼ぶ）
- 対象クラス: `TargetDbErrors`
- 仕様メモ: 対象DB の失敗を見分ける（BIZ-017・BIZ-051）。例外の文言は読まず、例外の型・原因のつながり・SQLState・ベンダーのエラーコード（MySQL・MariaDB）で決める。読み取り（`classifyRead`）は BORROW（接続の借り出し）・TIMEOUT・DISCONNECTED・MISSING_OBJECT・VALUE_TYPE・OTHER、書き込み（`classifyWrite`）は UNIQUE・FOREIGN_KEY・NOT_NULL・MISSING_OBJECT・CONFLICT・REJECTED・TIMEOUT・DISCONNECTED・OTHER に分ける。時間切れ・切断は原因のつながりもたどる（SQLState 57014・70100 は時間切れ、08 で始まるものと IOException は切断）。`sqlException` は原因のつながりから最初の SQLException を返す。補助の `sql(state, code)` は SQLState とエラーコードを持つ SQLException を作る。

## 1. マトリクス型PCL

### 1-1. 読み取りの分類（classifyRead）（C01〜C14）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[例外の型・原因]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ SQLTransientConnectionException | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ SQLTimeoutException |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 原因が SocketTimeoutException の RuntimeException |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ 原因が IOException の RuntimeException |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ SQLException 以外（IllegalStateException） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[SQLState（エラーコード 0）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 57014 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 70100 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 08006 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 42P01 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2.5 | └ 22P02 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.6 | └ なし（null） |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3 | **[SQLState とエラーコードの組]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 42000・1146 |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.2 | └ HY000・1366 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.3 | └ HY000・1 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-1 | **[分類]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ BORROW | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ TIMEOUT |  | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ DISCONNECTED |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ MISSING_OBJECT |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |
| OU | OU-1.5 | └ VALUE_TYPE |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-1.6 | └ OTHER |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |

### 1-2. 書き込みの分類（classifyWrite）と SQLException の取り出し（C15〜C36）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 | C36 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[SQLState（エラーコード 0）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 23505 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ 23503 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ 23502 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ 42703 |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 40001 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ 40P01 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.7 | └ 23514 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.8 | └ 57014 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.9 | └ 08S01 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.10 | └ XX000 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.11 | └ なし（null） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2 | **[SQLState とエラーコードの組]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 23000・1062 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 23000・1451 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 23000・1452 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 23000・1048 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ HY000・1364 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 42000・1054 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ HY000・1205 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.8 | └ 22001・1406 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.9 | └ HY000・3819 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3 | **[SQLException 以外]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ IllegalStateException を分類する |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.2 | └ 原因の無い RuntimeException から SQLException を取り出す（`sqlException`） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[分類]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ UNIQUE | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ FOREIGN_KEY |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ NOT_NULL |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ MISSING_OBJECT |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ CONFLICT |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ REJECTED |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |
| OU | OU-1.7 | └ TIMEOUT |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.8 | └ DISCONNECTED |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.9 | └ OTHER |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |
| OU | OU-2 | **[SQLException の取り出し]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ null を返す |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `classifiesReads`（SQLTransientConnectionException） — 借り出しの失敗
- C02: `classifiesReads`（SQLTimeoutException） — 時間切れ
- C03: `classifiesReads`（原因が SocketTimeoutException） — 原因をたどって時間切れ
- C04: `classifiesReads`（57014） — 時間切れ
- C05: `classifiesReads`（70100） — 時間切れ
- C06: `classifiesReads`（08006） — 切断
- C07: `classifiesReads`（原因が IOException） — 原因をたどって切断
- C08: `classifiesReads`（42P01） — 対象が無い
- C09: `classifiesReads`（42000・1146） — 対象が無い
- C10: `classifiesReads`（22P02） — 値の型
- C11: `classifiesReads`（HY000・1366） — 値の型
- C12: `classifiesReads`（HY000・1） — その他
- C13: `classifiesReads`（SQLState なし） — その他
- C14: `classifiesReads`（IllegalStateException） — その他
- C15: `classifiesWrites`（23505） — 一意
- C16: `classifiesWrites`（23000・1062） — 一意
- C17: `classifiesWrites`（23503） — 外部キー
- C18: `classifiesWrites`（23000・1451） — 外部キー
- C19: `classifiesWrites`（23000・1452） — 外部キー
- C20: `classifiesWrites`（23502） — NULL 不可
- C21: `classifiesWrites`（23000・1048） — NULL 不可
- C22: `classifiesWrites`（HY000・1364） — NULL 不可
- C23: `classifiesWrites`（42703） — 対象が無い
- C24: `classifiesWrites`（42000・1054） — 対象が無い
- C25: `classifiesWrites`（40001） — 競合
- C26: `classifiesWrites`（40P01） — 競合
- C27: `classifiesWrites`（HY000・1205） — 競合
- C28: `classifiesWrites`（23514） — 拒否
- C29: `classifiesWrites`（22001・1406） — 拒否
- C30: `classifiesWrites`（HY000・3819） — 拒否
- C31: `classifiesWrites`（57014） — 時間切れ
- C32: `classifiesWrites`（08S01） — 切断
- C33: `classifiesWrites`（XX000） — その他
- C34: `classifiesWrites`（SQLState なし） — その他
- C35: `classifiesWrites`（IllegalStateException） — その他
- C36: `classifiesWrites`（`sqlException` の呼び出し） — SQLException が無ければ null

## 3. 変換メモ・抜け漏れ/要確認事項

- 各メソッドは入力を変えて同じ関数を何度も呼んでいるので、呼び出しごとに列を分けた。列が 25 を超えるので、読み取りと書き込みで表を分けた（行の採番は表ごとに独立）。
- C36 は `classifiesWrites` の末尾にある `sqlException` の確認で、書き込みの分類ではないが同じメソッドの中にあるので 1-2 の表に入れた。
- 本体の分類の集合のうち、テストに出てこない値がある（読み取り: 42703・42S02・42S22・22003・22007・22008・42883・22001・22018・HY000・1525、書き込み: 55P03・1213・22003 ほか REJECTED の SQLState・エラーコードの多く）。原因のつながりの中の SQLException（包まれた SQLException）の分類も確かめていない。
