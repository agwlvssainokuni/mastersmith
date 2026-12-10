# InternalDbSchemaChecks

- 対象: `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbSchemaChecks.java`（抽象クラス。具象は `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbSchemaIT.java` と `backend/src/test/java/cherry/mastersmith/internaldb/InternalDbSchemaPostgresIT.java`）
- 種別: 結合テスト（Spring Boot を起動し、移行を当てた空の内部DB のカタログ・JDBC メタデータを読み、巻き戻すトランザクションの中で制約の違反を起こす。H2 はメモリの DB、PostgreSQL は Testcontainers の空の DB `internal_schema_it`。PostgreSQL 版はタグ `internal-db-postgres`）
- 対象クラス: 内部DB の移行（`backend/src/main/resources/db/migration/V1__initial_schema.sql`・`backend/src/main/resources/db/migration-postgresql/V1__initial_schema.sql`）、`InternalDbConfig`、`DbFailures`（`common.persistence`）
- 仕様メモ: Hibernate の `validate` の代わりに、内部DB のスキーマを仕様（09-internal-db.md の 3 節）と照らす（IDB-002・IDB-004・IDB-027）。期待は 14 の表の列（名前・物理の順・型・NULL の可否・既定値・採番・生成列）、名前付きの制約 34 件、名前付きの索引（`ix_`）6 件、外部キー 11 件（H2 では一部に `ON DELETE RESTRICT`、IDB-023。PostgreSQL では削除の指定なし、IDB-025）、移行の版 1（`initial schema`）だけ。PostgreSQL では `BINARY(32)`・`BLOB` を `BYTEA` に読み替える（IDB-024）。違反の確かめは `failureOf`（巻き戻すトランザクションで準備をし、最後の文の失敗を返す。失敗しなければそこで落ちる）を使う。検査の違反は SQLState が `23513`（H2）か `23514`（PostgreSQL）で、違反の文に制約の名前がある（`assertCheckViolation`）。関係する受け入れ基準: AC-IDB-004-1・009-1・009-3・010-1・010-2・013-1・013-2・015-1〜3・019-1〜4・023-1・023-2・027-1。

## 1. マトリクス型PCL

### 1-1. カタログの照合

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[内部DB の種類]** | | | | | | | | | |
| IN | IN-1.1 | └ H2（`InternalDbSchemaIT`） | ◯ | ◯ | | ◯ | ◯ | ◯ | | ◯ | ◯ |
| IN | IN-1.2 | └ PostgreSQL（`InternalDbSchemaPostgresIT`） | ◯ | | ◯ | ◯ | ◯ | | ◯ | ◯ | ◯ |
| IN | IN-2 | **[読むもの（移行を当てた直後の空の DB）]** | | | | | | | | | |
| IN | IN-2.1 | └ JDBC メタデータの表の一覧（既定のスキーマの基本表） | ◯ | | | | | | | | |
| IN | IN-2.2 | └ JDBC メタデータの列（14 の表それぞれ） | | ◯ | ◯ | | | | | | |
| IN | IN-2.3 | └ 制約のカタログ（主キー・一意・外部キー・検査。Flyway の履歴の表を除く） | | | | ◯ | | | | | |
| IN | IN-2.4 | └ 索引のカタログ（`ix_` で始まるもの） | | | | | ◯ | | | | |
| IN | IN-2.5 | └ JDBC メタデータの外部キー（14 の表それぞれの参照先） | | | | | | ◯ | ◯ | | |
| IN | IN-2.6 | └ `flyway_schema_history` | | | | | | | | ◯ | |
| IN | IN-2.7 | └ `login_attempt_states` の `subject_id` が負の行 | | | | | | | | | ◯ |
| OU | OU-1 | **[表]** | | | | | | | | | |
| OU | OU-1.1 | └ 14 の表と `flyway_schema_history` だけが過不足なくある | ◯ | | | | | | | | |
| OU | OU-2 | **[列]** | | | | | | | | | |
| OU | OU-2.1 | └ 各表の列の名前・物理の順・型・NULL の可否・既定値・採番・生成列が仕様と一致 | | ◯ | ◯ | | | | | | |
| OU | OU-2.2 | └ `BINARY(32)`・`BLOB` の列が `BYTEA` で一致（IDB-024） | | | ◯ | | | | | | |
| OU | OU-3 | **[名前付きの制約]** | | | | | | | | | |
| OU | OU-3.1 | └ 名前付きの主キー・一意・外部キー・検査の制約が期待の 34 件と名前・種類・表まで過不足なく一致（名前の無い主キーは除く） | | | | ◯ | | | | | |
| OU | OU-3.2 | └ 主キーの数が表の数（14）と同じ | | | | ◯ | | | | | |
| OU | OU-4 | **[名前付きの索引]** | | | | | | | | | |
| OU | OU-4.1 | └ `ix_` の索引が期待の 6 件と名前・表まで過不足なく一致 | | | | | ◯ | | | | |
| OU | OU-5 | **[外部キー]** | | | | | | | | | |
| OU | OU-5.1 | └ 外部キーの名前の集合が期待の 11 件と一致 | | | | | | ◯ | ◯ | | |
| OU | OU-5.2 | └ 子の表・列から親の表・列への参照が一致 | | | | | | ◯ | ◯ | | |
| OU | OU-5.3 | └ `RESTRICT` を付けた外部キーの削除の規則が `RESTRICT`（IDB-023） | | | | | | ◯ | | | |
| OU | OU-5.4 | └ どの外部キーにも削除の指定（RESTRICT・CASCADE・SET NULL・SET DEFAULT）が無く、完全に一致（IDB-025） | | | | | | | ◯ | | |
| OU | OU-5.5 | └ `RESTRICT` を付けていない外部キーの削除の規則が、指定なしか `RESTRICT` のどちらか（CASCADE・SET NULL・SET DEFAULT でない） | | | | | | ◯ | | | |
| OU | OU-6 | **[移行の履歴]** | | | | | | | | | |
| OU | OU-6.1 | └ 成功した版付きの行が説明 `initial schema` の1件だけ | | | | | | | | ◯ | |
| OU | OU-6.2 | └ 版付きの行の版が `1` だけ（失敗の行も含めて） | | | | | | | | ◯ | |
| OU | OU-7 | **[ダミーの行]** | | | | | | | | | |
| OU | OU-7.1 | └ `subject_id` が -1〜-8 の 8 行（連続失敗 0・`locked_until` が NULL） | | | | | | | | | ◯ |

