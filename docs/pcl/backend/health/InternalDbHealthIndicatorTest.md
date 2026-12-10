# InternalDbHealthIndicatorTest

- 対象: `backend/src/test/java/cherry/mastersmith/health/InternalDbHealthIndicatorTest.java`
- 種別: 単体テスト（メモリの H2 か、接続の処理だけを差し替えた `DataSource` の代わりを使う）
- 対象クラス: `InternalDbHealthIndicator`、`HealthProperties`
- 仕様メモ: 制限時間付きの内部DB の確認（PLT-051）。専用のスレッド1本で接続を借りて `SELECT 1` を流し、制限時間（`mastersmith.health.db-timeout`、既定 2 秒）の内に終われば UP、接続の失敗・時間切れ・前の確認がまだ動いている・スレッドが止められている（`destroy()` の後）のどれでも DOWN にする。前の確認が終わっていなければ新しい確認を始めない。DOWN の理由は WARN のログ（`reason`）に出す。テストの `dataSource(...)` は `getConnection` の動きだけを差し替えた代わりの `DataSource`、`indicator(ds, millis)` は制限時間をミリ秒で指定して作る補助。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[接続元]** | | | | | | |
| IN | IN-1.1 | └ メモリの H2（`SELECT 1` が通る） | ◯ | ◯ | | | | |
| IN | IN-1.2 | └ 接続ですぐに `SQLException`（SQLState `08001`）を投げる | | | ◯ | | | |
| IN | IN-1.3 | └ 接続が解放の合図まで戻らない（割り込みで抜ける） | | | | ◯ | | |
| IN | IN-1.4 | └ 接続が解放の合図まで戻らない（割り込みを受けても待ち続ける） | | | | | ◯ | ◯ |
| IN | IN-2 | **[制限時間]** | | | | | | |
| IN | IN-2.1 | └ 2,000 ミリ秒 | ◯ | ◯ | ◯ | | | |
| IN | IN-2.2 | └ 100 ミリ秒 | | | | ◯ | ◯ | ◯ |
| IN | IN-3 | **[呼び出しの時機]** | | | | | | |
| IN | IN-3.1 | └ 初めての `health()` | ◯ | | ◯ | ◯ | ◯ | |
| IN | IN-3.2 | └ `destroy()` の後の `health()` | | ◯ | | | | |
| IN | IN-3.3 | └ 時間切れの後、前の確認がまだ動いている間の `health()` | | | | | | ◯ |
| OU | OU-1 | **[状態]** | | | | | | |
| OU | OU-1.1 | └ UP | ◯ | | | | | |
| OU | OU-1.2 | └ DOWN | | ◯ | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2 | **[ログ（InternalDbHealthIndicator のロガーに付けた ListAppender で捕まえる）]** | | | | | | |
| OU | OU-2.1 | └ 何も出さない | ◯ | | | | | |
| OU | OU-2.2 | └ WARN・文 Internal DB health check failed を1件、reason が submit-failed・errorType が RejectedExecutionException | | ◯ | | | | |
| OU | OU-2.3 | └ WARN・文 Internal DB health check failed を1件、reason が error・errorType が SQLException | | | ◯ | | | |
| OU | OU-2.4 | └ WARN・文 Internal DB health check failed を1件、reason が timeout・timeoutMillis が 100 | | | | ◯ | | |
| OU | OU-2.5 | └ WARN・文 Internal DB health check failed、reason が出た順に timeout・previous-check-running | | | | | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `upWhenSelectWorks（初めの確認）` — `SELECT 1` が通れば UP
- C02: `upWhenSelectWorks（destroy の後）` — スレッドを止めた後は DOWN
- C03: `downWhenConnectionFails` — 接続の失敗で DOWN
- C04: `downOnTimeout` — 時間切れで DOWN
- C05: `downWhilePreviousCheckIsStillRunning（1回目）` — 時間切れで DOWN（割り込みでも接続の処理が終わらない）
- C06: `downWhilePreviousCheckIsStillRunning（2回目）` — 前の確認が動いている間は新しい確認を始めず DOWN

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4（すべて `@Test`）→ 列 6。`upWhenSelectWorks` と `downWhilePreviousCheckIsStillRunning` は前段を引き継ぐシナリオだが、呼び出しの時機（IN-3）が違うので 2 列ずつに分けた。C02 は C01 の、C06 は C05 の後の状態を前提にする。
- DOWN の理由（`timeout`・`error`・`previous-check-running`・`submit-failed`）は、もとはログを捕まえておらず区別していなかった。ロガーに Logback の `ListAppender` を付け、各列で WARN の `reason` などを確かめるように直した（OU-2）。OU-2.5 は C05・C06 の2回の呼び出しの後にまとめて1回確かめるので、両方の列の根拠にした。
- もとの `downOnTimeoutAndWhilePreviousCheckRuns` は名前に「前の確認が動いている間」を含むが、確かめるのは時間切れの DOWN の1回だけだった。前の確認が動いている間は `downWhilePreviousCheckIsStillRunning` が受け持つので、名前を `downOnTimeout` に直した。
- 時間切れの後、前の確認が終わってから再び確認すると UP に戻る（`running` の戻り）ことは確かめていない。
- `HealthProperties` の制限時間の既定（2 秒）と、0 以下を拒む検査はこのテストでは確かめていない。
