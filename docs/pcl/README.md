# プログラムチェックリスト（PCL）

テストを、テストのファイル（クラス）ごとにマトリクス型のPCLにしたものです。

- [backend/](backend/): バックエンドの JUnit テスト（`backend/src/test/java/cherry/mastersmith/` の下と同じ階層）
- [frontend/](frontend/): 画面の Vitest のテスト（`frontend/src/`）と Playwright の E2E（`frontend/e2e/`）。`frontend/` の下と同じ階層

## 読み方

- 縦軸の `IN` は前提・入力・状態、`OU` は期待結果（応答・表示・状態の変化・記録・ログ・送った要求など）です。`IN-1` / `IN-1.1` のように階層で並べ、`◯` は末端の行にだけ付けます。
- 横軸の `C01`・`C02`… の1列が、チェック項目1件（条件と確認事項の組）です。1つのテストの中に独立した入力や確認が並ぶとき、また前の段を引き継ぐ一連の操作を段ごとに確かめるときは、列を分けています。分け方は各ファイルの「2. 対応表」と「3. 変換メモ」に書いています。
- テストで確かめていない点や、判断がつかない点は、各ファイルの「3. 変換メモ」に書き、断定できないものは `[要確認: …]` としています。
- 抽象クラスにテストを置き、継いだクラスで DB を替えて流すもの（`InternalDbSchemaChecks`・`BusinessReadMysqlFamilyTestBase`）は、抽象クラスの名前で1本にし、DB の別を `IN` の行で表しています。
- frontend の対応表は `describe の名前 > テストの名前` で書きます。E2E の a11y は、見た目の 20 の組を `IN` の1行にまとめ、画面のまとまりごとに列にしています。

## 作り方と保ち方

- テストからPCLへの翻訳（JUNIT_TO_MATRIX。frontend は同じ要領で Vitest・Playwright のテストを読む）で作りました。テストを足したり変えたりしたときは、対応するPCLの列と対応表を直します（DIFF_SYNC）。
- すべてのテスト（`@Test`・`@ParameterizedTest`、`it`・`test`）が、どれかのPCLの対応表に載っていること、各列に `IN` と `OU` の両方の `◯` があることを確かめています。

## 一覧

### backend

テストクラス 65、テストメソッド 289、列 1069、`[要確認]` 3。

