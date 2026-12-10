# RoleGroupApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/role/RoleGroupApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`：Spring Boot をランダムポートで起動し、組み込み H2（メモリ）に実 HTTP で API を呼ぶ）
- 対象クラス: `cherry.mastersmith.role.RoleAdminController`・`RoleService`・`GroupService`・`AssignmentService`・`NameRules`・`RoleAudit`
- 仕様メモ: ロール・グループ・割り当ての管理の API（ROLE-010〜052）。管理者だけが使え、一般利用者は 403（`ACCESS_DENIED`）、未認証は 401（`AUTHENTICATION_REQUIRED`）。名前（ROLE-004）は前後の White_Space を除いて扱い、空白・書式文字（ゼロ幅空白 U+200B など）だけなら REQUIRED、64 文字超は TOO_LONG、制御文字（改行など）は INVALID_CHARACTER。一意の判定は小文字化した鍵で行う（大文字小文字の違いは重複）。サーバーが決める項目（roleId・createdAt）は要求で指定しても無視する。変化の無い操作は `ROLE_NO_CHANGE`／`GROUP_NO_CHANGE`（409）。割り当て・メンバーのあるグループ／ロールは削除できず（`GROUP_IN_USE`／`ROLE_IN_USE`、409）件数を返す。操作の成否は監査（`audit_events`）に残る（失敗は failure_reason に理由）。各テストの前に管理者を作ってログインする。補助：`ApiTestBase`（`call`・`json`・`fieldErrors`）、`TestUsers`（`create`・`setSuspended`）、テスト内の `createRole`／`createGroup`（201 を確かめて ID を返す）・`assertProblem`（状態コードと code を両方確かめる）・`lastAudit`（種別ごとの最新の監査の行）・`lastOutcome`（最新の監査の行の、成功なら SUCCESS・失敗なら理由）。

## 1. マトリクス型PCL

