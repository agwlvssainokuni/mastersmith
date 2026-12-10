# BusinessReadMysqlFamilyTestBase

- 対象: `backend/src/test/java/cherry/mastersmith/business/BusinessReadMysqlFamilyTestBase.java`（実行は子クラスの `backend/src/test/java/cherry/mastersmith/business/BusinessReadMysqlIT.java`・`backend/src/test/java/cherry/mastersmith/business/BusinessReadMariadbIT.java`）
- 種別: 結合テスト（抽象の共通クラス。子クラスが `@WebIntegrationTest` で Spring Boot を起こし、Testcontainers の MySQL・MariaDB を対象DB にして HTTP で API を呼ぶ）
- 対象クラス: `cherry.mastersmith.business.BusinessReadService`・`BusinessWriteService`、`cherry.mastersmith.business.RowValues`、`cherry.mastersmith.business.SqlDialect`
- 仕様メモ: MySQL・MariaDB での業務データの読み取り（と一部の書き込み）。値は DSL の型に従って文字で返す（BIZ-059・BIZ-062・BIZ-065）。tinyint(1) は真偽で、0・1 以外の値は読めない値として要求全体を 409 `BUSINESS_TARGET_DB_MISMATCH` にする（BIZ-017）。MySQL の timestamp は時差つき（`+00:00`）。CONTAINS の検索は LIKE の特殊文字（`%`・`_`・エスケープ文字 `!`・バックスラッシュ）を文字どおりに扱う。NULL は降順で先頭・昇順で末尾。DSL は `backend/src/test/resources/cherry/mastersmith/business/biz-mysql.yaml`（スキーマ `biz`）。`@BeforeEach` で DSL を当て、`biz` に FULL・作成可・削除可の利用者を作ってログインする。表は子クラスの `@BeforeAll` が `createTables` で作る（DB の時差は `+00:00`）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[対象DB]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ MySQL・MariaDB（`BusinessReadMysqlIT`・`BusinessReadMariadbIT` で同じ列を実行） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[表（スキーマ `biz`）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ `items`（bigint unsigned の主キー、datetime(3)・datetime・timestamp・tinyint(1)・date・time・decimal(10,2)） |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2.2 | └ `bad`（tinyint(1) に 2 を持つ行がある） |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ `auto`（AUTO_INCREMENT の単独主キー、timestamp(3)・tinyint(1)） | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ `auto2`（AUTO_INCREMENT と既定値 0 の複合主キー） |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[呼ぶ API]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 行の作成（`POST /api/tables/rows`） | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 行の更新（`PATCH /api/tables/rows`） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 詳細（`POST /api/tables/rows/get`） | ◯ |  |  | ◯ |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ 一覧（`POST /api/tables/rows/search`） |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-4 | **[値・条件]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 時差つきの日時（`2026-03-31T15:00:00Z`）と真偽 `true` で作成 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.2 | └ 値なしで作成 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.3 | └ 前と同じ値（flag `true`）で更新 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.4 | └ 主キーが bigint unsigned の最大値（18446744073709551615）の行を読む |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.5 | └ timestamp を時差つきの値（`+09:00`）で EQUALS 検索 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.6 | └ 真偽を CHOICE で `false` 検索 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.7 | └ datetime(3) の RANGE の上下限が小数秒の桁だけ違う（`.12`〜`.120`） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-4.8 | └ DSL の型で読めない値（tinyint(1) に 2）を含む一覧 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-4.9 | └ 読める値の行（flag 0）だけを詳細で読む |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-4.10 | └ CONTAINS に `%` を含む（`50%`） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-4.11 | └ CONTAINS に `_` を含む（`a_b`） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-4.12 | └ CONTAINS にエスケープ文字 `!` を含む |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4.13 | └ CONTAINS にバックスラッシュ `\` を含む |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-4.14 | └ 名前の降順で並べる（NULL の行あり） |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-4.15 | └ 名前の昇順で並べる（direction を省略） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.16 | └ 主キーの RANGE の下限だけに bigint unsigned の最大値 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[HTTP 状態・code]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 |  |  | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| OU | OU-1.2 | └ 201 | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 409 `BUSINESS_TARGET_DB_MISMATCH`（要求全体を失敗にする） |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[作成・更新の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 生成された主キー（`key.id`）を返す | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `key` を返さない |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ 値が変わらない行も一致した1行と数える（行が無い扱いにしない） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[値の文字（`values`・`key`）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ timestamp(3) は UTC の 3桁（`2026-03-31T15:00:00.000+00:00`） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ tinyint(1) の 1 は `"true"` | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ tinyint(1) の 0 は `"false"` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.4 | └ bigint unsigned の最大値を桁を落とさず文字で返す（`key.id`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.5 | └ datetime(3) は 3桁（`…02:30:00.120`）、datetime は小数秒なし（`…02:30:00`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.6 | └ timestamp は時差つき（`2026-01-01T00:00:00+00:00`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.7 | └ date はそのまま（`2026-02-28`）、24時間を超える time は DB の文字のまま（`838:59:59`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.8 | └ decimal(10,2) は scale のまま（`1.50`） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[検索の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ `total` が 1 |  |  |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-4.2 | └ `total` が 4（false の行だけ。NULL の行は含まない） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ 記号を文字どおりに扱った名前の1件だけ（LIKE の特殊文字のエスケープ） |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |
| OU | OU-4.4 | └ NULL が先頭 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-4.5 | └ NULL が末尾 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `writesWithGeneratedKeys（auto に作成 → 読み直し）` — 生成された主キーを返し、時差つき日時・真偽を読み直せる
- C02: `writesWithGeneratedKeys（auto2 に値なしで作成）` — 複合主キーの表は key を返さない
- C03: `writesWithGeneratedKeys（auto を同じ値で更新）` — 値が変わらなくても 200
- C04: `valuesAreRepresentedAsText（items の最大の主キーの行の詳細）` — 各型の値の文字の形
- C05: `valuesAreRepresentedAsText（ts の EQUALS 検索）` — 時差を直して同じ時点を見つける
- C06: `valuesAreRepresentedAsText（flag の CHOICE 検索）` — false の行だけ 4件
- C07: `valuesAreRepresentedAsText（dt の RANGE 検索）` — 小数秒の桁が違っても同じ時点
- C08: `unreadableBooleanIsMismatch（bad の一覧）` — 読めない真偽を含むと 409
- C09: `unreadableBooleanIsMismatch（bad の id 1 の詳細）` — 読める行は読める
- C10: `likeEscapesAndNullOrdering（50%）` — `%` を文字どおりに
- C11: `likeEscapesAndNullOrdering（a_b）` — `_` を文字どおりに（axb を含まない）
- C12: `likeEscapesAndNullOrdering（!）` — エスケープ文字そのものを検索できる
- C13: `likeEscapesAndNullOrdering（バックスラッシュ）` — MySQL のバックスラッシュを文字どおりに
- C14: `likeEscapesAndNullOrdering（名前の降順）` — NULL が先頭
- C15: `likeEscapesAndNullOrdering（名前の昇順）` — NULL が末尾
- C16: `likeEscapesAndNullOrdering（id の RANGE の下限）` — unsigned の最大値で範囲検索できる

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4件（このクラスで定義。子クラス 2つにはテストメソッドが無く、同じ 4件を MySQL・MariaDB で1回ずつ実行する）。PCL はこのクラスに1つ作り、子クラスの分は IN-1.1 で表した。子クラスの PCL は作っていない。
- 列は、メソッドの中の独立した要求ごとに分けた（`writesWithGeneratedKeys` 3列、`valuesAreRepresentedAsText` 4列、`unreadableBooleanIsMismatch` 2列、`likeEscapesAndNullOrdering` 7列、計 16列）。
- C01〜C03 は一連のシナリオ（C03 は C01 で作った行の id を使う）だが、確かめる性質が別なので列を分けた。
- C01 の作成の応答の `key.id` は文字として取り出しているだけで、値そのもの（1 など）は確かめていない。
- C02 は `auto` 表で取った定義の ID を `auto2` の作成にも使っている（定義の ID は DSL 全体のハッシュと作業の役割なので表に依らない、という前提）。`key` を返さないのは、本体（`BusinessWriteService` の作成）が MySQL 系では送らなかった主キーのカラムが1つのときだけ生成されたキーを取り、主キーのどれかの値が分からなければ `key` を空にするため（送らなかった主キーが `a`・`b` の2つ）。
- C03 は MySQL が既定では「変わった行の数」を返す（値が同じだと 0 行）のに対し、一致した行として数えることを確かめている。本体では対象DB の接続に `useAffectedRows=false` を設定している（`cherry.mastersmith.targetdb.TargetConnections`）。テストは 200 だけを見ている。
- C04 は1回の詳細の読み取りで多くのカラムを確かめているため1列にまとめ、OU を型ごとに分けた。
- C08 は HTTP 状態と code だけで、どの行・カラムが原因かの情報は確かめていない。
- 未網羅: MySQL 系での削除、書き込みの値の検査、権限による隠し、ページ送りは、このクラスでは扱っていない（PostgreSQL の結合テストの分担）。