| パッケージ | テストクラス | 種別 | メソッド | 列 | 要確認 |
| :--- | :--- | :--- | ---: | ---: | ---: |
| `appearance` | [AppearanceIT.java](backend/appearance/AppearanceIT.md) | 結合 | 3 | 6 | 0 |
| `appearance` | [AppearancePickTest.java](backend/appearance/AppearancePickTest.md) | 単体 | 1 | 4 | 0 |
| `audit` | [AuditRecorderIT.java](backend/audit/AuditRecorderIT.md) | 結合 | 7 | 9 | 0 |
| `auth` | [AdminAreaIT.java](backend/auth/AdminAreaIT.md) | 結合 | 5 | 11 | 0 |
| `auth` | [AuthApiIT.java](backend/auth/AuthApiIT.md) | 結合 | 13 | 42 | 0 |
| `auth` | [AuthSettingsTest.java](backend/auth/AuthSettingsTest.md) | 単体 | 3 | 10 | 0 |
| `auth` | [LoginLockIT.java](backend/auth/LoginLockIT.md) | 結合 | 6 | 10 | 0 |
| `auth` | [RefreshTokenCleanupIT.java](backend/auth/RefreshTokenCleanupIT.md) | 結合 | 1 | 4 | 0 |
| `business` | [BizDslTest.java](backend/business/BizDslTest.md) | 単体 | 1 | 4 | 0 |
| `business` | [BusinessReadMysqlFamilyTestBase.java](backend/business/BusinessReadMysqlFamilyTestBase.md) | 結合 | 4 | 16 | 0 |
| `business` | [BusinessReadPostgresIT.java](backend/business/BusinessReadPostgresIT.md) | 結合 | 9 | 54 | 0 |
| `business` | [BusinessReferencePostgresIT.java](backend/business/BusinessReferencePostgresIT.md) | 結合 | 4 | 35 | 0 |
| `business` | [BusinessTargetUnavailableIT.java](backend/business/BusinessTargetUnavailableIT.md) | 結合 | 4 | 9 | 0 |
| `business` | [BusinessWritePostgresIT.java](backend/business/BusinessWritePostgresIT.md) | 結合 | 7 | 40 | 0 |
| `business` | [RowValuesTest.java](backend/business/RowValuesTest.md) | 単体 | 4 | 11 | 0 |
| `business/value` | [ValueConversionTest.java](backend/business/value/ValueConversionTest.md) | 単体 | 4 | 53 | 0 |
| `common/error` | [ErrorResponsesIT.java](backend/common/error/ErrorResponsesIT.md) | 結合 | 8 | 19 | 0 |
| `common/error` | [ProblemCatalogTest.java](backend/common/error/ProblemCatalogTest.md) | 単体 | 3 | 7 | 0 |
| `common/error` | [ProblemResponderTest.java](backend/common/error/ProblemResponderTest.md) | 単体 | 3 | 9 | 0 |
| `common/error` | [ProblemsApiIT.java](backend/common/error/ProblemsApiIT.md) | 結合 | 6 | 8 | 0 |
| `common/i18n` | [AcceptLanguageResolverTest.java](backend/common/i18n/AcceptLanguageResolverTest.md) | 単体 | 2 | 19 | 0 |
| `common/logging` | [JsonLineLogFormatterTest.java](backend/common/logging/JsonLineLogFormatterTest.md) | 単体 | 4 | 4 | 0 |
| `common/persistence` | [DbFailuresMoreTest.java](backend/common/persistence/DbFailuresMoreTest.md) | 単体 | 2 | 17 | 0 |
| `common/persistence` | [DbFailuresTest.java](backend/common/persistence/DbFailuresTest.md) | 単体 | 2 | 9 | 0 |
| `common/web` | [CommonWebTest.java](backend/common/web/CommonWebTest.md) | 単体 | 4 | 33 | 0 |
| `common/web` | [ForwardedHeadersErrorDispatchIT.java](backend/common/web/ForwardedHeadersErrorDispatchIT.md) | 結合 | 3 | 3 | 0 |
| `common/web` | [RequestEdgesIT.java](backend/common/web/RequestEdgesIT.md) | 結合 | 2 | 10 | 0 |
| `dsl` | [DslLoaderTest.java](backend/dsl/DslLoaderTest.md) | 単体 | 19 | 48 | 0 |
| `dslmanage` | [DslApiIT.java](backend/dslmanage/DslApiIT.md) | 結合 | 6 | 25 | 0 |
| `dslmanage` | [DslGeneratorTest.java](backend/dslmanage/DslGeneratorTest.md) | 単体 | 4 | 17 | 0 |
| `dslmanage` | [DslWarningsTest.java](backend/dslmanage/DslWarningsTest.md) | 単体 | 4 | 17 | 0 |
| `health` | [InternalDbHealthIndicatorTest.java](backend/health/InternalDbHealthIndicatorTest.md) | 単体 | 4 | 6 | 0 |
| `internaldb` | [InternalDbMigrationRestartIT.java](backend/internaldb/InternalDbMigrationRestartIT.md) | 結合 | 1 | 2 | 0 |
| `internaldb` | [InternalDbPostgresIT.java](backend/internaldb/InternalDbPostgresIT.md) | 結合 | 4 | 6 | 0 |
| `internaldb` | [InternalDbSchemaChecks.java](backend/internaldb/InternalDbSchemaChecks.md) | 結合 | 13 | 25 | 0 |
| `internaldb` | [InternalDbStartupFailureIT.java](backend/internaldb/InternalDbStartupFailureIT.md) | 結合 | 5 | 5 | 2 |
| `internaldb` | [InternalDbStartupFailureTest.java](backend/internaldb/InternalDbStartupFailureTest.md) | 単体 | 7 | 9 | 0 |
| `internaldb` | [InternalDbUrlResolverTest.java](backend/internaldb/InternalDbUrlResolverTest.md) | 単体 | 4 | 9 | 0 |
| `invitation` | [InvitationApiIT.java](backend/invitation/InvitationApiIT.md) | 結合 | 10 | 35 | 0 |
| `invitation` | [InvitationNotConfiguredIT.java](backend/invitation/InvitationNotConfiguredIT.md) | 結合 | 1 | 4 | 0 |
| `invitation` | [InvitationSettingsTest.java](backend/invitation/InvitationSettingsTest.md) | 単体 | 3 | 11 | 0 |
| `mail` | [MailServiceIT.java](backend/mail/MailServiceIT.md) | 結合 | 5 | 8 | 0 |
| `mail` | [MailSettingsTest.java](backend/mail/MailSettingsTest.md) | 単体 | 4 | 12 | 0 |
| `mail` | [MailTemplatesTest.java](backend/mail/MailTemplatesTest.md) | 単体 | 3 | 5 | 0 |
| `observability` | [ExportEnabledIT.java](backend/observability/ExportEnabledIT.md) | 結合 | 1 | 3 | 0 |
| `observability` | [MaskingTraceInterceptorTest.java](backend/observability/MaskingTraceInterceptorTest.md) | 単体 | 4 | 12 | 0 |
| `observability` | [RedactingLogRecordExporterTest.java](backend/observability/RedactingLogRecordExporterTest.md) | 単体 | 3 | 8 | 0 |
| `observability` | [SanitizersTest.java](backend/observability/SanitizersTest.md) | 単体 | 3 | 10 | 0 |
| `observability` | [TraceLoggingIT.java](backend/observability/TraceLoggingIT.md) | 結合 | 1 | 1 | 0 |
| `observability` | [TracePropagationIT.java](backend/observability/TracePropagationIT.md) | 結合 | 1 | 1 | 0 |
| `permission` | [EffectiveTest.java](backend/permission/EffectiveTest.md) | 単体 | 1 | 7 | 0 |
| `permission` | [PermissionApiIT.java](backend/permission/PermissionApiIT.md) | 結合 | 4 | 30 | 0 |
| `platform` | [PlatformRoutingIT.java](backend/platform/PlatformRoutingIT.md) | 結合 | 6 | 17 | 1 |
| `role` | [RoleGroupApiIT.java](backend/role/RoleGroupApiIT.md) | 結合 | 6 | 58 | 0 |
| `roletransfer` | [RoleTransferIT.java](backend/roletransfer/RoleTransferIT.md) | 結合 | 4 | 17 | 0 |
| `roletransfer` | [TransferParserTest.java](backend/roletransfer/TransferParserTest.md) | 単体 | 6 | 32 | 0 |
| `targetdb` | [ContainerRuntimeConditionTest.java](backend/targetdb/ContainerRuntimeConditionTest.md) | 単体 | 2 | 6 | 0 |
| `targetdb` | [SchemaSnapshotReaderIT.java](backend/targetdb/SchemaSnapshotReaderIT.md) | 結合 | 5 | 25 | 0 |
| `targetdb` | [TargetDbErrorsTest.java](backend/targetdb/TargetDbErrorsTest.md) | 単体 | 2 | 36 | 0 |
| `targetdb` | [TargetDbSettingsTest.java](backend/targetdb/TargetDbSettingsTest.md) | 単体 | 5 | 17 | 0 |
| `user` | [EmailAndPasswordRulesTest.java](backend/user/EmailAndPasswordRulesTest.md) | 単体 | 4 | 21 | 0 |
| `user` | [InitialAdminFailureTest.java](backend/user/InitialAdminFailureTest.md) | 単体 | 4 | 4 | 0 |
| `user` | [InitialAdminIT.java](backend/user/InitialAdminIT.md) | 結合 | 2 | 3 | 0 |
| `user` | [MeApiIT.java](backend/user/MeApiIT.md) | 結合 | 5 | 18 | 0 |
| `user` | [UserAdminApiIT.java](backend/user/UserAdminApiIT.md) | 結合 | 8 | 43 | 0 |