### 1-1. ロールの作成・変更・削除と名前の検証

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ 管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 作成済みのロール（名前 base）がある |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |   |   |   |   |
| IN | IN-1.3 | └ ロールを削除済み |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| IN | IN-1.4 | └ 名前 Sales… のロールを作成済み |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-2 | **[ロールの作成（POST /api/admin/roles）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ 名前の前に半角空白・後ろに全角空白、roleId=999・createdAt=2000 年も指定 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.2 | └ 既存と同じ名前 |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.3 | └ 65 文字の名前 |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| IN | IN-2.4 | └ 全角空白だけの名前 |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| IN | IN-2.5 | └ ゼロ幅空白（U+200B）だけの名前 |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| IN | IN-2.6 | └ 改行を含む名前 |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |
| IN | IN-2.7 | └ 途中にゼロ幅空白を含む名前 |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| IN | IN-2.8 | └ 既存と大文字小文字だけ違う名前 |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-2.9 | └ JSON として壊れた本文 |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-3 | **[ロールの名前の変更（PUT /api/admin/roles/{id}）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.1 | └ 別の名前（base＋「部」） |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.2 | └ 前後に空白を付けた今と同じ名前 |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4 | **[ロールの取得（GET /api/admin/roles/{id}）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4.1 | └ ID 0（存在しない） |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4.2 | └ ID が数字でない（abc） |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-5 | **[ロールの削除（DELETE /api/admin/roles/{id}）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.1 | └ 割り当ての無いロール |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| IN | IN-5.2 | └ 削除済みのロール |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-1 | **[状態コード]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ 201 を返す | ◯ |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-1.2 | └ 204 を返す |   |   | ◯ |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-1.3 | └ 400 を返す |   |   |   |   |   | ◯ | ◯ |   |   | ◯ | ◯ | ◯ | ◯ |   |   |
| OU | OU-1.4 | └ 404 を返す |   |   |   |   | ◯ |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-1.5 | └ 409 を返す |   | ◯ |   | ◯ |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-2 | **[応答の code]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ `ROLE_NAME_DUPLICATE` |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-2.2 | └ `ROLE_NO_CHANGE` |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.3 | └ `ROLE_NOT_FOUND` |   |   |   |   | ◯ |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-2.4 | └ `VALIDATION_FAILED` |   |   |   |   |   | ◯ |   |   |   | ◯ | ◯ | ◯ | ◯ |   |   |
| OU | OU-2.5 | └ `MALFORMED_REQUEST` |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-3 | **[入力誤り（fieldErrors の name）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ TOO_LONG |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-3.2 | └ REQUIRED |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ |   |   |   |
| OU | OU-3.3 | └ INVALID_CHARACTER |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |
| OU | OU-4 | **[作成の応答の中身]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.1 | └ roleId は指定した 999 でない・createdAt は指定した 2000 年でない | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.2 | └ name は前後の空白を除いた値 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5 | **[監査（最新の行）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.1 | └ ROLE_CREATED の detail が {"name": 除いた後の名前} | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.2 | └ ROLE_CREATED の failure_reason が ROLE_NAME_DUPLICATE |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.3 | └ ROLE_RENAMED の detail が {before, after} |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.4 | └ ROLE_RENAMED の failure_reason が NO_CHANGE |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.5 | └ ROLE_DELETED が SUCCESS・target_role_id がそのロール・detail が {"name": 変更後の名前} |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-5.6 | └ ROLE_DELETED：failure_reason ROLE_NOT_FOUND・detail null・target_role_id がそのロール |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |

### 1-2. グループのメンバーと一生（作成・変更・削除）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 | C36 | C37 | C38 | C39 | C40 | C41 | C42 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ 管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ グループを作成済み | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   | ◯ | ◯ |
| IN | IN-1.3 | └ 停止中の利用者と通常の利用者がメンバー |   |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.4 | └ グループをロールに割り当て済み |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.5 | └ グループを削除済み |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ |   |   |
| IN | IN-2 | **[メンバーの追加（POST /api/admin/groups/{id}/members）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ 停止中の利用者 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.2 | └ 通常の利用者 |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.3 | └ 既にメンバーの利用者 |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.4 | └ 本文 {}（userId なし） |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.5 | └ 存在しない利用者（99999999） |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.6 | └ 存在しないグループ（99999999）へ |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.7 | └ 削除済みのグループへ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |
| IN | IN-3 | **[メンバーの除外（DELETE …/members/{userId}）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.1 | └ メンバーの利用者 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| IN | IN-3.2 | └ 除外済み（メンバーでない）の利用者 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| IN | IN-3.3 | └ 存在しない利用者（99999999） |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4 | **[グループの参照]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4.1 | └ 詳細（GET /api/admin/groups/{id}） |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4.2 | └ 一覧 page=1 |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4.3 | └ 存在しないグループの詳細 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-4.4 | └ 存在しないグループのロール一覧 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-4.5 | └ グループ一覧 page=0 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| IN | IN-4.6 | └ ロール一覧 page=x |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-5 | **[グループの作成・変更]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.1 | └ 新しい名前で作成 |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.2 | └ 既存と同じ名前で作成 |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.3 | └ 別の名前に変更 |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.4 | └ 今と同じ名前に変更 |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.5 | └ 空白だけの名前に変更 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.6 | └ 存在しないグループを変更 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| IN | IN-6 | **[割り当て・削除]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-6.1 | └ ロールにグループを割り当て |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-6.2 | └ ロールからグループの割り当てを解除 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| IN | IN-6.3 | └ ロールに割り当てられたグループを削除 |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-6.4 | └ 割り当て・メンバーの無いグループを削除 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| IN | IN-6.5 | └ 削除済みのグループを削除 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-1 | **[状態コード]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ 201 を返す |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.2 | └ 204 を返す | ◯ | ◯ |   |   |   |   |   | ◯ |   |   |   |   |   | ◯ |   |   |   |   |   | ◯ |   | ◯ | ◯ |   |   |   |   |
| OU | OU-1.3 | └ 200 を返す |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.4 | └ 400 を返す |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   | ◯ | ◯ |
| OU | OU-1.5 | └ 404 を返す |   |   |   |   | ◯ | ◯ |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ | ◯ |   |   |   |   | ◯ | ◯ |   |   |
| OU | OU-1.6 | └ 409 を返す |   |   | ◯ |   |   |   |   |   | ◯ | ◯ |   |   | ◯ |   | ◯ |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-2 | **[応答の code]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ `GROUP_NO_CHANGE` |   |   | ◯ |   |   |   |   |   |   | ◯ |   |   |   |   | ◯ |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-2.2 | └ `USER_NOT_FOUND` |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.3 | └ `GROUP_NOT_FOUND` |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ | ◯ |   |   |   |   | ◯ | ◯ |   |   |
| OU | OU-2.4 | └ `GROUP_NAME_DUPLICATE` |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.5 | └ `GROUP_IN_USE` と members=2・assignedRoles=1 |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.6 | └ `VALIDATION_FAILED` |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   | ◯ | ◯ |
| OU | OU-3 | **[入力誤り（fieldErrors）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ userId REQUIRED |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.2 | └ name REQUIRED |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4 | **[内容]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.1 | └ members の1件目が停止中の利用者（suspended true）、2件目が通常の利用者 |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5 | **[監査（最新の行）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.1 | └ GROUP_CREATED が SUCCESS・target_group_id がそのグループ・detail が {"name"} |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.2 | └ GROUP_CREATED の failure_reason が GROUP_NAME_DUPLICATE |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.3 | └ GROUP_RENAMED が SUCCESS・detail が {before, after} |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.4 | └ GROUP_RENAMED の failure_reason が NO_CHANGE |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.5 | └ GROUP_RENAMED の failure_reason が GROUP_NOT_FOUND |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.6 | └ GROUP_MEMBER_ADDED が SUCCESS・target_group_id・target_user_id がそのグループ・利用者 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.7 | └ GROUP_MEMBER_ADDED の failure_reason が NO_CHANGE |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.8 | └ GROUP_MEMBER_ADDED の failure_reason が USER_NOT_FOUND・target_user_id が 99999999 |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.9 | └ GROUP_MEMBER_ADDED の failure_reason が GROUP_NOT_FOUND |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.10 | └ GROUP_MEMBER_REMOVED が SUCCESS・target_group_id・target_user_id がそのグループ・利用者 |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-5.11 | └ GROUP_MEMBER_REMOVED の failure_reason が NO_CHANGE |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.12 | └ ROLE_ASSIGNED が SUCCESS・target_role_id・target_group_id がそのロール・グループ |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.13 | └ ROLE_UNASSIGNED が SUCCESS・target_role_id・target_group_id がそのロール・グループ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-5.14 | └ GROUP_DELETED の result が SUCCESS |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-5.15 | └ GROUP_DELETED の failure_reason が GROUP_IN_USE |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.16 | └ GROUP_DELETED の failure_reason が GROUP_NOT_FOUND |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |

### 1-3. ロールの割り当てと参照・管理者でない利用者

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C43 | C44 | C45 | C46 | C47 | C48 | C49 | C50 | C51 | C52 | C53 | C54 | C55 | C56 | C57 | C58 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ 管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |
| IN | IN-1.2 | └ ロールとグループ（メンバー u・v）を作成済み | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |
| IN | IN-1.3 | └ ロールに u を直接、グループを割り当て済み |   |   |   |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |   |   |   |   |
| IN | IN-1.4 | └ 管理者でない利用者でログイン |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ |   |
| IN | IN-1.5 | └ トークンなし |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-2 | **[割り当て（POST /api/admin/roles/{id}/assignments）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ 利用者 u を直接 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.2 | └ 既に直接割り当てた u |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.3 | └ 本文 {} |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.4 | └ userId と groupId の両方 |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3 | **[参照]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.1 | └ ロールの割り当て一覧 |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.2 | └ 利用者 u のロール一覧 |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.3 | └ 存在しない利用者のロール一覧 |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-3.4 | └ グループのロール一覧 |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-3.5 | └ ロール一覧 page=000000001（先頭に 0 の並ぶ数） |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| IN | IN-4 | **[削除・解除]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-4.1 | └ 割り当てのあるロールを削除 |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| IN | IN-4.2 | └ 利用者 u の割り当てを解除 |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| IN | IN-4.3 | └ 割り当ての無いグループ（99999999）の解除 |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| IN | IN-4.4 | └ 存在しないロールのグループの解除 |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| IN | IN-5 | **[管理の API の呼び出し]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-5.1 | └ GET /api/admin/roles |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   | ◯ |
| IN | IN-5.2 | └ POST /api/admin/groups |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-1 | **[状態コード]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ 204 を返す | ◯ |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-1.2 | └ 400 を返す |   |   | ◯ | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.3 | └ 403 を返す |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ |   |
| OU | OU-1.4 | └ 401 を返す |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-1.5 | └ 404 を返す |   |   |   |   |   |   | ◯ |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-1.6 | └ 409 を返す |   | ◯ |   |   |   |   |   |   |   | ◯ |   | ◯ |   |   |   |   |
| OU | OU-2 | **[応答の code]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ `ROLE_NO_CHANGE` |   | ◯ |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-2.2 | └ `USER_NOT_FOUND` |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.3 | └ `ROLE_NOT_FOUND` |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-2.4 | └ `ROLE_IN_USE` と assignedUsers=1・assignedGroups=1 |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-2.5 | └ `VALIDATION_FAILED` |   |   | ◯ | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.6 | └ `ACCESS_DENIED` |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ |   |
| OU | OU-2.7 | └ `AUTHENTICATION_REQUIRED` |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-3 | **[入力誤り（fieldErrors）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ userId REQUIRED |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.2 | └ groupId INVALID_VALUE |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4 | **[内容]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.1 | └ users が2件（直接の u とグループ経由の v） |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.2 | └ users の1件目の sources が [DIRECT, GROUP（groupId・グループ名）] |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.3 | └ groups の1件目がそのグループ |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.4 | └ 1件目の roleId がそのロール |   |   |   |   |   | ◯ |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-4.5 | └ size が 20（ページの大きさ） |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-5 | **[監査（最新の行）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.1 | └ ROLE_ASSIGNED が SUCCESS・target_role_id・target_user_id がそのロール・u | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.2 | └ ROLE_ASSIGNED の failure_reason が NO_CHANGE |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.3 | └ ROLE_DELETED の failure_reason が ROLE_IN_USE |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-5.4 | └ ROLE_UNASSIGNED が SUCCESS・target_role_id・target_user_id がそのロール・u |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-5.5 | └ ROLE_UNASSIGNED の failure_reason が NO_CHANGE |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `createsRenamesAndDeletesRoles`（作成）— 名前を整え、サーバーが決める項目は無視、監査
- C02: `createsRenamesAndDeletesRoles`（同名で作成）— 409 の重複と失敗の監査
- C03: `createsRenamesAndDeletesRoles`（名前の変更）— 204 と監査
- C04: `createsRenamesAndDeletesRoles`（空白付きの同じ名前に変更）— 409 の変化なしと失敗の監査
- C05: `createsRenamesAndDeletesRoles`（GET roles/0）— 404 ROLE_NOT_FOUND
- C06: `createsRenamesAndDeletesRoles`（GET roles/abc）— 400 VALIDATION_FAILED
- C07: `createsRenamesAndDeletesRoles`（壊れた JSON）— 400 MALFORMED_REQUEST
- C08: `createsRenamesAndDeletesRoles`（削除＋監査）— 204 と成功の監査
- C09: `createsRenamesAndDeletesRoles`（再削除＋監査）— 404 ROLE_NOT_FOUND と失敗の監査
- C10: `validatesNames`（cases[0]：65 文字）— 400 TOO_LONG
- C11: `validatesNames`（cases[1]：全角空白）— 400 REQUIRED
- C12: `validatesNames`（cases[2]：ゼロ幅空白）— 400 REQUIRED
- C13: `validatesNames`（cases[3]：改行）— 400 INVALID_CHARACTER
- C14: `validatesNames`（途中にゼロ幅空白）— 作成できる
- C15: `validatesNames`（大文字小文字違い）— 409 の重複
- C16: `groupsMembersAndDeletion`（停止中の利用者を追加＋監査）— 204 と成功の監査
- C17: `groupsMembersAndDeletion`（別の利用者を追加）— 204
- C18: `groupsMembersAndDeletion`（同じ利用者を再追加）— 409 GROUP_NO_CHANGE と失敗の監査
- C19: `groupsMembersAndDeletion`（userId なし）— 400 REQUIRED
- C20: `groupsMembersAndDeletion`（存在しない利用者＋監査）— 404 USER_NOT_FOUND と失敗の監査
- C21: `groupsMembersAndDeletion`（存在しないグループ＋監査）— 404 GROUP_NOT_FOUND と失敗の監査
- C22: `groupsMembersAndDeletion`（グループの詳細）— メンバーの並びと停止中の表示
- C23: `groupsMembersAndDeletion`（ロールにグループを割り当て＋監査）— 204 と成功の監査
- C24: `groupsMembersAndDeletion`（ロールに割り当て後のグループの削除＋監査）— 409 GROUP_IN_USE と件数・失敗の監査
- C25: `groupsMembersAndDeletion`（メンバーでない利用者の除外＋監査）— 409 GROUP_NO_CHANGE と失敗の監査
- C26: `groupLifecycle`（作成＋監査）— 201 と成功の監査
- C27: `groupLifecycle`（一覧 page=1）— 200
- C28: `groupLifecycle`（同名で作成＋監査）— 409 GROUP_NAME_DUPLICATE と失敗の監査
- C29: `groupLifecycle`（名前の変更＋監査）— 204 と成功の監査
- C30: `groupLifecycle`（同じ名前に変更＋監査）— 409 GROUP_NO_CHANGE と失敗の監査
- C31: `groupLifecycle`（空白の名前）— 400 name REQUIRED
- C32: `groupLifecycle`（存在しないグループの変更＋監査）— 404 GROUP_NOT_FOUND と失敗の監査
- C33: `groupLifecycle`（存在しないグループの詳細）— 404 GROUP_NOT_FOUND
- C34: `groupLifecycle`（存在しないグループのロール一覧）— 404 GROUP_NOT_FOUND
- C35: `groupLifecycle`（メンバーの除外＋監査）— 204 と成功の監査
- C36: `groupLifecycle`（再除外）— 409 GROUP_NO_CHANGE
- C37: `groupLifecycle`（グループの割り当て解除＋監査）— 204 と成功の監査
- C38: `groupLifecycle`（グループの削除＋監査）— 204 と成功の監査
- C39: `groupLifecycle`（再削除＋監査）— 404 GROUP_NOT_FOUND と失敗の監査
- C40: `groupLifecycle`（削除済みグループへのメンバー追加）— 404 GROUP_NOT_FOUND
- C41: `groupLifecycle`（groups?page=0）— 400 VALIDATION_FAILED
- C42: `groupLifecycle`（roles?page=x）— 400 VALIDATION_FAILED
- C43: `assignmentsAndSources`（利用者の直接割り当て＋監査）— 204 と成功の監査
- C44: `assignmentsAndSources`（再割り当て＋監査）— 409 ROLE_NO_CHANGE と失敗の監査
- C45: `assignmentsAndSources`（本文 {}）— 400 userId REQUIRED
- C46: `assignmentsAndSources`（userId と groupId の両方）— 400 groupId INVALID_VALUE
- C47: `assignmentsAndSources`（割り当て一覧）— 割り当ての出どころ
- C48: `assignmentsAndSources`（利用者のロール一覧）— そのロール
- C49: `assignmentsAndSources`（存在しない利用者のロール一覧）— 404 USER_NOT_FOUND
- C50: `assignmentsAndSources`（グループのロール一覧）— そのロール
- C51: `assignmentsAndSources`（ロール一覧 page=000000001）— size 20
- C52: `assignmentsAndSources`（割り当てのあるロールの削除＋監査）— 409 ROLE_IN_USE と件数・失敗の監査
- C53: `assignmentsAndSources`（利用者の割り当て解除＋監査）— 204 と成功の監査
- C54: `assignmentsAndSources`（割り当ての無いグループの解除＋監査）— 409 ROLE_NO_CHANGE と失敗の監査
- C55: `assignmentsAndSources`（存在しないロールの解除）— 404 ROLE_NOT_FOUND
- C56: `nonAdminCannotUseRoleApis`（一般利用者の GET roles）— 403 ACCESS_DENIED
- C57: `nonAdminCannotUseRoleApis`（一般利用者の POST groups）— 403 ACCESS_DENIED
- C58: `nonAdminCannotUseRoleApis`（トークンなし）— 401 AUTHENTICATION_REQUIRED

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 6 ／ 列 58。各メソッドは状態を引き継ぐ一連のシナリオだが、assert ごとに確かめる組み合わせが違うので列に分け、引き継ぐ状態は IN の「前提」行で表した。58 列あるので、ロール（C01〜C15）・グループ（C16〜C42）・割り当てと権限なし（C43〜C58）の3つの表に分けた。
- `validatesNames` の `cases` の繰り返しは要素ごとに列に分けた（C10〜C13）。
- テストの手順のうち結果を確かめていない呼び出し（`groupLifecycle` のメンバー追加・グループの割り当て、`assignmentsAndSources` のメンバー追加・グループの割り当て）は列にせず、前提として扱った。`createRole` の中の 201 の確認も前提の準備とみなし列にしていない。`groupLifecycle` の始めの `createGroup` は、作成の成功の監査を確かめるようになったので列（C26）にした。
- 直した: 誤りの応答で状態コードか code の片方しか見ていなかった列は、テスト内の `assertProblem` で両方を確かめるようにした（C02・C04〜C07・C09〜C13・C15・C18〜C21・C24・C25・C28・C30〜C34・C36・C39〜C42・C44〜C46・C49・C52・C54〜C58）。
- 直した: C52（割り当てのあるロールの削除）の code `ROLE_IN_USE`（本体の `RoleService.delete` から明らか）と 409 を確かめるようにした。C52 の assignedUsers=1 はグループ経由の v を数えない（直接の割り当てだけ）と読める。
- 直した: C31（空白の名前）は reason（REQUIRED）まで確かめるようにした。
- 直した: グループの作成・変更・削除、メンバーの追加・除外、ロールの割り当て・解除の成功と失敗の監査を確かめるようにした（OU-5 の各行）。
- C14 は 201 だけを確かめ、保存された名前（ゼロ幅空白を残すか）は確かめていない。
- 監査の確かめは結果（SUCCESS／理由）と対象の ID・detail の一部で、`actor_user_id` は確かめていない。グループの割り当ての失敗（GROUP_NOT_FOUND）・解除の失敗のうちグループが無い場合の監査はこのテストでは確かめていない。
- グループの名前の検証（TOO_LONG・INVALID_CHARACTER）、グループの作成の成功時の応答の中身は確かめていない（ロールの名前と同じ規則と思われるが、このテストでは未確認）。
