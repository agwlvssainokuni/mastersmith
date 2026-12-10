# プログラムチェックリスト（PCL）

バックエンドの JUnit テスト（`backend/src/test/java`）を、テストクラスごとにマトリクス型のPCLにしたものです。

## 読み方

- 縦軸の `IN` は前提・入力・状態、`OU` は期待結果（応答・状態の変化・記録・ログなど）です。`IN-1` / `IN-1.1` のように階層で並べ、`◯` は末端の行にだけ付けます。
- 横軸の `C01`・`C02`… の1列が、チェック項目1件（条件と確認事項の組）です。1つのテストメソッドの中に独立した入力や確認が並ぶときは列を分けています。分け方は各ファイルの「2. 対応表」と「3. 変換メモ」に書いています。
- テストで確かめていない点や、テストの名前と中身のずれ、判断がつかない点は、各ファイルの「3. 変換メモ」に書き、断定できないものは `[要確認: …]` としています。
- 抽象クラスにテストを置き、継いだクラスで DB を替えて流すもの（`InternalDbSchemaChecks`・`BusinessReadMysqlFamilyTestBase`）は、抽象クラスの名前で1本にし、DB の別を `IN` の行で表しています。

## 作り方と保ち方

- テストコードからPCLへの翻訳（JUNIT_TO_MATRIX）で作りました。テストを足したり変えたりしたときは、対応するPCLの列と対応表を直します（DIFF_SYNC）。
- すべてのテストメソッド（`@Test`・`@ParameterizedTest`）が、どれかのPCLの対応表に載っていることを確かめています。

## 一覧

テストクラス 65、テストメソッド 279、列 1034、`[要確認]` 34。

