# RoleGroupApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/role/RoleGroupApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`：Spring Boot をランダムポートで起動し、組み込み H2（メモリ）に実 HTTP で API を呼ぶ）
- 対象クラス: `cherry.mastersmith.role.RoleAdminController`・`RoleService`・`GroupService`・`AssignmentService`・`NameRules`・`RoleAudit`
- 仕様メモ: ロール・グループ・割り当ての管理の API（ROLE-010〜052）。管理者だけが使え、一般利用者は 403、未認証は 401。名前（ROLE-004）は前後の White_Space を除いて扱い、空白・書式文字（ゼロ幅空白 U+200B など）だけなら REQUIRED、64 文字超は TOO_LONG、制御文字（改行など）は INVALID_CHARACTER。一意の判定は小文字化した鍵で行う（大文字小文字の違いは重複）。サーバーが決める項目（roleId・createdAt）は要求で指定しても無視する。変化の無い操作は `ROLE_NO_CHANGE`／`GROUP_NO_CHANGE`。割り当て・メンバーのあるグループ／ロールは削除できず件数を返す。操作の成否は監査（`audit_events`）に残る。各テストの前に管理者を作ってログインする。補助：`ApiTestBase`（`call`・`json`・`fieldErrors`）、`TestUsers`（`create`・`setSuspended`）、テスト内の `createRole`／`createGroup`（201 を確かめて ID を返す）・`lastAudit`（種別ごとの最新の監査の行）。

## 1. マトリクス型PCL