### frontend

テストファイル 20、テスト 242、列 777、`[要確認]` 4。

| 場所 | テストファイル | 種別 | テスト | 列 | 要確認 |
| :--- | :--- | :--- | ---: | ---: | ---: |
| `e2e` | [a11y.e2e.ts](frontend/e2e/a11y.e2e.md) | E2E | 3 | 25 | 0 |
| `e2e` | [auth.e2e.ts](frontend/e2e/auth.e2e.md) | E2E | 2 | 5 | 0 |
| `e2e` | [business.e2e.ts](frontend/e2e/business.e2e.md) | E2E | 2 | 6 | 0 |
| `e2e` | [invitation.e2e.ts](frontend/e2e/invitation.e2e.md) | E2E | 1 | 3 | 0 |
| `src/app` | [basics.test.ts](frontend/src/app/basics.test.md) | 単体 | 7 | 44 | 1 |
| `src/app/shell` | [shell.test.tsx](frontend/src/app/shell/shell.test.md) | 単体 | 10 | 18 | 0 |
| `src/features/auth` | [auth.test.tsx](frontend/src/features/auth/auth.test.md) | 単体 | 15 | 24 | 0 |
| `src/features/dsl` | [dsl.test.tsx](frontend/src/features/dsl/dsl.test.md) | 単体 | 22 | 56 | 1 |
| `src/features/invitation` | [invitation.test.tsx](frontend/src/features/invitation/invitation.test.md) | 単体 | 24 | 49 | 0 |
| `src/features/preferences` | [preferences.test.tsx](frontend/src/features/preferences/preferences.test.md) | 単体 | 11 | 27 | 0 |
| `src/features/registration` | [registration.test.tsx](frontend/src/features/registration/registration.test.md) | 単体 | 3 | 8 | 0 |
| `src/features/roleadmin` | [groups.test.tsx](frontend/src/features/roleadmin/groups.test.md) | 単体 | 25 | 84 | 0 |
| `src/features/roleadmin` | [roles.test.tsx](frontend/src/features/roleadmin/roles.test.md) | 単体 | 20 | 67 | 0 |
| `src/features/roletransfer` | [roletransfer.test.tsx](frontend/src/features/roletransfer/roletransfer.test.md) | 単体 | 12 | 41 | 1 |
| `src/features/tables` | [search.test.ts](frontend/src/features/tables/search.test.md) | 単体 | 8 | 89 | 0 |
| `src/features/tables` | [tables-behaviors.test.tsx](frontend/src/features/tables/tables-behaviors.test.md) | 単体 | 29 | 40 | 0 |
| `src/features/tables` | [tables-pages.test.tsx](frontend/src/features/tables/tables-pages.test.md) | 単体 | 9 | 43 | 0 |
| `src/features/tables` | [tables.test.ts](frontend/src/features/tables/tables.test.md) | 単体 | 11 | 65 | 0 |
| `src/features/useradmin` | [useradmin.test.tsx](frontend/src/features/useradmin/useradmin.test.md) | 単体 | 13 | 42 | 0 |
| `src/shared/api` | [apiClient.test.ts](frontend/src/shared/api/apiClient.test.md) | 単体 | 15 | 41 | 1 |