| パッケージ | テストクラス | 種別 | メソッド | 列 | 要確認 |
| :--- | :--- | :--- | ---: | ---: | ---: |
| `appearance` | [AppearanceIT](appearance/AppearanceIT.md) | 結合 | 3 | 6 | 0 |
| `appearance` | [AppearancePickTest](appearance/AppearancePickTest.md) | 単体 | 1 | 4 | 0 |
| `audit` | [AuditRecorderIT](audit/AuditRecorderIT.md) | 結合 | 6 | 7 | 2 |
| `auth` | [AdminAreaIT](auth/AdminAreaIT.md) | 結合 | 5 | 11 | 1 |
| `auth` | [AuthApiIT](auth/AuthApiIT.md) | 結合 | 13 | 42 | 1 |
| `auth` | [AuthSettingsTest](auth/AuthSettingsTest.md) | 単体 | 2 | 7 | 0 |
| `auth` | [LoginLockIT](auth/LoginLockIT.md) | 結合 | 6 | 10 | 1 |
| `auth` | [RefreshTokenCleanupIT](auth/RefreshTokenCleanupIT.md) | 結合 | 1 | 3 | 1 |
| `business` | [BizDslTest](business/BizDslTest.md) | 単体 | 1 | 4 | 0 |
| `business` | [BusinessReadMysqlFamilyTestBase](business/BusinessReadMysqlFamilyTestBase.md) | 結合 | 4 | 16 | 0 |
| `business` | [BusinessReadPostgresIT](business/BusinessReadPostgresIT.md) | 結合 | 9 | 54 | 0 |
| `business` | [BusinessReferencePostgresIT](business/BusinessReferencePostgresIT.md) | 結合 | 4 | 35 | 1 |
| `business` | [BusinessTargetUnavailableIT](business/BusinessTargetUnavailableIT.md) | 結合 | 4 | 9 | 0 |
| `business` | [BusinessWritePostgresIT](business/BusinessWritePostgresIT.md) | 結合 | 7 | 40 | 1 |
| `business` | [RowValuesTest](business/RowValuesTest.md) | 単体 | 4 | 11 | 0 |
| `business/value` | [ValueConversionTest](business/value/ValueConversionTest.md) | 単体 | 4 | 53 | 1 |
| `common/error` | [ErrorResponsesIT](common/error/ErrorResponsesIT.md) | 結合 | 8 | 19 | 0 |
| `common/error` | [ProblemCatalogTest](common/error/ProblemCatalogTest.md) | 単体 | 3 | 7 | 0 |
| `common/error` | [ProblemResponderTest](common/error/ProblemResponderTest.md) | 単体 | 3 | 9 | 0 |
| `common/error` | [ProblemsApiIT](common/error/ProblemsApiIT.md) | 結合 | 6 | 8 | 0 |
| `common/i18n` | [AcceptLanguageResolverTest](common/i18n/AcceptLanguageResolverTest.md) | 単体 | 2 | 19 | 0 |
| `common/logging` | [JsonLineLogFormatterTest](common/logging/JsonLineLogFormatterTest.md) | 単体 | 4 | 4 | 1 |
| `common/persistence` | [DbFailuresMoreTest](common/persistence/DbFailuresMoreTest.md) | 単体 | 2 | 17 | 1 |
| `common/persistence` | [DbFailuresTest](common/persistence/DbFailuresTest.md) | 単体 | 2 | 9 | 0 |
| `common/web` | [CommonWebTest](common/web/CommonWebTest.md) | 単体 | 4 | 33 | 0 |
| `common/web` | [ForwardedHeadersErrorDispatchIT](common/web/ForwardedHeadersErrorDispatchIT.md) | 結合 | 3 | 3 | 0 |
| `common/web` | [RequestEdgesIT](common/web/RequestEdgesIT.md) | 結合 | 2 | 10 | 2 |
| `dsl` | [DslLoaderTest](dsl/DslLoaderTest.md) | 単体 | 19 | 48 | 1 |
| `dslmanage` | [DslApiIT](dslmanage/DslApiIT.md) | 結合 | 5 | 21 | 1 |
| `dslmanage` | [DslGeneratorTest](dslmanage/DslGeneratorTest.md) | 単体 | 4 | 17 | 0 |
| `dslmanage` | [DslWarningsTest](dslmanage/DslWarningsTest.md) | 単体 | 4 | 17 | 0 |
| `health` | [InternalDbHealthIndicatorTest](health/InternalDbHealthIndicatorTest.md) | 単体 | 4 | 6 | 1 |
| `internaldb` | [InternalDbMigrationRestartIT](internaldb/InternalDbMigrationRestartIT.md) | 結合 | 1 | 2 | 0 |
| `internaldb` | [InternalDbPostgresIT](internaldb/InternalDbPostgresIT.md) | 結合 | 4 | 6 | 1 |
| `internaldb` | [InternalDbSchemaChecks](internaldb/InternalDbSchemaChecks.md) | 結合 | 13 | 25 | 1 |
| `internaldb` | [InternalDbStartupFailureIT](internaldb/InternalDbStartupFailureIT.md) | 結合 | 3 | 3 | 1 |
| `internaldb` | [InternalDbStartupFailureTest](internaldb/InternalDbStartupFailureTest.md) | 単体 | 7 | 9 | 0 |
| `internaldb` | [InternalDbUrlResolverTest](internaldb/InternalDbUrlResolverTest.md) | 単体 | 4 | 9 | 0 |
| `invitation` | [InvitationApiIT](invitation/InvitationApiIT.md) | 結合 | 9 | 31 | 1 |
| `invitation` | [InvitationNotConfiguredIT](invitation/InvitationNotConfiguredIT.md) | 結合 | 1 | 4 | 0 |
| `invitation` | [InvitationSettingsTest](invitation/InvitationSettingsTest.md) | 単体 | 3 | 11 | 0 |
| `mail` | [MailServiceIT](mail/MailServiceIT.md) | 結合 | 5 | 8 | 0 |
| `mail` | [MailSettingsTest](mail/MailSettingsTest.md) | 単体 | 4 | 12 | 1 |
| `mail` | [MailTemplatesTest](mail/MailTemplatesTest.md) | 単体 | 3 | 5 | 0 |
| `observability` | [ExportEnabledIT](observability/ExportEnabledIT.md) | 結合 | 1 | 3 | 1 |
| `observability` | [MaskingTraceInterceptorTest](observability/MaskingTraceInterceptorTest.md) | 単体 | 4 | 12 | 0 |
| `observability` | [RedactingLogRecordExporterTest](observability/RedactingLogRecordExporterTest.md) | 単体 | 3 | 8 | 0 |
| `observability` | [SanitizersTest](observability/SanitizersTest.md) | 単体 | 3 | 10 | 1 |
| `observability` | [TraceLoggingIT](observability/TraceLoggingIT.md) | 結合 | 1 | 1 | 0 |
| `observability` | [TracePropagationIT](observability/TracePropagationIT.md) | 結合 | 1 | 1 | 0 |
| `permission` | [EffectiveTest](permission/EffectiveTest.md) | 単体 | 1 | 7 | 0 |
| `permission` | [PermissionApiIT](permission/PermissionApiIT.md) | 結合 | 4 | 30 | 0 |
| `platform` | [PlatformRoutingIT](platform/PlatformRoutingIT.md) | 結合 | 6 | 16 | 1 |
| `role` | [RoleGroupApiIT](role/RoleGroupApiIT.md) | 結合 | 6 | 56 | 1 |
| `roletransfer` | [RoleTransferIT](roletransfer/RoleTransferIT.md) | 結合 | 3 | 13 | 0 |
| `roletransfer` | [TransferParserTest](roletransfer/TransferParserTest.md) | 単体 | 6 | 32 | 1 |
| `targetdb` | [ContainerRuntimeConditionTest](targetdb/ContainerRuntimeConditionTest.md) | 単体 | 2 | 6 | 0 |
| `targetdb` | [SchemaSnapshotReaderIT](targetdb/SchemaSnapshotReaderIT.md) | 結合 | 5 | 25 | 0 |
| `targetdb` | [TargetDbErrorsTest](targetdb/TargetDbErrorsTest.md) | 単体 | 2 | 36 | 0 |
| `targetdb` | [TargetDbSettingsTest](targetdb/TargetDbSettingsTest.md) | 単体 | 5 | 17 | 0 |
| `user` | [EmailAndPasswordRulesTest](user/EmailAndPasswordRulesTest.md) | 単体 | 4 | 18 | 0 |
| `user` | [InitialAdminFailureTest](user/InitialAdminFailureTest.md) | 単体 | 2 | 2 | 1 |
| `user` | [InitialAdminIT](user/InitialAdminIT.md) | 結合 | 2 | 3 | 2 |
| `user` | [MeApiIT](user/MeApiIT.md) | 結合 | 5 | 18 | 1 |
| `user` | [UserAdminApiIT](user/UserAdminApiIT.md) | 結合 | 7 | 36 | 4 |

