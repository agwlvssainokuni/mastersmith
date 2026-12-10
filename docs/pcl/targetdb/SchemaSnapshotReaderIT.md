# SchemaSnapshotReaderIT

- 対象: `backend/src/test/java/cherry/mastersmith/targetdb/SchemaSnapshotReaderIT.java`
- 種別: 結合テスト（Testcontainers で MySQL・MariaDB・PostgreSQL の実際の DB を起こし、Spring は起こさずにスキーマを読んで DSL を作る）
- 対象クラス: `SchemaSnapshotReader`（ほかに `TargetConnections`・`TargetDbSettings`・`DslGenerator`・`DslLoader`）
- 仕様メモ: 対象DB の設定のスキーマを読んで写し（`SchemaSnapshot`）を作り、DSL の生成・照合に使う。目的（`TargetSchemaSource.Purpose`）は GENERATE・COMPARE。コンテナは `TargetDbContainers`（版をダイジェストで固定、テストの間で使い回す）で起こし、管理者の接続で表を作る。コンテナの実行環境が無いときは `ContainerRuntimeCondition` がクラスごと飛ばす（CI では失敗にする。PLT-090）。補助の `generate()` は写しから DSL を作って読み込み、誤りが 0 件であることと、もう一度スキーマを読んで作り直してもハッシュが同じであることを確かめてからモデルを返す（どの生成のテストでもこの2点を確かめる）。

## 1. マトリクス型PCL

### 1-1. MySQL（C01〜C08）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[MySQL のスキーマ shop]** |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ テーブル dept・emp（emp から dept への外部キー）を GENERATE で読んで生成 | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ dept.code: VARCHAR(10) NOT NULL・コメント「部署コード」・主キー |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.3 | └ dept.note: VARCHAR(300) |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.4 | └ emp.no: INT UNSIGNED NOT NULL・主キー |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.5 | └ emp.dept_code: VARCHAR(10) NOT NULL・外部キー |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.6 | └ emp.active: TINYINT(1) NOT NULL DEFAULT 1 |  |  |  |  |  | ◯ |  |  |
| IN | IN-1.7 | └ emp.meta: JSON |  |  |  |  |  |  | ◯ |  |
| IN | IN-1.8 | └ emp.at: DATETIME(3) |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[生成した DSL]** |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 誤り 0 件で読め、2回読んで作ってもハッシュが同じ | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ メニューが2件 | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 日本語の表示名が「部署コード」、検索の演算子 EQUALS |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.4 | └ 入力部品 textarea |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.5 | └ 型名 `int unsigned` |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.6 | └ 入力部品 select |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.7 | └ 入力部品 checkbox、検証なし |  |  |  |  |  | ◯ |  |  |
| OU | OU-1.8 | └ 検索しない |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.9 | └ 精度 3 |  |  |  |  |  |  |  | ◯ |

### 1-2. MariaDB（C09〜C13）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C09 | C10 | C11 | C12 | C13 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[MariaDB のスキーマ shop のテーブル t]** |  |  |  |  |  |
| IN | IN-1.1 | └ テーブル t を GENERATE で読んで生成 | ◯ |  |  |  |  |
| IN | IN-1.2 | └ id: INT AUTO_INCREMENT・主キー |  | ◯ |  |  |  |
| IN | IN-1.3 | └ flag: BIT(1) |  |  | ◯ |  |  |
| IN | IN-1.4 | └ flags: BIT(8) |  |  |  | ◯ |  |
| IN | IN-1.5 | └ u: TINYINT(1) UNSIGNED |  |  |  |  | ◯ |
| OU | OU-1 | **[生成した DSL]** |  |  |  |  |  |
| OU | OU-1.1 | └ 誤り 0 件で読め、2回読んで作ってもハッシュが同じ | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 検証なし |  | ◯ |  |  |  |
| OU | OU-1.3 | └ 入力部品 checkbox |  |  | ◯ |  | ◯ |
| OU | OU-1.4 | └ 検索しない |  |  |  | ◯ |  |

