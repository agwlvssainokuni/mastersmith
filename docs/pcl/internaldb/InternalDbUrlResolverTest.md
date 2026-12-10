# InternalDbUrlResolverTest

- 対象: `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbUrlResolverTest.java`
- 種別: 単体テスト
- 対象クラス: `InternalDbUrlResolver`、`InternalDbKind`
- 仕様メモ: 接続先の URL（`spring.datasource.url`）の先頭だけで内部DB の種類（H2・PostgreSQL）を決める（PLT-040・IDB-001）。判定は前方一致で、大文字と小文字を区別し、前後の空白を取らない。`null`・空・空白だけなら `EMPTY_URL`、どの接頭辞（`jdbc:h2:`・`jdbc:postgresql:`）にも当たらなければ `UNSUPPORTED_KIND` の `InternalDbStartupException` を投げる（ログは出さない）。種類ごとに移行の置き場と接続のたびに流す文を持つ（PostgreSQL は `SET lock_timeout = '2s'`）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[対応する URL]** | | | | | | | | | |
| IN | IN-1.1 | └ `jdbc:h2:` で始まる（`jdbc:h2:file:./data/mastersmith;DEFRAG_ALWAYS=TRUE`） | ◯ | | | | | | | | |
| IN | IN-1.2 | └ `jdbc:postgresql:` で始まる（`jdbc:postgresql://db:5432/x`） | | ◯ | | | | | | | |
| IN | IN-2 | **[空の URL]** | | | | | | | | | |
| IN | IN-2.1 | └ `null` | | | ◯ | | | | | | |
| IN | IN-2.2 | └ 空文字 `""` | | | | ◯ | | | | | |
| IN | IN-2.3 | └ 空白だけ `"   "` | | | | | ◯ | | | | |
| IN | IN-3 | **[対応しない URL]** | | | | | | | | | |
| IN | IN-3.1 | └ 対応しない製品（`jdbc:mysql://db:3306/x`） | | | | | | ◯ | | | |
| IN | IN-3.2 | └ 接頭辞の大文字違い（`JDBC:H2:mem:x`） | | | | | | | ◯ | | |
| IN | IN-3.3 | └ 先頭に空白（`" jdbc:h2:mem:x"`） | | | | | | | | ◯ | |
| IN | IN-3.4 | └ 対応しない製品（`jdbc:mariadb://db/x`） | | | | | | | | | ◯ |
| OU | OU-1 | **[戻り値]** | | | | | | | | | |
| OU | OU-1.1 | └ `InternalDbKind.H2` | ◯ | | | | | | | | |
| OU | OU-1.2 | └ `InternalDbKind.POSTGRESQL` | | ◯ | | | | | | | |
| OU | OU-1.3 | └ 移行の置き場が `classpath:db/migration-postgresql` | | ◯ | | | | | | | |
| OU | OU-1.4 | └ 接続のたびに流す文が `SET lock_timeout = '2s'` | | ◯ | | | | | | | |
| OU | OU-2 | **[例外]** | | | | | | | | | |
| OU | OU-2.1 | └ `InternalDbStartupException` が投げられる | | | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2.2 | └ 失敗の区分が `EMPTY_URL` | | | ◯ | ◯ | ◯ | | | | |
| OU | OU-2.3 | └ 失敗の区分が `UNSUPPORTED_KIND` | | | | | | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2.4 | └ 例外の文が `Internal DB startup failed: UNSUPPORTED_KIND`（URL を含まない） | | | | | | ◯ | ◯ | ◯ | ◯ |
| OU | OU-2.5 | └ 原因の例外を持たない（`getCause()` が `null`） | | | | | | ◯ | ◯ | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `resolvesH2` — H2 の URL を H2 と判定する
- C02: `resolvesPostgresql` — PostgreSQL の URL を PostgreSQL と判定し、移行の置き場と接続の初期化文を持つ
- C03: `rejectsEmptyUrl（null）` — `null` は `EMPTY_URL`
- C04: `rejectsEmptyUrl（""）` — 空文字は `EMPTY_URL`
- C05: `rejectsEmptyUrl（"   "）` — 空白だけは `EMPTY_URL`
- C06: `rejectsUnsupportedKinds（jdbc:mysql://db:3306/x）` — 対応しない製品は `UNSUPPORTED_KIND`
- C07: `rejectsUnsupportedKinds（JDBC:H2:mem:x）` — 大文字違いは一致としない
- C08: `rejectsUnsupportedKinds（" jdbc:h2:mem:x"）` — 前後の空白を取らない
- C09: `rejectsUnsupportedKinds（jdbc:mariadb://db/x）` — 対応しない製品は `UNSUPPORTED_KIND`

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4（`@Test` 2・`@ParameterizedTest` 2）→ 列 9。`@ParameterizedTest` は引数ごとに列を分けた（`rejectsEmptyUrl` は `@NullSource` と `@ValueSource` の 2 件で 3 列、`rejectsUnsupportedKinds` は 4 列）。
- `EMPTY_URL` の列（C03〜C05）は区分だけを確かめ、例外の文と原因の有無は確かめていない（`UNSUPPORTED_KIND` の列だけ OU-2.4・OU-2.5 を確かめる）。
- H2 の移行の置き場（`classpath:db/migration`）と接続の初期化文が無いこと（`null`）はこのテストでは確かめていない。
- 失敗時の ERROR ログ（設定名・対応する種類）は `InternalDbStartupFailureIT` が受け持つ。
