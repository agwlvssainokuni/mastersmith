# InternalDbMigrationRestartIT

- 対象: `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbMigrationRestartIT.java`
- 種別: 結合テスト（`SpringApplicationBuilder` で一時ディレクトリの H2 ファイルを内部DB にしてアプリを2回起動し、標準出力の JSON ログを捕まえる）
- 対象クラス: `InternalDbConfig`
- 仕様メモ: 起動のたびに Flyway の移行を当て、終わったら `"Internal DB migration finished"` の記録に当てた移行の数（`migrationCount`）とかかった時間（`migrationMillis`）を出す。移行は `V1__initial_schema.sql` の1本にまとめてあるため、空の DB では 1、当て済みの DB では 0 になる。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 |
| :--- | :--- | :--- | :---: | :---: |
| IN | IN-1 | **[内部DB の状態]** | | |
| IN | IN-1.1 | └ 空の H2 ファイル（一時ディレクトリ） | ◯ | |
| IN | IN-1.2 | └ 1回目の起動で移行を当てた同じ H2 ファイル | | ◯ |
| IN | IN-2 | **[操作]** | | |
| IN | IN-2.1 | └ アプリを起動して閉じる | ◯ | ◯ |
| OU | OU-1 | **[起動]** | | |
| OU | OU-1.1 | └ アプリの文脈が動いている（`isActive()`） | ◯ | ◯ |
| OU | OU-2 | **[移行の終わりの記録]** | | |
| OU | OU-2.1 | └ この起動で1件だけ出る（累計で1回目は1件、2回目は2件） | ◯ | ◯ |
| OU | OU-2.2 | └ `"migrationCount":1` | ◯ | |
| OU | OU-2.3 | └ `"migrationMillis"` のキーがある | ◯ | |
| OU | OU-2.4 | └ `"migrationCount":0` | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `appliesInitialMigrationThenNoneOnRestart（1回目の起動）` — 空の DB に初めの移行を1本当てる
- C02: `appliesInitialMigrationThenNoneOnRestart（2回目の起動）` — 当て済みの DB には何も当てない

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 1（`@Test`）→ 列 2。1つのシナリオだが、DB の状態（空・当て済み）が違うので列を分けた。C02 は C01 の結果（当て済みのファイル）を引き継ぐ。
- C02 は `migrationMillis` を確かめていない。
- PostgreSQL での再起動は確かめていない（PostgreSQL の移行は `InternalDbPostgresIT`・`InternalDbSchemaPostgresIT` が受け持つ）。