### 1-1. ロールの作成・変更・削除と名前の検証

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 作成済みのロール（名前 base）がある |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ ロールを削除済み |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.4 | └ 名前 Sales… のロールを作成済み |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[ロールの作成（POST /api/admin/roles）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 名前の前に半角空白・後ろに全角空白、roleId=999・createdAt=2000 年も指定 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 既存と同じ名前 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 65 文字の名前 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.4 | └ 全角空白だけの名前 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.5 | └ ゼロ幅空白（U+200B）だけの名前 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.6 | └ 改行を含む名前 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.7 | └ 途中にゼロ幅空白を含む名前 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.8 | └ 既存と大文字小文字だけ違う名前 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2.9 | └ JSON として壊れた本文 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[ロールの名前の変更（PUT /api/admin/roles/{id}）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 別の名前（base＋「部」） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 前後に空白を付けた今と同じ名前 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4 | **[ロールの取得（GET /api/admin/roles/{id}）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ ID 0（存在しない） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.2 | └ ID が数字でない（abc） |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-5 | **[ロールの削除（DELETE /api/admin/roles/{id}）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.1 | └ 割り当ての無いロール |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-5.2 | └ 削除済みのロール |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1 | **[作成の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 201 を返す | ◯ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.2 | └ roleId は指定した 999 でない・createdAt は指定した 2000 年でない | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ name は前後の空白を除いた値 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 最新の監査 ROLE_CREATED の detail が {"name": 除いた後の名前} | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ code `ROLE_NAME_DUPLICATE` |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1.6 | └ 最新の監査 ROLE_CREATED の failure_reason が ROLE_NAME_DUPLICATE |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[入力誤り（fieldErrors の name）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ TOO_LONG |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.2 | └ REQUIRED |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-2.3 | └ INVALID_CHARACTER |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3 | **[変更の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 204 を返す |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 最新の監査 ROLE_RENAMED の detail が {before, after} |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ code `ROLE_NO_CHANGE` |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[取得・要求の誤り]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 404 を返す |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ 400 を返す |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ code `MALFORMED_REQUEST` |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-5 | **[削除の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ 204 を返す |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-5.2 | └ 404 を返す |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-5.3 | └ 最新の監査 ROLE_DELETED：failure_reason ROLE_NOT_FOUND・detail null・target_role_id がそのロール |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |

### 1-2. グループのメンバーと一生（作成・変更・削除）

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 | C26 | C27 | C28 | C29 | C30 | C31 | C32 | C33 | C34 | C35 | C36 | C37 | C38 | C39 | C40 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 管理者でログインし、グループを作成済み | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 停止中の利用者と通常の利用者がメンバー |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ グループをロールに割り当て済み |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ グループを削除済み |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |
| IN | IN-2 | **[メンバーの追加（POST /api/admin/groups/{id}/members）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 停止中の利用者 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 通常の利用者 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 既にメンバーの利用者 |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 本文 {}（userId なし） |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 存在しない利用者（99999999） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 存在しないグループ（99999999）へ |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.7 | └ 削除済みのグループへ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3 | **[メンバーの除外（DELETE …/members/{userId}）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ メンバーの利用者 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 除外済み（メンバーでない）の利用者 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.3 | └ 存在しない利用者（99999999） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4 | **[グループの参照]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 詳細（GET /api/admin/groups/{id}） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.2 | └ 一覧 page=1 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.3 | └ 存在しないグループの詳細 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-4.4 | └ 存在しないグループのロール一覧 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-4.5 | └ グループ一覧 page=0 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-4.6 | └ ロール一覧 page=x |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-5 | **[グループの作成・変更]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.1 | └ 既存と同じ名前で作成 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.2 | └ 別の名前に変更 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.3 | └ 今と同じ名前に変更 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.4 | └ 空白だけの名前に変更 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.5 | └ 存在しないグループを変更 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-6 | **[割り当て・削除]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-6.1 | └ ロールからグループの割り当てを解除 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-6.2 | └ ロールに割り当てられたグループを削除 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-6.3 | └ 割り当て・メンバーの無いグループを削除 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-6.4 | └ 削除済みのグループを削除 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-1 | **[状態コード]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 204 を返す | ◯ | ◯ |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  | ◯ |  | ◯ | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 200 を返す |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 404 を返す |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 400 を返す |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-2 | **[業務の誤り（code）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `GROUP_NO_CHANGE` |  |  | ◯ |  |  |  |  |  | ◯ |  |  |  | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.2 | └ `USER_NOT_FOUND` |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `GROUP_NOT_FOUND` |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  | ◯ | ◯ |  |  |
| OU | OU-2.4 | └ `GROUP_NAME_DUPLICATE` |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.5 | └ `GROUP_IN_USE` と members=2・assignedRoles=1 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[入力誤り（fieldErrors）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ userId REQUIRED |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ name に関する誤りを含む |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[内容・監査]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 最新の監査 GROUP_MEMBER_ADDED の target_user_id が 99999999 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ members の1件目が停止中の利用者（suspended true）、2件目が通常の利用者 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ 最新の監査 GROUP_DELETED の result が SUCCESS |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |

### 1-3. ロールの割り当てと参照・管理者でない利用者

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C41 | C42 | C43 | C44 | C45 | C46 | C47 | C48 | C49 | C50 | C51 | C52 | C53 | C54 | C55 | C56 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-1.2 | └ ロールとグループ（メンバー u・v）を作成済み | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-1.3 | └ ロールに u を直接、グループを割り当て済み |  |  |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |
| IN | IN-1.4 | └ 管理者でない利用者でログイン |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| IN | IN-1.5 | └ トークンなし |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[割り当て（POST /api/admin/roles/{id}/assignments）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 利用者 u を直接 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 既に直接割り当てた u |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 本文 {} |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ userId と groupId の両方 |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[参照]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ ロールの割り当て一覧 |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 利用者 u のロール一覧 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 存在しない利用者のロール一覧 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ グループのロール一覧 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.5 | └ ロール一覧 page=000000001（先頭に 0 の並ぶ数） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-4 | **[削除・解除]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 割り当てのあるロールを削除 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-4.2 | └ 利用者 u の割り当てを解除 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-4.3 | └ 割り当ての無いグループ（99999999）の解除 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-4.4 | └ 存在しないロールのグループの解除 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-5 | **[管理の API の呼び出し]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.1 | └ GET /api/admin/roles |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  | ◯ |
| IN | IN-5.2 | └ POST /api/admin/groups |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1 | **[状態コード]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 204 を返す | ◯ |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ 403 を返す |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |
| OU | OU-1.3 | └ 401 を返す |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[業務の誤り（code）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `ROLE_NO_CHANGE` |  | ◯ |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.2 | └ `USER_NOT_FOUND` |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `ROLE_NOT_FOUND` |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3 | **[入力誤り（fieldErrors）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ userId REQUIRED |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ groupId INVALID_VALUE |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4 | **[内容]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ users が2件（直接の u とグループ経由の v） |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ users の1件目の sources が [DIRECT, GROUP（groupId・グループ名）] |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ groups の1件目がそのグループ |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.4 | └ 1件目の roleId がそのロール |  |  |  |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-4.5 | └ size が 20（ページの大きさ） |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-4.6 | └ 削除の応答に assignedUsers=1・assignedGroups=1 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `createsRenamesAndDeletesRoles`（作成）— 名前を整え、サーバーが決める項目は無視、監査
- C02: `createsRenamesAndDeletesRoles`（同名で作成）— 重複と失敗の監査
- C03: `createsRenamesAndDeletesRoles`（名前の変更）— 204 と監査
- C04: `createsRenamesAndDeletesRoles`（空白付きの同じ名前に変更）— 変化なし
- C05: `createsRenamesAndDeletesRoles`（GET roles/0）— 404
- C06: `createsRenamesAndDeletesRoles`（GET roles/abc）— 400
- C07: `createsRenamesAndDeletesRoles`（壊れた JSON）— MALFORMED_REQUEST
- C08: `createsRenamesAndDeletesRoles`（削除）— 204
- C09: `createsRenamesAndDeletesRoles`（再削除＋監査）— 404 と失敗の監査
- C10: `validatesNames`（cases[0]：65 文字）— TOO_LONG
- C11: `validatesNames`（cases[1]：全角空白）— REQUIRED
- C12: `validatesNames`（cases[2]：ゼロ幅空白）— REQUIRED
- C13: `validatesNames`（cases[3]：改行）— INVALID_CHARACTER
- C14: `validatesNames`（途中にゼロ幅空白）— 作成できる
- C15: `validatesNames`（大文字小文字違い）— 重複
- C16: `groupsMembersAndDeletion`（停止中の利用者を追加）— 204
- C17: `groupsMembersAndDeletion`（別の利用者を追加）— 204
- C18: `groupsMembersAndDeletion`（同じ利用者を再追加）— GROUP_NO_CHANGE
- C19: `groupsMembersAndDeletion`（userId なし）— REQUIRED
- C20: `groupsMembersAndDeletion`（存在しない利用者＋監査）— USER_NOT_FOUND
- C21: `groupsMembersAndDeletion`（存在しないグループ）— GROUP_NOT_FOUND
- C22: `groupsMembersAndDeletion`（グループの詳細）— メンバーの並びと停止中の表示
- C23: `groupsMembersAndDeletion`（ロールに割り当て後のグループの削除）— GROUP_IN_USE と件数
- C24: `groupsMembersAndDeletion`（メンバーでない利用者の除外）— GROUP_NO_CHANGE
- C25: `groupLifecycle`（一覧 page=1）— 200
- C26: `groupLifecycle`（同名で作成）— GROUP_NAME_DUPLICATE
- C27: `groupLifecycle`（名前の変更）— 204
- C28: `groupLifecycle`（同じ名前に変更）— GROUP_NO_CHANGE
- C29: `groupLifecycle`（空白の名前）— name の入力誤り
- C30: `groupLifecycle`（存在しないグループの変更）— GROUP_NOT_FOUND
- C31: `groupLifecycle`（存在しないグループの詳細）— 404
- C32: `groupLifecycle`（存在しないグループのロール一覧）— 404
- C33: `groupLifecycle`（メンバーの除外）— 204
- C34: `groupLifecycle`（再除外）— GROUP_NO_CHANGE
- C35: `groupLifecycle`（グループの割り当て解除）— 204
- C36: `groupLifecycle`（グループの削除＋監査）— 204 と成功の監査
- C37: `groupLifecycle`（再削除）— GROUP_NOT_FOUND
- C38: `groupLifecycle`（削除済みグループへのメンバー追加）— GROUP_NOT_FOUND
- C39: `groupLifecycle`（groups?page=0）— 400
- C40: `groupLifecycle`（roles?page=x）— 400
- C41: `assignmentsAndSources`（利用者の直接割り当て）— 204
- C42: `assignmentsAndSources`（再割り当て）— ROLE_NO_CHANGE
- C43: `assignmentsAndSources`（本文 {}）— userId REQUIRED
- C44: `assignmentsAndSources`（userId と groupId の両方）— groupId INVALID_VALUE
- C45: `assignmentsAndSources`（割り当て一覧）— 割り当ての出どころ
- C46: `assignmentsAndSources`（利用者のロール一覧）— そのロール
- C47: `assignmentsAndSources`（存在しない利用者のロール一覧）— USER_NOT_FOUND
- C48: `assignmentsAndSources`（グループのロール一覧）— そのロール
- C49: `assignmentsAndSources`（ロール一覧 page=000000001）— size 20
- C50: `assignmentsAndSources`（割り当てのあるロールの削除）— 割り当ての件数
- C51: `assignmentsAndSources`（利用者の割り当て解除）— 204
- C52: `assignmentsAndSources`（割り当ての無いグループの解除）— ROLE_NO_CHANGE
- C53: `assignmentsAndSources`（存在しないロールの解除）— ROLE_NOT_FOUND
- C54: `nonAdminCannotUseRoleApis`（一般利用者の GET roles）— 403
- C55: `nonAdminCannotUseRoleApis`（一般利用者の POST groups）— 403
- C56: `nonAdminCannotUseRoleApis`（トークンなし）— 401

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 6 ／ 列 56。各メソッドは状態を引き継ぐ一連のシナリオだが、assert ごとに確かめる組み合わせが違うので列に分け、引き継ぐ状態は IN の「前提」行で表した。56 列あるので、ロール（C01〜C15）・グループ（C16〜C40）・割り当てと権限なし（C41〜C56）の3つの表に分けた。
- `validatesNames` の `cases` の繰り返しは要素ごとに列に分けた（C10〜C13）。
- テストの手順のうち結果を確かめていない呼び出し（`groupLifecycle` のメンバー追加・グループの割り当て、`assignmentsAndSources` のメンバー追加・グループの割り当て）は列にせず、前提として扱った。`createRole`／`createGroup` の中の 201 の確認も前提の準備とみなし列にしていない。
- C14 は 201 だけを確かめ、保存された名前（ゼロ幅空白を残すか）は確かめていない。
- C50（割り当てのあるロールの削除）は件数だけを確かめ、code を確かめていない [要確認: 本体は `ROLE_IN_USE` を返すと読めるが、テストで裏付けが無い]。C23・C50 とも HTTP ステータスは確かめていない。C50 の assignedUsers=1 はグループ経由の v を数えない（直接の割り当てだけ）と読める。
- C29 は fieldErrors に "name" を含むことだけで、reason（REQUIRED）までは確かめていない。
- 業務の誤り（code）を返す列の多くは HTTP ステータスを確かめていない。監査を確かめているのは C01〜C03・C09・C20・C36 のみで、他の操作（グループの作成・変更、割り当て、解除など）の監査は確かめていない。
- グループの名前の検証（TOO_LONG・INVALID_CHARACTER）、グループの作成の成功時の応答の中身は確かめていない（ロールの名前と同じ規則と思われるが、このテストでは未確認）。
