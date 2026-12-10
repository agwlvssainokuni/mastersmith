# PermissionApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/permission/PermissionApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`：Spring Boot をランダムポートで起動し、組み込み H2（メモリ）に実 HTTP で API を呼ぶ）
- 対象クラス: `cherry.mastersmith.permission.PermissionController`・`PermissionSaveService`・`PermissionTreeService`・`WorkRoleService`・`WorkRoleResolver`・`NavigationService`・`UserPermissions`
- 仕様メモ: ロールの権限の設定・作業ロール・自分の権限・業務のメニューの API（ROLE-040〜083）。権限の保存（ROLE-043）は範囲（scope：スキーマ、またはスキーマ＋表）と項目（entries）を受け、範囲外・重複の項目、列の項目への作成・削除の指定、NONE/READ/FULL 以外の主権限、範囲の列名は入力誤り（400 `VALIDATION_FAILED`。監査を残さない）。今の DSL に無い対象は `PERMISSION_TARGET_NOT_IN_DSL`（409）、無いロールは `ROLE_NOT_FOUND`（404）、変わらない保存は `ROLE_NO_CHANGE`（409）で、これらの業務の誤りは監査 `ROLE_PERMISSION_CHANGED` に失敗の理由を残す。成功は同じ監査に変更内容を残す。作業ロール（ROLE-050・060・061）は保存が無ければ持つロールのうち ID の最も小さいもの。切り替えは監査 `WORK_ROLE_SWITCHED`（割り当ての無いロールは `ROLE_NOT_ASSIGNED`（409）と失敗の監査、保存済みと同じロールなら何もしない）。業務のメニュー（ROLE-080〜083）は作業ロールで見える表だけを DSL のメニュー構成で返し、何も見えなければ `NOTHING_VISIBLE`、DSL 未適用なら `NOT_CONFIGURED`。今の DSL に無い設定を消す操作は ROLE-044（成功は `ROLE_PERMISSION_CHANGED` の監査）。各テストの前にサンプル DSL（`valid-sample.yaml`：スキーマ sales に dept_mst・emp_mst（表）、emp_view（ビュー））を適用し管理者でログイン、後で DSL を消す。補助：`ApiTestBase`（`call`・`json`・`fieldErrors`）、`TestDsl`、`TestUsers`、`AuthHttp`、テスト内の `assertProblem`（状態コードと code を両方確かめる）・`validation`（400 `VALIDATION_FAILED` を確かめて fieldErrors を返す）・`lastPermissionAudit`（ロールの最新の `ROLE_PERMISSION_CHANGED`）・`auditCount`。

## 1. マトリクス型PCL