## 作ってみて分かったこと

細かくは各ファイルの「3. 変換メモ」にあります。全体にわたるものだけをまとめます。

### backend（直したもの）

PCLを作って見つけたテストの弱いところは、次のように直しました。

- 誤りの応答で状態コードか `code` の片方しか見ていなかった確かめを、両方を見る形にした。
- 名前が言うことを確かめていなかったテスト（ログの中身・件数、スタックの行、文言のキーごとの日本語と英語、履歴の上限、接続しないこと）に確かめを足した。
- 共有の内部DB を大きく変えていたテスト（管理者の印を外す、リフレッシュトークンを全部消す、監査の行を消す）は、後片付けをするか、ほかの行に触れない作りにした。
- 確かめていなかった経路を足した: 管理者でない利用者の拒否（利用者・招待・DSL 管理・権限の受け渡し）、最後の管理者の保護の `USER_ADMIN_LAST_ADMIN` と負けた側の `code`、成功と失敗の監査、内部DB の移行の失敗で起動が止まる経路、H2 の外部キーの削除の規則の比べ方。

### backend（仕様書に照らして決めたもの）

仕様の判断が要るとしていたものは、仕様書に照らして次のように決めました。PCLの `[要確認]` は、仕様の ID を書いて外しています。

- **仕様と合わず、本体を直したもの**:
  - 内部DB の移行の失敗で ERROR が2件出ていた（Flyway 自身も1件出す）。Flyway のそのロガーを止め、1件だけにした（PLT-031・IDB-038）。
  - `/actuator/health/<部品>` の 404 は Actuator 自身が返し、本文が空で `code` が無かった。ほかの見つからない道と同じ 404 `NOT_FOUND` にそろえた（PLT-051・ERR-001）。
