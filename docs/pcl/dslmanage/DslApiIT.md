# DslApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/dslmanage/DslApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest` で Spring Boot を組み込みの H2 と実際の HTTP の待ち受けで起こし、DSL 管理の API を呼ぶ）
- 対象クラス: `DslController`・`DslManageService`（ほかに `DslStartupLoader`・`DslRepository`・監査の記録・管理の領域の認可）
- 仕様メモ: 管理者が DSL を投入（POST /api/admin/dsl/preview、`Content-Type: application/yaml`、source は PASTE・UPLOAD）して下書き（プレビュー）を作り、適用（POST /api/admin/dsl/apply）すると適用中の DSL と履歴になる。履歴から戻す（restore）と source RESTORE の下書きになる。状態は GET /api/admin/dsl/status、下書き・適用中の DSL は download で取り出せる。投入・拒否・適用は監査の記録（audit_events の DSL_SUBMITTED・DSL_SUBMISSION_REJECTED・DSL_APPLIED）を残す。JSON Schema は認証なしの静的ファイル /dsl/dsl-schema-v2.json で公開する。各テストの前に下書きと適用の履歴を消して読み直し（`DslStartupLoader.reload`）、新しい管理者でログインする（`ApiTestBase.loginNew`）。テストの環境では対象DB を設定していない。各テストの後にも下書きと適用の履歴を消して読み直す（同じ Spring の文脈を使うほかのテストに残さない）。見本は `backend/src/test/resources/cherry/mastersmith/dsl/valid-sample.yaml`。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 下書きと適用の履歴を消し、新しい管理者でログインしている | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  | ◯ | ◯ |
| IN | IN-1.2 | └ 対象DB の設定が無い |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.3 | └ 適用の履歴に読める DSL を 24件入れ、最後に読めない DSL（`version: 1`）を入れて読み直す（履歴の上限は既定の 20件） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |
| IN | IN-1.4 | └ 認証なし |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  | ◯ |
| IN | IN-1.5 | └ 管理者でない利用者でログインしている |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-1.6 | └ 管理者が見本を投入して下書きを置いている |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-2 | **[投入（POST /api/admin/dsl/preview）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 見本・source=PASTE |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 意味の誤りが2つある見本・source=UPLOAD・Accept-Language: en |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ Content-Type: text/plain |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 見本・source=RESTORE |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 空の本文・source=PASTE（言語の指定なし） |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 10,485,761 バイト・source=UPLOAD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3 | **[状態・下書きの参照]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ GET status（下書きも適用もない） | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ GET status（投入の後） |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ GET preview と GET preview/download |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ GET status と GET applied/download（適用中の DSL が読めない） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-4 | **[適用（POST /api/admin/dsl/apply）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 投入で得た previewId |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.2 | └ 適用済みの同じ previewId をもう一度 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-4.3 | └ previewId が UUID でない（"abc"） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-4.4 | └ 本文の JSON が壊れている |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-4.5 | └ 見本を投入して適用（履歴の表に 25件ある） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-5 | **[履歴・戻し]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.1 | └ GET history と GET applied/download（適用の後） |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.2 | └ 履歴の revisionId で restore |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.3 | └ 無い revisionId（ランダムな UUID）で restore |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.4 | └ UUID でない revisionId（"abc"）で restore |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-5.5 | └ GET history（履歴の表に 25件ある） |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-6 | **[削除・生成・スキーマの公開]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-6.1 | └ DELETE preview を2回続け、GET preview |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-6.2 | └ POST preview/generate |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-6.3 | └ GET /dsl/dsl-schema-v2.json |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-7 | **[管理者でない・未ログインの要求]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-7.1 | └ DSL 管理の API 10本（status・preview の取得と削除・generate・2つの download・apply・history・restore・投入）を順に呼ぶ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-1 | **[HTTP ステータス]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200 |  |  |  | ◯ | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  | ◯ | ◯ |  |  |
| OU | OU-1.2 | └ 201 |  | ◯ |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 204（1回目の削除） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 400 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  | ◯ |  |  | ◯ | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 401 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1.6 | └ 403 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.7 | └ 404 |  |  |  |  |  |  |  |  | ◯ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.8 | └ 409 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.9 | └ 413 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.10 | └ 415 |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.11 | └ 422 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.12 | └ 503 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2 | **[誤りの code]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ VALIDATION_FAILED |  |  |  |  |  |  |  |  |  | ◯ |  |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ MALFORMED_REQUEST |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ AUTHENTICATION_REQUIRED |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2.4 | └ ACCESS_DENIED |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2.5 | └ DSL_REVISION_NOT_FOUND |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.6 | └ DSL_PREVIEW_NOT_FOUND（2回目の削除・下書きの取得） |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.7 | └ DSL_PREVIEW_CHANGED |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ UNSUPPORTED_MEDIA_TYPE |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.9 | └ DSL_INVALID |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.10 | └ DSL_TOO_LARGE |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.11 | └ TARGET_DB_UNCONFIGURED |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-3 | **[状態の中身]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ applied・preview が null、appliedUnreadable が false、prunedMenuItems が 0 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ preview の previewId が投入のもの、by の email が @example.com で終わる |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ preview が null のまま（拒んだ投入は下書きにならない） |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.4 | └ appliedUnreadable が true、applied は null でない |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-3.5 | └ 拒んだ後も、下書きは管理者の置いたまま・適用中の DSL なし・履歴 0件 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |
| OU | OU-4 | **[投入の応答の中身]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ source PASTE、summary の tableCount 2・viewCount 1 |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ 表示名の無い項目に schemas.sales.tables.emp_mst.columns.joined_on.label |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ diff.appliedExists が false |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.4 | └ 警告に TARGET_UNCONFIGURED |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.5 | └ total 2、先頭の誤りの kind SEMANTIC・英語の文言が "The menu refers" で始まる |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.6 | └ 先頭の誤りの日本語の文言が「書式の版（version）がありません」で始まる |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5 | **[取り出し]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.1 | └ 下書きの本文が投入した YAML と同じ、Content-Disposition が `attachment; filename="dsl-preview-` で始まる |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-5.2 | └ 適用中の DSL の本文が見本と同じ |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6 | **[適用・履歴・戻し]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.1 | └ preview が null、applied.dslHash が下書きの dslHash と同じ |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.2 | └ 履歴が1件で current が true |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.3 | └ source RESTORE、diff の先頭のスキーマの change が UNCHANGED |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-6.4 | └ 表に 25件あっても、履歴の一覧は 20件で、先頭が current の読めない版 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-6.5 | └ 適用の応答の appliedUnreadable が false、表の行が 20件に減り、一覧は 20件で先頭が current・2件目が前の（読めない）版 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-7 | **[監査の記録]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.1 | └ DSL_SUBMITTED が1件増える |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.2 | └ DSL_APPLIED が1件増える |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.3 | └ DSL_SUBMISSION_REJECTED が1件増え、rejection_kind が SEMANTIC |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-7.4 | └ DSL_SUBMISSION_REJECTED が1件増え、rejection_kind SIZE_LIMIT・dsl_source UPLOAD・dsl_hash なし |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-8 | **[静的ファイル]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-8.1 | └ Content-Type が application/json、Set-Cookie なし、`$schema` が draft 2020-12 |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `submitPreviewApplyAndHistory`（初期の状態） — 何も無い状態
- C02: `submitPreviewApplyAndHistory`（投入） — 下書きの作成・要約・警告・監査
- C03: `submitPreviewApplyAndHistory`（投入の後の状態） — 下書きと投入者
- C04: `submitPreviewApplyAndHistory`（下書きの取得・取り出し） — 本文と添付のファイル名
- C05: `submitPreviewApplyAndHistory`（適用） — 適用中の DSL と監査（1件増える）
- C06: `submitPreviewApplyAndHistory`（同じ previewId の再適用） — 409 DSL_PREVIEW_CHANGED
- C07: `submitPreviewApplyAndHistory`（履歴と適用中の DSL の取り出し） — 履歴1件
- C08: `submitPreviewApplyAndHistory`（戻し） — RESTORE の下書き
- C09: `submitPreviewApplyAndHistory`（無い版の戻し） — 404 DSL_REVISION_NOT_FOUND
- C10: `submitPreviewApplyAndHistory`（UUID でない版の戻し） — 400 VALIDATION_FAILED
- C11: `submitPreviewApplyAndHistory`（下書きの削除） — 204 の後は 404 DSL_PREVIEW_NOT_FOUND
- C12: `invalidSubmissionIsRejectedWithErrors`（意味の誤り） — 422・英語の文言・監査
- C13: `invalidSubmissionIsRejectedWithErrors`（text/plain） — 415 UNSUPPORTED_MEDIA_TYPE
- C14: `invalidSubmissionIsRejectedWithErrors`（source=RESTORE） — 400 VALIDATION_FAILED
- C15: `invalidSubmissionIsRejectedWithErrors`（空の本文） — 422 DSL_INVALID・日本語の文言
- C16: `sizeLimitAndApplyValidation`（サイズ超え） — 413・監査
- C17: `sizeLimitAndApplyValidation`（UUID でない previewId） — 400 VALIDATION_FAILED
- C18: `sizeLimitAndApplyValidation`（壊れた JSON） — 400 MALFORMED_REQUEST
- C19: `sizeLimitAndApplyValidation`（生成） — 対象DB の設定なしは 503
- C20: `historyIsLimitedAndUnreadableAppliedIsReported`（状態） — 読めない適用中の DSL
- C21: `historyIsLimitedAndUnreadableAppliedIsReported`（履歴の一覧） — 一覧は上限の 20件
- C22: `historyIsLimitedAndUnreadableAppliedIsReported`（適用） — 適用で上限を超えた古い版が消える
- C23: `schemaIsPublishedAsStaticFile` — JSON Schema の公開
- C24: `nonAdminAndAnonymousAreRejected`（管理者でない利用者） — 403 ACCESS_DENIED・状態を変えない
- C25: `nonAdminAndAnonymousAreRejected`（認証なし） — 401 AUTHENTICATION_REQUIRED・状態を変えない

## 3. 変換メモ・抜け漏れ/要確認事項

- `submitPreviewApplyAndHistory` は投入→適用→履歴→戻し→削除と前の段の結果を引き継ぐ一連のシナリオだが、段ごとに確かめる中身が違うので11列に分けた（C02〜C11 は前の列の状態を前提にする）。ほかのメソッドも入力ごとに列を分けた。
- 誤りの応答は、HTTP ステータスと code の両方を確かめる（`assertProblem`）。以前は C06 が code だけ、C09〜C11・C13・C14・C17・C18 がステータスだけだったのを直した。C15 も 422 DSL_INVALID を足した。
- C05 の監査は、適用の前後の件数の差で「1件増える」を確かめる（以前は「1件以上」だったのを直した）。
- C15 は言語を指定しないと日本語の文言になることを確かめている（既定の表示言語）。
- C20〜C22 は1つのメソッドの中の続きのシナリオ（C22 は C20・C21 の履歴を前提にする）。履歴の件数の上限（既定の 20件、`mastersmith.dsl.history-limit`）を、一覧（C21）と適用の後の切り詰め（C22）の両方で確かめる（以前はメソッド名に「上限」を含むのに上限を確かめていなかったのを直した）。直接入れる履歴の適用の日時は、テストの時計より前にしている（適用中の版は適用の日時の新しい順で決まるため、API で適用した版が current になる）。
- C24・C25 は同じメソッドの中で、管理者でない利用者と認証なしを同じ API の並びに対して確かめる。拒んだ後の状態（OU-3.5）は両方の後に1回だけ見ているので両方の列に付けた。拒否の監査（ACCESS_DENIED）の記録はこのクラスでは見ていない（管理の領域の監査は `AdminAreaIT` の分担）。
- 対象DB を設定したときの照合の警告・生成の成功は、このクラスでは確かめていない。