### 1-1. 権限の保存と権限の木（管理者）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ サンプル DSL 適用中・管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 新しく作ったロールが宛先 | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |
| IN | IN-1.3 | └ 存在しないロール ID（99999999）が宛先 |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-1.4 | └ sales.dept_mst に READ・作成 true を保存済み |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-2 | **[権限の保存（PUT /api/admin/roles/{id}/permissions）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ 範囲 sales.dept_mst、項目 dept_mst の READ・作成 true を初めて保存 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.2 | └ 保存済みと同じ内容をもう一度保存 |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.3 | └ 範囲がスキーマ sales だけで、項目が表 dept_mst |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| IN | IN-2.4 | └ 列（kind）の項目に作成 true を指定 |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| IN | IN-2.5 | └ 主権限が小文字の "read" |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| IN | IN-2.6 | └ 同じ対象（dept_mst）の項目が2つ |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| IN | IN-2.7 | └ 範囲に columnName を指定 |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| IN | IN-2.8 | └ 範囲のスキーマ名が 129 文字 |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |
| IN | IN-2.9 | └ 項目に今の DSL に無い列（no_such）を含む |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| IN | IN-2.10 | └ 範囲 sales・項目 sales の READ（正しい形） |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-3 | **[権限の木の読み取り]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.1 | └ 表の一覧（tables?schema=sales） |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.2 | └ スキーマの一覧（Accept-Language なし） |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.3 | └ スキーマの一覧（Accept-Language: en-US） |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.4 | └ 表の一覧で schema が空 |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-3.5 | └ 表の一覧で DSL に無いスキーマ X |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-1 | **[状態コード]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ 204 を返す | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.2 | └ 400 を返す |   |   |   |   |   | ◯ |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |
| OU | OU-1.3 | └ 404 を返す |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-1.4 | └ 409 を返す |   | ◯ |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-2 | **[応答の code]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ `ROLE_NO_CHANGE` |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.2 | └ `VALIDATION_FAILED` |   |   |   |   |   | ◯ |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |
| OU | OU-2.3 | └ `PERMISSION_TARGET_NOT_IN_DSL` |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-2.4 | └ `ROLE_NOT_FOUND` |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-3 | **[入力誤り（fieldErrors）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ entries[0] INVALID_VALUE |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-3.2 | └ entries[0].create INVALID_VALUE |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-3.3 | └ entries[0].main INVALID_VALUE |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-3.4 | └ entries[1] INVALID_VALUE |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-3.5 | └ scope.columnName INVALID_VALUE |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-3.6 | └ scope.schemaName TOO_LONG |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |
| OU | OU-3.7 | └ schema REQUIRED |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-4 | **[監査 ROLE_PERMISSION_CHANGED]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.1 | └ SUCCESS の行の detail に changes と after の main READ を含む | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.2 | └ その SUCCESS の監査はロールにつき1行だけ（変わらない保存では増えない） |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.3 | └ ロールの最新の行の failure_reason が NO_CHANGE |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.4 | └ ロールの最新の行の failure_reason が PERMISSION_TARGET_NOT_IN_DSL |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-4.5 | └ ロールの行はこの1行だけ（前の入力誤りは監査を残さない） |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-4.6 | └ 宛先 99999999 の最新の行の failure_reason が ROLE_NOT_FOUND |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-5 | **[内部DB]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.1 | └ ロールの permission_settings が0行（失敗した保存は何も書かない） |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-6 | **[権限の木の内容]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-6.1 | └ 1件目 dept_mst：explicit が {main READ, create true, delete null}・inMenu true・inheritedFrom EXPLICIT |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-6.2 | └ 2件目の表（設定なし）：effective.main NONE |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-6.3 | └ 1件目のスキーマの displayName が「販売」 |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-6.4 | └ 1件目のスキーマの displayName が「Sales」 |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| OU | OU-6.5 | └ items が0件 |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |

### 1-2. 作業ロール・業務のメニュー・自分の権限（一般利用者）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ サンプル DSL 適用中 | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |
| IN | IN-1.2 | └ DSL 未適用（途中で DSL を消した後） |   |   |   |   |   |   |   |   | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ 一般利用者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |
| IN | IN-1.4 | └ 管理者で呼ぶ |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-2 | **[利用者のロール]** |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ ロールの割り当てなし | ◯ |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.2 | └ r1（スキーマ sales に READ）と r2（表 dept_mst に FULL）を割り当て |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |
| IN | IN-2.3 | └ 作業ロールの保存なし |   | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-2.4 | └ 作業ロール r2 を保存済み |   |   |   | ◯ | ◯ |   |   | ◯ |   |   |   |
| IN | IN-3 | **[操作]** |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.1 | └ GET /api/me/work-role | ◯ | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-3.2 | └ GET /api/me/navigation | ◯ | ◯ |   |   | ◯ |   |   |   | ◯ |   |   |
| IN | IN-3.3 | └ PUT /api/me/work-role で r2（本文に余分な userId 付き） |   |   | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-3.4 | └ PUT /api/me/work-role で保存済みと同じ r2 |   |   |   | ◯ |   |   |   |   |   |   |   |
| IN | IN-3.5 | └ PUT /api/me/work-role で割り当ての無いロール 99999999 |   |   |   |   |   | ◯ |   |   |   |   |   |
| IN | IN-3.6 | └ PUT /api/me/work-role で本文 {} |   |   |   |   |   |   | ◯ |   |   |   |   |
| IN | IN-3.7 | └ GET /api/me/permissions/columns?schema=sales&table=dept_mst |   |   |   |   |   |   |   | ◯ |   |   |   |
| IN | IN-3.8 | └ GET /api/me/permissions/schemas |   |   |   |   |   |   |   |   |   | ◯ |   |
| IN | IN-3.9 | └ GET /api/admin/roles/{r1}/permissions/schemas |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-1 | **[作業ロール]** |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ {"roles":[],"current":null} | ◯ |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.2 | └ current が r1（ID の小さい方） |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-1.3 | └ 204 を返す |   |   | ◯ | ◯ |   |   |   |   |   |   |   |
| OU | OU-1.4 | └ 利用者の最新の監査 WORK_ROLE_SWITCHED の detail が fromRoleId=r1 で始まり、target_user_id が自分 |   |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-1.5 | └ work_role_selections の自分の行が r2 |   |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-1.6 | └ 利用者の WORK_ROLE_SWITCHED の監査の数が増えない |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-1.7 | └ 409 と code `ROLE_NOT_ASSIGNED` |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-1.8 | └ 利用者の最新の監査 WORK_ROLE_SWITCHED の failure_reason が ROLE_NOT_ASSIGNED・target_role_id が 99999999 |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-1.9 | └ 400 `VALIDATION_FAILED`・fieldErrors roleId REQUIRED |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-2 | **[業務のメニュー]** |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ {"items":[],"emptyReason":"NOTHING_VISIBLE"} | ◯ |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.2 | └ emptyReason が null |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.3 | └ 1件目のグループ：id "0"・navigable false・icon folder |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.4 | └ 部署：id "0.0.0"・table {sales, dept_mst}・tableKind TABLE |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.5 | └ 2件目（emp_view）の tableKind VIEW |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.6 | └ グループ1件だけで、その下の組織の項目も1件だけ（dept_mst のみ） |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-2.7 | └ emptyReason NOT_CONFIGURED |   |   |   |   |   |   |   |   | ◯ |   |   |
| OU | OU-3 | **[自分の権限]** |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ workRole.roleId が r2 |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-3.2 | └ 1件目の列の effective.main FULL（表の FULL を受ける） |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-3.3 | └ items が0件 |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-4 | **[管理者の権限の木]** |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.1 | └ 409 と code `DSL_NOT_APPLIED` |   |   |   |   |   |   |   |   |   |   | ◯ |

### 1-3. 今の DSL に無い設定の消去（管理者）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C27 | C28 | C29 | C30 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |   |   |
| IN | IN-1.1 | └ サンプル DSL 適用中・管理者でログイン | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ ロールに DSL に無いスキーマ OLD の FULL を内部DB へ直接登録 | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ OLD の設定を消去済み |   |   |   | ◯ |
| IN | IN-2 | **[操作]** |   |   |   |   |
| IN | IN-2.1 | └ GET /api/admin/roles/{id}/permissions/schemas | ◯ |   |   |   |
| IN | IN-2.2 | └ POST …/permissions/clear で targets に DSL にあるスキーマ sales |   | ◯ |   |   |
| IN | IN-2.3 | └ POST …/permissions/clear で targets に OLD と設定の無い OLD2 |   |   | ◯ |   |
| IN | IN-2.4 | └ POST …/permissions/clear で targets に OLD |   |   |   | ◯ |
| OU | OU-1 | **[応答]** |   |   |   |   |
| OU | OU-1.1 | └ スキーマの一覧の末尾が OLD・inCurrentDsl false・effective.main NONE | ◯ |   |   |   |
| OU | OU-1.2 | └ 400 `VALIDATION_FAILED`・fieldErrors targets[0] INVALID_VALUE |   | ◯ |   |   |
| OU | OU-1.3 | └ 204 を返す |   |   | ◯ |   |
| OU | OU-1.4 | └ 409 と code `ROLE_NO_CHANGE` |   |   |   | ◯ |
| OU | OU-2 | **[内部DB・監査]** |   |   |   |   |
| OU | OU-2.1 | └ ロールの permission_settings が0行 |   |   | ◯ |   |
| OU | OU-2.2 | └ ロールの最新の ROLE_PERMISSION_CHANGED が SUCCESS・detail に changes と OLD を含む |   |   | ◯ |   |
| OU | OU-2.3 | └ ロールの最新の ROLE_PERMISSION_CHANGED の failure_reason が NO_CHANGE |   |   |   | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `savesAndReadsTree`（初回の保存＋末尾の監査の確認）— 権限を保存し 204、監査に変更内容
- C02: `savesAndReadsTree`（同じ内容の再保存＋監査）— 409 ROLE_NO_CHANGE、失敗の監査、成功の監査は1行のまま
- C03: `savesAndReadsTree`（表の一覧）— 明示値・メニュー掲載・継承の元、設定なしの表は NONE
- C04: `savesAndReadsTree`（スキーマの一覧・既定の言語）— 表示名が日本語
- C05: `savesAndReadsTree`（スキーマの一覧・en-US）— 表示名が英語
- C06: `savesAndReadsTree`（schema 空）— 400 必須の入力誤り
- C07: `savesAndReadsTree`（schema=X）— DSL に無いスキーマは空の一覧
- C08: `validatesSaveRequests`（1つ目）— 400 範囲外の項目
- C09: `validatesSaveRequests`（2つ目）— 400 列の項目に作成
- C10: `validatesSaveRequests`（3つ目）— 400 主権限の値が不正
- C11: `validatesSaveRequests`（4つ目）— 400 項目の重複
- C12: `validatesSaveRequests`（5つ目）— 400 範囲に列名
- C13: `validatesSaveRequests`（6つ目）— 400 スキーマ名が長すぎる
- C14: `validatesSaveRequests`（7つ目＋監査の数・内部DB）— 409 DSL に無い列、失敗の監査、入力誤りは監査なし、設定は書かれない
- C15: `validatesSaveRequests`（8つ目＋監査）— 404 存在しないロールと失敗の監査
- C16: `workRoleAndNavigation`（ロール無しの作業ロール・メニュー）— 空の作業ロールと NOTHING_VISIBLE
- C17: `workRoleAndNavigation`（2ロール割り当て後の作業ロール・メニュー）— 既定の作業ロールとメニューの形
- C18: `workRoleAndNavigation`（r2 への切り替え＋監査・保存）— 切り替えて監査に元のロール、保存が r2
- C19: `workRoleAndNavigation`（同じ r2 への2回目の切り替え）— 204、監査が増えない
- C20: `workRoleAndNavigation`（切り替え後のメニュー nav2）— r2 で見える dept_mst だけ
- C21: `workRoleAndNavigation`（割り当ての無いロールへの切り替え＋監査）— 409 ROLE_NOT_ASSIGNED と失敗の監査
- C22: `workRoleAndNavigation`（roleId なし）— 400 必須の入力誤り
- C23: `workRoleAndNavigation`（自分の列の権限）— 作業ロール r2 の実効 FULL
- C24: `workRoleAndNavigation`（DSL 消去後のメニュー）— NOT_CONFIGURED
- C25: `workRoleAndNavigation`（DSL 消去後の自分のスキーマ）— 空
- C26: `workRoleAndNavigation`（DSL 消去後の管理者の権限の木）— 409 DSL_NOT_APPLIED
- C27: `clearsSettingsNotInDsl`（スキーマの一覧）— DSL に無い設定の表し方
- C28: `clearsSettingsNotInDsl`（DSL にある対象の消去）— 400 入力誤り
- C29: `clearsSettingsNotInDsl`（OLD・OLD2 の消去＋内部DB・監査）— 204、行が消え、成功の監査
- C30: `clearsSettingsNotInDsl`（OLD の再消去＋監査）— 409 ROLE_NO_CHANGE と失敗の監査

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 4 ／ 列 30。各メソッドは前段の状態を引き継ぐ一連のシナリオだが、assert のまとまりごとに確かめていることが違うので列に分け、引き継ぐ状態は IN の「前提」行（保存済み・作業ロール保存済み・DSL 未適用・消去済み）で表した。30 列あるので表を3つに分けた。
- C01 の監査の確認はテスト末尾にあるが、初回の保存の結果なので C01 に入れた。`singleRow()` で SUCCESS の行が1行であることも確かめているので、C02（変わらない保存で成功の監査が増えない）の根拠にもした。
- C14 の監査の数（ロールの `ROLE_PERMISSION_CHANGED` が1行）と内部DB の0行は、C08〜C13 の入力誤りが監査も設定も残さないことの裏付けを兼ねる。
- 直した: 入力誤り・業務の誤りの HTTP ステータスと code を両方確かめるようにした（C02・C06・C08〜C15・C21・C22・C26・C28・C30）。
- 直した: C19（同じロールへの切り替え）で監査が増えないことを確かめるようにした。C18 で保存（`work_role_selections`）が r2 になったことと監査の target_user_id を確かめるようにした。
- 直した: 保存の業務の誤り（NO_CHANGE・PERMISSION_TARGET_NOT_IN_DSL・ROLE_NOT_FOUND）・消去の NO_CHANGE・作業ロールの ROLE_NOT_ASSIGNED の失敗の監査、消去（C29）の成功の監査と消去後の内部DB の行を確かめるようにした。
- C18 の本文の余分な `userId` は無視されて自分の作業ロールが切り替わると読めるが、他人（userId=1）の作業ロールが変わらないことは確かめていない。
- C19 で保存（`work_role_selections`）が変わらないことは直接は確かめていない（監査が増えないことだけ）。
- C29 で OLD2（設定の無い対象）を含めても 204 になるが、OLD2 だけを消そうとしたときの結果は確かめていない。
- 保存の入力誤りのうち、範囲の欠落・項目の欠落/空・表名や列名の規則違反・削除の指定（列）は確かめていない。