## 作ってみて分かったこと（テストの手直しの候補）

細かくは各ファイルの「3. 変換メモ」にあります。全体にわたるものだけをまとめます。

- **誤りの応答の確かめが片方だけ**: 状態コードか `code` の片方しか見ていない確かめが、多くの結合テストにあります。
- **名前と中身のずれ**: テストの名前が言うことを確かめていないものがあります。
  - `DbFailuresMoreTest.logsFailuresWithoutExceptionTextForLocks`: assert が無い。
  - `AuditRecorderIT.failureDoesNotPropagateAndLogsOneError`: 件数を見ていない。
  - `JsonLineLogFormatterTest.writesExceptionStackTrace`: スタックの行を見ていない。
  - `DslLoaderTest.messagesExistForAllKeys`: 文言のキーの数だけを見ている。
  - `DslApiIT.historyIsLimitedAndUnreadableAppliedIsReported`: 履歴の上限を見ていない。
  - `InternalDbHealthIndicatorTest.downOnTimeoutAndWhilePreviousCheckRuns`: 前の確認が動いている間の場面は見ていない。
- **共有の内部DB を大きく変えるテスト**: `UserAdminApiIT.protectsLastActiveAdmin`（全利用者の管理者の印を外す）と `RefreshTokenCleanupIT`（リフレッシュトークンを全部消す）は、同じ Spring の文脈を使うほかのテストに、実行の順で影響しうる。
- **確かめていない経路**: 最後の管理者の保護で負けた側の `code`、内部DB の移行の失敗で起動が止まる経路、管理者でない利用者による DSL 管理・権限の受け渡しの API の拒否、失敗の監査の多く など。
