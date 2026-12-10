# InternalDbPostgresIT

- 対象: `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbPostgresIT.java`
- 種別: 結合テスト（Spring Boot を実際の HTTP の待ち受けで起動。内部DB を Testcontainers の PostgreSQL の空の DB `internal_it` に向ける。タグ `internal-db-postgres`）
- 対象クラス: `InternalDbConfig`、`InternalDbKind`、`DbFailures`（`common.persistence`）、利用者の停止 API
- 仕様メモ: 内部DB が PostgreSQL のときは、接続のたびに `SET lock_timeout = '2s'` を流す（行の排他の待ちは約 2 秒で切れる）。`SELECT … FOR UPDATE` の待ちには別の上限（3,000 ミリ秒）があり、切れたら混み合い（409・`USER_ADMIN_BUSY`）にする。上限を一時的に変えても、接続の `lock_timeout` は 2 秒に戻る（IDB-034・IDB-035）。土台の `ApiTestBase` は HTTP の送り手・テスト用の利用者の作成（`TestUsers`）・ログイン（`AuthHttp`）を用意する。排他は、テストから別の JDBC 接続を張って `FOR UPDATE` で押さえ、後で巻き戻す。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** | | | | | | |
| IN | IN-1.1 | └ 内部DB が PostgreSQL（空の DB に起動時に移行を当てる） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[操作]** | | | | | | |
| IN | IN-2.1 | └ 起動後の接続で `lock_timeout` と移行の履歴を読む | ◯ | | | | | |
| IN | IN-2.2 | └ 管理者を作ってログインし、利用者の一覧 API（`GET /api/admin/users`）を呼ぶ | | ◯ | | | | |
| IN | IN-2.3 | └ 別の接続で利用者の行を `FOR UPDATE` で押さえたまま、アプリの接続で同じ行を `UPDATE` する | | | ◯ | | | |
| IN | IN-2.4 | └ 別の接続で対象の利用者の行を押さえたまま、管理者が停止 API（`POST /api/admin/users/{id}/suspend`）を呼ぶ | | | | ◯ | | |
| IN | IN-2.5 | └ C04 の上限切れの後、接続プールの上限の数だけ接続を同時に借り、それぞれで `lock_timeout` を読む | | | | | ◯ | |
| IN | IN-2.6 | └ 押さえを解いた後、同じ停止 API を呼ぶ | | | | | | ◯ |
| OU | OU-1 | **[接続の設定]** | | | | | | |
| OU | OU-1.1 | └ `lock_timeout` が `2s`（C05 はプールのすべての接続で） | ◯ | | | | ◯ | |
| OU | OU-2 | **[移行]** | | | | | | |
| OU | OU-2.1 | └ 成功した版付きの移行が1件（`flyway_schema_history`） | ◯ | | | | | |
| OU | OU-3 | **[API の応答]** | | | | | | |
| OU | OU-3.1 | └ 200 | | ◯ | | | | |
| OU | OU-3.2 | └ 409・`code` が `USER_ADMIN_BUSY` | | | | ◯ | | |
| OU | OU-3.3 | └ 204 | | | | | | ◯ |
| OU | OU-4 | **[排他の待ち]** | | | | | | |
| OU | OU-4.1 | └ 更新が例外で失敗する | | | ◯ | | | |
| OU | OU-4.2 | └ 失敗が排他の失敗と判定される（`DbFailures.isLockFailure`） | | | ◯ | | | |
| OU | OU-4.3 | └ 待った時間が 1.5〜5 秒（約 2 秒） | | | ◯ | | | |
| OU | OU-4.4 | └ 待った時間が 2.5〜8 秒（約 3 秒） | | | | ◯ | | |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `appliesAllMigrationsAndSetsLockTimeout` — 移行が1本当たり、接続の `lock_timeout` が 2 秒
- C02: `loginWorks` — PostgreSQL の内部DB でログインと管理 API が動く
- C03: `waitingForRowLockFailsAfterAboutTwoSeconds` — 行の排他の待ちが約 2 秒で切れ、排他の失敗になる
- C04: `forUpdateTimeoutBecomesBusyAndLockTimeoutReturnsToTwoSeconds（押さえている間の停止）` — `FOR UPDATE` の待ちが約 3 秒で切れ、409 `USER_ADMIN_BUSY`
- C05: `forUpdateTimeoutBecomesBusyAndLockTimeoutReturnsToTwoSeconds（上限切れの後の lock_timeout）` — プールのどの接続も待ちの上限は 2 秒のまま
- C06: `forUpdateTimeoutBecomesBusyAndLockTimeoutReturnsToTwoSeconds（押さえを解いた後の停止）` — 同じ操作が 204 で通る

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4（すべて `@Test`）→ 列 6。`forUpdateTimeoutBecomesBusyAndLockTimeoutReturnsToTwoSeconds` は前段を引き継ぐ一連のシナリオだが、確かめる観点（混み合い・設定の戻り・解いた後の成功）が別なので 3 列に分けた。C05・C06 は C04 の後の状態を前提にする。
- 直した: C05 は以前 `lock_timeout` を5回読んでいたが、プールのどの接続に当たるかは決まらず、全接続を見る保証が無かった。今はプールの上限（`HikariDataSource.getMaximumPoolSize()`）の数だけ接続を同時に借り、それぞれで読む。同時に借りるのでプールにある接続はすべて見る（環境の接続の使い回し方に頼らない）。根拠は `09-internal-db.md` の IDB-034（`FOR UPDATE` の 3,000 ミリ秒は問い合わせの間だけ `lock_timeout` を上書きし、終わると接続の 2 秒へ戻る）。
- C06 は停止の結果（利用者の `suspended` の値）を DB で確かめていない。
- C02 はログインの応答そのものは `AuthHttp.loginOk` の中で確かめる（ここでは一覧 API の 200 だけ）。