- **仕様どおりだったもの**（テストで仕様の決まりを確かめる形にした）: 参照先を選べない必須のカラムの欠けの `code`（BIZ-075）、リフレッシュの再利用を検知した後もほかのトークンを無効にしないこと（AUTH-029・注 N2）、置き換え済みの招待のトークンの理由（USR-023）、自分への `reset-login-failures`（USR-036）、ロック中の失敗の応答（AUTH-022・AUTH-075）、管理の領域の拒否の監査（SEC-025・AUTH-113）、監査の detail の上限（SEC-020・IDB-012）など。
- **テストの作りを直したもの**: `RoleTransferIT` は専用の文脈（別の H2）で動かし、ほかのテストの内部DB に触れない。PostgreSQL の待ちの上限の確かめは、プールのすべての接続を借りて読む。初期管理者のログは標準出力の取り込みに頼らずに確かめる。
- **残るもの**: 届かない接続先の確かめが環境（127.0.0.1 の 1 番ポートが閉じていること）に頼る（`InternalDbStartupFailureIT`）。

### frontend（直したもの）

- **403 の試し方**: 「403 はシェルが扱う」のテストを、シェルが実際に扱う形（`/api/admin/` の下の 403 `ACCESS_DENIED`）で試すようにした。シェルが権限の無い表示を1つだけ出し、ログインの状態を読み直し、画面が自分の知らせを重ねないことを確かめる。シェルはブラウザの道と振り分けの道が同じときだけ表示を替えるので、テストでは道をそろえている。`FORBIDDEN` のテストは「シェルが扱わない 403 でも画面は知らせない」の確かめとして残した。
- **送った要求**: 作成・更新・保存の本文を `toEqual` でちょうど比べ、変えていない項目を送らないことを確かめる。入力の誤りで要求を送らないことを、モックの呼ばれ方で直接確かめる。
- **名前より確かめが弱かったもの**: E2E の「誤ったパスワードでは入れない」を登録済みの利用者で試す、「通信の失敗とほかの失敗は別の文」を4つの組で確かめる、「自分自身を直すとシェルの名前も変わる」を上の帯の名前で確かめる、DSL の「警告が無いとき」のデータを警告 0 件にした。
- **足した経路**: 更新（PATCH）と削除の 409、ロールの削除、401 でログインの画面へ移ること、作成・更新・登録の画面の axe、英語の画面の axe と横のはみ出し、境界の値（名前の 64・65 文字、検索の 254・255 文字）、登録の完了の失敗の出し分け、値の書式・読み取りの関数の抜け。
- **E2E の後片付け**: 業務データの E2E は作った行を消し、招待の E2E は残った招待を取り消して登録した利用者を停止にする。a11y は表示の設定を元に戻す。
- **見つけて直した本体の不具合**: 英語・幅 360px の利用者の管理などの一覧で、表の横送りの囲み（`.ms-scroll`）が位置の基準でなかったため、表の中の読み上げ用の文字（絶対配置）が切り取りから抜けてページを 71px 押し広げていた（UI-901）。囲みに `position: relative` を足して直した。

### frontend（本体が怪しかったため、本体を直したもの）

- 管理の画面は 403 なら code によらず黙っていたが、シェルが扱うのは `/api/admin/` の 403 `ACCESS_DENIED` だけなので、ほかの 403 では一覧が「読み込んでいます」のまま残っていた。判定を `shellHandles`（`frontend/src/shared/api/apiClient.ts`）にまとめ、シェルが扱う 403 のときだけ黙り、ほかの 403 はほかの失敗と同じく知らせるようにした。
- 日付の読み取り（`readable`）が暦に無い日（`2026-02-30`）を繰り上げて読んでいた。時刻の時・分・秒と時差の範囲も見ていなかった。暦と範囲を確かめるようにした。
- `TIME_TZ` を文字の順で比べていたため、時差が違うと時点の順にならなかった。時差を引いた UTC の時刻で比べるようにした。
- 年 1 の近くの日時の変換で、紀元前の年と 0〜99 年の扱いがずれていた（範囲の外が「飛ぶ時刻」になる）。直した。
- 表示の設定の項目の誤り（`theme: INVALID_VALUE` など）が画面のどこにも出なかった。まとまりのすぐ下に出すようにした。言語を変えて保存したときの「保存しました」を、保存した言語で出すようにした。

### frontend（仕様の判断が要るため、今の振る舞いのままのもの）

- 権限の受け渡しの書き出しのファイル名で `filename*` を使わない。
- DSL の適用の確かめで `TARGET_` の警告を食い違いに数えない。DSL の適用の 409 は code によらず置き換え・破棄の扱いになる。