### 1-2. 制約の違反と既定値・生成列（巻き戻すトランザクションの中）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[内部DB の種類]** | | | | | | | | | | | | | | | | |
| IN | IN-1.1 | └ H2（`InternalDbSchemaIT`） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ PostgreSQL（`InternalDbSchemaPostgresIT`） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[users]** | | | | | | | | | | | | | | | | |
| IN | IN-2.1 | └ 必須の列だけを指定して利用者を1行足す | ◯ | ◯ | | | | | | | | | | | | | | |
| IN | IN-2.2 | └ 同じメールアドレスで2行目を足す | | ◯ | | | | | | | | | | | | | | |
| IN | IN-3 | **[login_attempt_states]** | | | | | | | | | | | | | | | | |
| IN | IN-3.1 | └ ダミーの行の連続失敗の回数を -1 に更新 | | | ◯ | | | | | | | | | | | | | |
| IN | IN-4 | **[DSL の表]** | | | | | | | | | | | | | | | | |
| IN | IN-4.1 | └ `dsl_previews` に枠 `2` の行を足す | | | | ◯ | | | | | | | | | | | | |
| IN | IN-4.2 | └ `dsl_previews` に出どころ `OTHER` の行を足す | | | | | ◯ | | | | | | | | | | | |
| IN | IN-4.3 | └ `dsl_applied_revisions` に出どころ `OTHER` の行を足す | | | | | | ◯ | | | | | | | | | | |
| IN | IN-5 | **[invitations]** | | | | | | | | | | | | | | | | |
| IN | IN-5.1 | └ 同じ宛先の終わった招待（`CANCELLED`）2行の後に、招待中（`PENDING`）を1行足す | | | | | | | ◯ | | ◯ | | | | | | | |
| IN | IN-5.2 | └ 招待中の行を `COMPLETED` に更新する | | | | | | | | ◯ | | | | | | | | |
| IN | IN-5.3 | └ 同じ宛先で招待中の2行目を足す | | | | | | | | | ◯ | | | | | | | |
| IN | IN-5.4 | └ 状態 `EXPIRED`（許されない値）の招待を足す | | | | | | | | | | ◯ | | | | | | |
| IN | IN-6 | **[permission_settings（ロールを1件作った上で）]** | | | | | | | | | | | | | | | | |
| IN | IN-6.1 | └ 表の行で、主の権限・作成の権限・削除の権限がどれも無い | | | | | | | | | | | ◯ | | | | | |
| IN | IN-6.2 | └ 表の名前が空なのに列の名前がある（主の権限 `READ`） | | | | | | | | | | | | ◯ | | | | |
| IN | IN-6.3 | └ 列の行に作成の権限を付ける | | | | | | | | | | | | | ◯ | | | |
| IN | IN-6.4 | └ 主の権限が許されない値（`WRITE`） | | | | | | | | | | | | | | ◯ | | |
| IN | IN-7 | **[参照の残る親の行の削除]** | | | | | | | | | | | | | | | | |
| IN | IN-7.1 | └ 所属（`group_members`）の残るグループを消す | | | | | | | | | | | | | | | ◯ | |
| IN | IN-7.2 | └ 利用者への割り当て（`user_role_assignments`）の残るロールを消す | | | | | | | | | | | | | | | | ◯ |
| OU | OU-1 | **[既定値]** | | | | | | | | | | | | | | | | |
| OU | OU-1.1 | └ `language` が `ja`・`theme` が `system`・`font_size` が `md`・`suspended` が false・`display_time_zone` が NULL | ◯ | | | | | | | | | | | | | | | |
| OU | OU-2 | **[一意の違反]** | | | | | | | | | | | | | | | | |
| OU | OU-2.1 | └ SQLState が `23505` | | ◯ | | | | | | | ◯ | | | | | | | |
| OU | OU-2.2 | └ `uk_users_email` の違反と判定される（`DbFailures.isUniqueViolationOf`） | | ◯ | | | | | | | | | | | | | | |
| OU | OU-2.3 | └ `uk_invitations_pending_email` の違反と判定される | | | | | | | | | ◯ | | | | | | | |
| OU | OU-3 | **[検査の違反（SQLState が 23513 か 23514、違反の文に制約の名前）]** | | | | | | | | | | | | | | | | |
| OU | OU-3.1 | └ `ck_login_attempt_states_failures` | | | ◯ | | | | | | | | | | | | | |
| OU | OU-3.2 | └ `ck_dsl_previews_slot` | | | | ◯ | | | | | | | | | | | | |
| OU | OU-3.3 | └ `ck_dsl_previews_source` | | | | | ◯ | | | | | | | | | | | |
| OU | OU-3.4 | └ `ck_dsl_applied_revisions_source` | | | | | | ◯ | | | | | | | | | | |
| OU | OU-3.5 | └ `ck_invitations_state` | | | | | | | | | | ◯ | | | | | | |
| OU | OU-3.6 | └ `ck_permission_settings_any` | | | | | | | | | | | ◯ | | | | | |
| OU | OU-3.7 | └ `ck_permission_settings_level` | | | | | | | | | | | | ◯ | | | | |
| OU | OU-3.8 | └ `ck_permission_settings_column_aux` | | | | | | | | | | | | | ◯ | | | |
| OU | OU-3.9 | └ `ck_permission_settings_main` | | | | | | | | | | | | | | ◯ | | |
| OU | OU-4 | **[招待中の宛先の生成列 `pending_email`]** | | | | | | | | | | | | | | | | |
| OU | OU-4.1 | └ 終わった招待が2行あっても、招待中を1行足せる（失敗しない） | | | | | | | ◯ | | | | | | | | | |
| OU | OU-4.2 | └ 招待中の行の生成列が宛先と同じ | | | | | | | ◯ | | | | | | | | | |
| OU | OU-4.3 | └ 終わった状態にすると生成列が NULL になる | | | | | | | | ◯ | | | | | | | | |
| OU | OU-5 | **[外部キーの違反]** | | | | | | | | | | | | | | | | |
| OU | OU-5.1 | └ SQLState が `23503` | | | | | | | | | | | | | | | ◯ | ◯ |
| OU | OU-5.2 | └ `fk_group_members_group` の違反と判定される（`DbFailures.isForeignKeyViolationOf`） | | | | | | | | | | | | | | | ◯ | |
| OU | OU-5.3 | └ `fk_user_role_assignments_role` の違反と判定される | | | | | | | | | | | | | | | | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `hasExactlyTheFourteenTables` — 14 の表と履歴の表だけがある（AC-IDB-027-1）
- C02: `columnsMatchTheSpecification（H2）` — 列が仕様と一致
- C03: `columnsMatchTheSpecification（PostgreSQL）` — 列が仕様と一致（`BYTEA` の読み替え）
- C04: `namedConstraintsMatch` — 名前付きの制約が過不足なく一致し、全表に主キー（AC-IDB-004-1）
- C05: `namedIndexesMatch` — 名前付きの索引が過不足なく一致（AC-IDB-004-1）
- C06: `foreignKeysMatch（H2）` — 外部キーの参照と `RESTRICT`（IDB-023）
- C07: `foreignKeysMatch（PostgreSQL）` — 外部キーの参照と削除の指定なし（IDB-025）
- C08: `flywayHistoryMatches` — 版 1 だけが入る（AC-IDB-027-1）
- C09: `dummyLoginAttemptRows` — ダミーの 8 行（AC-IDB-010-1）
- C10: `usersUniqueEmailAndDefaults（既定値）` — 利用者の行の既定値（AC-IDB-009-3）
- C11: `usersUniqueEmailAndDefaults（メールアドレスの重複）` — メールアドレスの一意（AC-IDB-009-1）
- C12: `loginAttemptFailuresCheck` — 連続失敗の回数は 0 以上（AC-IDB-010-2）
- C13: `dslPreviewChecks（枠 2）` — プレビューの枠は 1 だけ（AC-IDB-013-1）
- C14: `dslPreviewChecks（プレビューの出どころ OTHER）` — プレビューの出どころの検査（AC-IDB-013-2）
- C15: `dslPreviewChecks（適用の記録の出どころ OTHER）` — 適用の記録の出どころの検査
- C16: `invitationPendingEmailUniqueness（終わった招待2行＋招待中1行）` — 終わった招待は招待中を妨げない（AC-IDB-015-2）
- C17: `invitationPendingEmailUniqueness（招待中→COMPLETED）` — 生成列が NULL になる（AC-IDB-015-3）
- C18: `invitationPendingEmailUniqueness（招待中の重複）` — 招待中の宛先の一意（AC-IDB-015-1）
- C19: `invitationPendingEmailUniqueness（状態 EXPIRED）` — 招待の状態の検査
- C20: `permissionSettingChecks（権限がどれも無い）` — `ck_permission_settings_any`（AC-IDB-019）
- C21: `permissionSettingChecks（表なしで列あり）` — `ck_permission_settings_level`
- C22: `permissionSettingChecks（列の行に作成の権限）` — `ck_permission_settings_column_aux`
- C23: `permissionSettingChecks（主の権限 WRITE）` — `ck_permission_settings_main`
- C24: `foreignKeysRejectDeletingReferencedParents（グループ）` — 所属の残るグループは消せない（AC-IDB-023-1・2）
- C25: `foreignKeysRejectDeletingReferencedParents（ロール）` — 割り当ての残るロールは消せない（AC-IDB-023-1・2）

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 13（すべて `@Test`。抽象クラスに書かれ、`InternalDbSchemaIT`（H2）と `InternalDbSchemaPostgresIT`（PostgreSQL）の両方で流れる。具象クラスには `@Test` が無いため、PCL はこのファイル1本にまとめた）→ 列 25。列が 25 に達するので、カタログの照合（C01〜C09）と制約の違反（C10〜C25）の 2 表に分けた。行の採番は表ごとに独立。
- 内部DB の種類で確かめ方が変わるもの（`columnsMatchTheSpecification` の型の読み替え、`foreignKeysMatch` の削除の規則）は H2・PostgreSQL で列を分けた。それ以外は同じ確かめを両方で流すので、1 列で IN-1.1・IN-1.2 の両方に ◯ を付けた。
- 1つのメソッドに独立した違反の確かめが並ぶもの（`usersUniqueEmailAndDefaults`・`dslPreviewChecks`・`invitationPendingEmailUniqueness`・`permissionSettingChecks`・`foreignKeysRejectDeletingReferencedParents`）は確かめごとに列を分けた。C10 と C11、C16〜C18 は同じ準備（同じトランザクション）の中の連続した確かめで、C11 は C10 の行を、C17・C18 は C16 の行を前提にする。
- `foreignKeysMatch` の H2 の側は、もとは `RESTRICT` を付けていない外部キーを `startsWith` で比べていたため、削除の規則が CASCADE などのとき末尾に付く `UNEXPECTED_RULE` を見逃していた。指定なしか ` RESTRICT` 付きのどちらかに限る比べ方に直した（OU-5.5）。
- C17 は生成列を `query(String.class).optional()` が空であることで確かめる。行が無い場合も空になるので、「行はあり、値が NULL」を厳密には区別していない（直前に同じ宛先で行を足しているため、実質は NULL の確かめ）。
- 検査の制約のうち `ck_invitations_send_result` は名前の照合（C04）だけで、違反は起こしていない。一意の制約のうち `uk_refresh_tokens_token_hash`・`uk_dsl_previews_preview_id`・`uk_dsl_applied_revisions_revision_id`・`uk_invitations_token_hash`・`uk_groups_name_key`・`uk_roles_name_key` も同じく違反は確かめていない。
- 外部キーの違反は2件（C24・C25）だけ。`fk_group_role_assignments_*`・`fk_permission_settings_role`・`fk_work_role_selections_user` などの削除の拒否は確かめていない。
- 違反の確かめは、すべてトランザクションを巻き戻して後始末する（DB に行を残さないこと自体は確かめていない）。