### 1-3. PostgreSQL（C14〜C25）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[PostgreSQL のスキーマ sales（管理者で読む）]** |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ テーブル dept・orders とビュー v_orders を GENERATE で読んで生成 | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ dept.code: varchar(10) 主キー・列のコメント「部署コード」 |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ orders.id: serial 主キー |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ orders.dept: varchar(10)・dept.code への外部キー |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ orders.at: timestamptz NOT NULL |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.6 | └ orders.at3: timestamp(3) |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.7 | └ orders.price: numeric(10,2) |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-1.8 | └ orders.flag: boolean |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-1.9 | └ orders.id2: uuid |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.10 | └ ビュー v_orders |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2 | **[読み取りだけの利用者（スキーマ ro）]** |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ SELECT だけを許した利用者で、複合主キー（sub, id）と外部キーのある emp を読む |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3 | **[つながらない対象DB]** |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 127.0.0.1 のポート 1・接続の待ち 500ms で COMPARE で読む |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[生成した DSL]** |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 誤り 0 件で読め、2回読んで作ってもハッシュが同じ | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 日本語の表示名が「部署コード」 |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 検証なし |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 入力部品 select |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 型名 timestamptz、精度を書かない、検証は required だけ |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ 精度 3 |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.7 | └ 精度 10 |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.8 | └ 入力部品 checkbox |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-1.9 | └ 検索しない |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1.10 | └ ビューとして扱う（view が true） |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2 | **[写し]** |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 主キーが sub・id の順、外部キーが1件 |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3 | **[失敗]** |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ TargetDbException（理由 CONNECTION_FAILED） |  |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `generatesFromMysql`（全体） — 生成・検証・決まった出力・メニューの数
- C02: `generatesFromMysql`（dept.code） — コメントの表示名・検索
- C03: `generatesFromMysql`（dept.note） — 長い文字列
- C04: `generatesFromMysql`（emp.no） — 符号なし整数の型名
- C05: `generatesFromMysql`（emp.dept_code） — 外部キーは select
- C06: `generatesFromMysql`（emp.active） — tinyint(1) は checkbox
- C07: `generatesFromMysql`（emp.meta） — json は検索しない
- C08: `generatesFromMysql`（emp.at） — 日時の精度
- C09: `generatesFromMariadb`（全体） — 生成・検証・決まった出力
- C10: `generatesFromMariadb`（id） — 自動採番は検証なし
- C11: `generatesFromMariadb`（flag） — BIT(1) は checkbox
- C12: `generatesFromMariadb`（flags） — BIT(8) は検索しない
- C13: `generatesFromMariadb`（u） — 符号なし TINYINT(1) は checkbox
- C14: `generatesFromPostgresql`（全体） — 生成・検証・決まった出力
- C15: `generatesFromPostgresql`（dept.code） — 列のコメントの表示名
- C16: `generatesFromPostgresql`（orders.id） — serial は検証なし
- C17: `generatesFromPostgresql`（orders.dept） — 外部キーは select
- C18: `generatesFromPostgresql`（orders.at） — timestamptz の型・精度・検証
- C19: `generatesFromPostgresql`（orders.at3） — 精度 3
- C20: `generatesFromPostgresql`（orders.price） — numeric の精度
- C21: `generatesFromPostgresql`（orders.flag） — boolean は checkbox
- C22: `generatesFromPostgresql`（orders.id2） — uuid は検索しない
- C23: `generatesFromPostgresql`（v_orders） — ビュー
- C24: `readsKeysAsSelectOnlyUser` — 読み取りだけの利用者でもキーを読める
- C25: `unreachableIsConnectionFailed` — つながらないときの理由

## 3. 変換メモ・抜け漏れ/要確認事項

- 生成のテストは1つの DB のスキーマから作った DSL を列ごとに確かめているので、全体（補助の `generate()` の中の確認）と列ごとに列を分けた。DB ごとに表を分けた（行の採番は表ごとに独立）。
- 補助の `generate()` の確認（誤り 0 件・ハッシュが同じ）はどの生成のテストでも行うが、列ごとの列には重ねず、各 DB の全体の列（C01・C09・C14）にだけ付けた。
- C25 は Testcontainers を使わない（つながらない宛先）が、クラスとしてはコンテナを使うので、コンテナの実行環境が無いと一緒に飛ばされる。
- コンテナは使い回すので、表を `IF NOT EXISTS` で作っている。PostgreSQL の C14〜C23 は管理者で読んでおり、C24 だけが読み取りだけの利用者。MySQL・MariaDB での読み取りだけの利用者、COMPARE で読むときの成功、時間切れ（TIMEOUT）は確かめていない。
- C18 は NOT NULL の timestamptz の検証が required だけ（maxLength などなし）であること、PostgreSQL の既定の精度 6 は書かないことを確かめている。
