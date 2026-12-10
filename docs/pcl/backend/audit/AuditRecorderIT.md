# AuditRecorderIT

- 対象: `backend/src/test/java/cherry/mastersmith/audit/AuditRecorderIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: H2 メモリDB で Spring Boot を起こし、`AuditRecorder` を直接呼んで `audit_events` の行と標準出力のログを確認する。`OutputCaptureExtension` を使う）
- 対象クラス: `cherry.mastersmith.audit.AuditRecorder`（`record`）、`AuditEvent`
- 仕様メモ: 監査の行を内部DB の `audit_events` に追記する（SEC-019）。トランザクションの中で呼ばれたら確定の後に記録し、巻き戻ったら記録しない。外ならその場で記録する。記録は別の新しいトランザクションで行い、失敗しても元の操作の結果を変えず ERROR を1件出す（再試行しない）。`system()` のイベントは送信元 IP を `system` にする。入力メール（254）・User-Agent（512）・要求パス（512）はコードポイントで切り詰める。`BUSINESS_ROW_*` の失敗ログは detail・例外の本体を載せず、主キーのカラム数と切り詰めの有無だけを載せる（SEC-019・BIZ-054）。各テストの前に `audit_events` を空にする。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[record の呼び出しの文脈]** |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ トランザクションの外（HTTP の要求の外） | ◯ |  |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ トランザクションの中で呼び、確定する |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ トランザクションの中で呼び、巻き戻す |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-2 | **[イベントの内容]** |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ INITIAL_ADMIN_CREATED / SUCCESS・system()・targetUserId=1 | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ LOGIN_SUCCEEDED / SUCCESS |  | ◯ | ◯ |  |  |  |  |  |  |
| IN | IN-2.3 | └ LOGIN_FAILED / FAILURE・入力メールが絵文字 300 コードポイント・要求パスが 601 文字・failureReason=USER_NOT_FOUND |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2.4 | └ ROLE_CREATED / SUCCESS（業務行以外）・detail が 20,000 文字（上限超えで書き込みが失敗する） |  |  |  |  | ◯ |  | ◯ |  |  |
| IN | IN-2.5 | └ BUSINESS_ROW_UPDATED / SUCCESS・businessTarget・detail が上限超えで主キーの値（ID-SECRET-123）を含む・businessKeySummary(2, true) |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.6 | └ ROLE_CREATED / SUCCESS・detail がちょうど 16,384 文字 |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.7 | └ ROLE_CREATED / SUCCESS・detail が 16,385 文字（C08 の行がある状態で続けて呼ぶ） |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[audit_events の行]** |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ EVENT_TYPE・RESULT が指定どおり | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ SOURCE_IP が system | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ ACTOR_USER_ID・USER_AGENT・TRACE_ID が null | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ TARGET_USER_ID が 1 | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 確定の前（トランザクションの中）は 0 件 |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ 確定の後に 1 件 |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.7 | └ 巻き戻した後は件数が増えない |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.8 | └ ENTERED_EMAIL が 254 コードポイントに切り詰め |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.9 | └ REQUEST_PATH が 512 文字に切り詰め |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.10 | └ FAILURE_REASON が USER_NOT_FOUND |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1.11 | └ 行が 0 件（書き込みの失敗） |  |  |  |  | ◯ | ◯ | ◯ |  |  |
| OU | OU-1.12 | └ 1 件記録され、DETAIL は 16,384 文字のまま |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.13 | └ 記録されず、件数は 1 のまま |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-2 | **[呼び出し元への影響]** |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 例外が呼び出し元に伝わらない（record が普通に戻る） |  |  |  |  | ◯ | ◯ | ◯ |  | ◯ |
| OU | OU-3 | **[ログの出力]** |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 「監査イベントの記録に失敗しました」を含む |  |  |  |  | ◯ |  | ◯ |  |  |
| OU | OU-3.2 | └ 失敗のログの行に auditEventType=BUSINESS_ROW_UPDATED・primaryKeyColumnCount=2・keyTruncated=true・exceptionType を含む |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.3 | └ 失敗のログの行に主キーの値・detail・exception（例外の本体）を含まない |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.4 | └ primaryKeyColumnCount・keyTruncated を出さない |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-3.5 | └ ERROR の行はちょうど1件で、その行に「監査イベントの記録に失敗しました」・auditEventType=ROLE_CREATED・exceptionType を含む |  |  |  |  | ◯ |  |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `recordsSystemEventWithSystemSourceIp` — システムのイベントは送信元 IP を system にして記録する
- C02: `recordsAfterCommitOnly（確定）` — 確定の後にだけ記録する
- C03: `recordsAfterCommitOnly（巻き戻し）` — 巻き戻したら記録しない
- C04: `truncatesAttackerControlledValuesByCodePoints` — 外から来る値をコードポイントで切り詰める
- C05: `failureDoesNotPropagateAndLogsOneError` — 書き込みの失敗は伝えず ERROR を出す
- C06: `businessRowFailureLogsKeySummaryWithoutValuesOrCause` — 業務行の失敗ログは主キーの要約だけで値・例外の本体を出さない
- C07: `nonBusinessFailureDoesNotLogKeySummary` — 業務行以外の失敗ログには主キーの要約が無い
- C08: `detailAcceptsUpTo16384Characters`（16,384 文字）— detail の上限ちょうどは記録する
- C09: `detailAcceptsUpTo16384Characters`（16,385 文字）— 上限を1つ超えると記録できない

## 3. 変換メモ・抜け漏れ/要確認事項

- `recordsAfterCommitOnly` は確定と巻き戻しの2つの場合を2列に分けた。巻き戻しの列（C03）は前段の確定で 1 件になった状態を引き継ぎ、その件数が変わらないことで確かめている。
- OU-2.1（例外が伝わらない）は assert ではなく、record の呼び出しの後の文が実行されること（例外で抜けないこと）で暗に確かめている。
- `failureDoesNotPropagateAndLogsOneError` は、もとは ERROR のログが1件だけであること（件数）を見ていなかった。出力の中の `"level":"ERROR"` の行がちょうど1件で、その行が監査の記録の失敗であることを確かめるように直した（OU-3.5）。
- 直した: C05・C07 の書き込みの失敗は detail の上限を超えることで起こしているが、上限の値そのものを確かめていなかった。`detailAcceptsUpTo16384Characters`（C08・C09）を足し、16,384 文字は記録でき 16,385 文字は記録できないことを確かめる（`02-errors-security.md` の SEC-020「`detail` は 16,384 文字（UTF-16 の単位）まで」、`09-internal-db.md` の IDB-012 の `detail VARCHAR(16384)`）。C08・C09 は1つのテストの2段（C09 は C08 の行がある状態を引き継ぐ）。
- C07 に、行が 0 件であること（OU-1.11）と失敗のログが出ること（OU-3.1）の確かめを足した。
- 未網羅: HTTP の要求の中での記録（送信元 IP・User-Agent・traceId の取り込み）、User-Agent の切り詰め、`recordNow`、200 ミリ秒を超えたときの WARN。
