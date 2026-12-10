# ContainerRuntimeConditionTest

- 対象: `backend/src/test/java/cherry/mastersmith/targetdb/ContainerRuntimeConditionTest.java`
- 種別: 単体テスト（コンテナは起こさず、クラスファイルのバイト列を調べる関数を呼ぶ）
- 対象クラス: `ContainerRuntimeCondition`（テストの補助クラス。`backend/src/test/java/cherry/mastersmith/targetdb/ContainerRuntimeCondition.java`）
- 仕様メモ: `ContainerRuntimeCondition` は JUnit の拡張（`backend/src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension` で全テストに登録）で、テストクラス（と親クラス）のクラスファイルが `TargetDbContainers` を参照していれば「コンテナを使うクラス」とみなし、コンテナの実行環境（Docker 互換）が無いときはクラスごと飛ばす（PLT-090）。CI（環境変数 CI=true）やシステムプロパティ `mastersmith.containers.required` が true のときは飛ばさず失敗にする。参照の有無は、クラスファイルのバイト列にクラス名（`cherry/mastersmith/targetdb/TargetDbContainers`）が含まれるかを `indexOf` で調べる。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[調べるクラス（usesContainers）]** |  |  |  |  |  |  |
| IN | IN-1.1 | └ `TargetDbContainers` を直接使う `SchemaSnapshotReaderIT` | ◯ |  |  |  |  |  |
| IN | IN-1.2 | └ `TargetDbContainers` を使う別のパッケージの `InternalDbPostgresIT` |  | ◯ |  |  |  |  |
| IN | IN-1.3 | └ コンテナを使わない結合テスト `AuditRecorderIT` |  |  | ◯ |  |  |  |
| IN | IN-1.4 | └ JDK のクラス（String） |  |  |  | ◯ |  |  |
| IN | IN-2 | **[バイト列の検索（indexOf）]** |  |  |  |  |  |  |
| IN | IN-2.1 | └ "abc/def" の中の "c/d" |  |  |  |  | ◯ |  |
| IN | IN-2.2 | └ "abc/def" の中の "x"（含まない） |  |  |  |  |  | ◯ |
| OU | OU-1 | **[コンテナを使うか]** |  |  |  |  |  |  |
| OU | OU-1.1 | └ 使う（true） | ◯ | ◯ |  |  |  |  |
| OU | OU-1.2 | └ 使わない（false） |  |  | ◯ | ◯ |  |  |
| OU | OU-2 | **[検索の結果]** |  |  |  |  |  |  |
| OU | OU-2.1 | └ 見つかった位置 2 |  |  |  |  | ◯ |  |
| OU | OU-2.2 | └ 見つからない（-1） |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `detectsClassesThatUseContainers`（SchemaSnapshotReaderIT） — 使うと判定
- C02: `detectsClassesThatUseContainers`（InternalDbPostgresIT） — 使うと判定
- C03: `detectsClassesThatUseContainers`（AuditRecorderIT） — 使わないと判定
- C04: `detectsClassesThatUseContainers`（String） — 使わないと判定
- C05: `findsBytePattern`（含む） — 位置を返す
- C06: `findsBytePattern`（含まない） — -1 を返す

## 3. 変換メモ・抜け漏れ/要確認事項

- 呼び出しごとに列を分けた。
- 本体の中心の `evaluateExecutionCondition`（実行環境が無いときに飛ばす・CI では失敗にする・飛ばしたクラスをファイルに書き出す）、親クラスだけが参照する場合、検索するパターンがデータより長い場合・空の場合は確かめていない。
- C04 の String はクラスローダーが無い（null）ので参照なしになる経路を通ると読める。
