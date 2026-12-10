# LoginLockIT

- 対象: `backend/src/test/java/cherry/mastersmith/auth/LoginLockIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`: Spring Boot をランダムポートで起動し、組み込み H2（メモリ）と実際の HTTP でログインする。時計は `MutableClock` に差し替え）
- 対象クラス: `cherry.mastersmith.auth.LoginService`・`LoginAttemptRepository`
- 仕様メモ: ログインの連続失敗とロック（AUTH-070〜075）。ロック中の失敗の応答はほかの失敗と同じ 401 `AUTHENTICATION_FAILED`（AUTH-022・AUTH-075）。パスワード違いを閾値（既定 5 回）続けるとロックし、ロックの間（既定 30 分）は正しいパスワードでも失敗（理由 `ACCOUNT_LOCKED`）。ロックの期限ちょうどで解け、成功すると数を 0 に戻す。状態は `login_attempt_states`（`subject_id`・`consecutive_failures`・`locked_until`）。未登録のメールアドレスは負の `subject_id` の行で扱い、誰もロックしない。停止中の利用者の失敗は数えない。補助: `login(email, password)` はログインの状態コードを返す、`state(userId)` は状態の行、`lastReason(email)` はそのメールアドレスの最後の監査の失敗理由。各テストの前後で時計を実時刻に戻す。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[利用者]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ 登録済み・停止なし | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  | ◯ | ◯ |
| IN | IN-1.2 | └ 未登録 |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.3 | └ 停止中 |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-1.4 | └ `login_attempt_states` の行を消してある |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[試す前の状態]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 連続失敗 0（作ったばかり） | ◯ |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2.2 | └ 連続失敗 4（閾値の1つ手前） |  | ◯ |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ ロック中（ロックの開始から 30 分 − 1 秒） |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ ロックの開始から 30 分ちょうど |  |  |  | ◯ | ◯ |  |  |  |  |  |
| IN | IN-2.5 | └ 連続失敗 3 |  |  |  |  |  |  |  | ◯ | ◯ |  |
| IN | IN-3 | **[入力するパスワード]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 誤りを1回 |  | ◯ |  |  | ◯ |  |  | ◯ |  | ◯ |
| IN | IN-3.2 | └ 誤りを4回続ける | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 誤りを10回続ける |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.4 | └ 正しい |  |  | ◯ | ◯ |  | ◯ |  |  | ◯ |  |
| IN | IN-3.5 | └ 正しいで成功した後に、誤りを4回続ける |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-1 | **[応答]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 401（毎回） | ◯ | ◯ | ◯ |  | ◯ |  | ◯ | ◯ |  | ◯ |
| OU | OU-1.2 | └ 200 |  |  |  | ◯ |  | ◯ |  |  | ◯ |  |
| OU | OU-1.3 | └ 本文の `code` が `AUTHENTICATION_FAILED`・`Set-Cookie` なし |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 本文が、パスワードの誤り（C02 の応答）と `instance`・`traceId` を除いて同じ |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2 | **[`login_attempt_states`]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ `consecutive_failures` が 4 | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ `consecutive_failures` が 5 のまま（ロック中の失敗は数えない） |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-2.3 | └ `consecutive_failures` が 0 |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-2.4 | └ `consecutive_failures` が 1（1 から数え直す／行を作り直す） |  |  |  |  | ◯ |  |  |  |  | ◯ |
| OU | OU-2.5 | └ `consecutive_failures` が 3 のまま（停止中の失敗は数えない） |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.6 | └ `locked_until` が空（ロックしない・解けた） | ◯ |  |  | ◯ | ◯ | ◯ |  |  |  |  |
| OU | OU-2.7 | └ `locked_until` が入る（ロックする） |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-2.8 | └ 負の `subject_id` の行に失敗の数もロックも無い |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3 | **[監査]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 最後の失敗理由が `PASSWORD_MISMATCH` |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 最後の失敗理由が `ACCOUNT_LOCKED` |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-3.3 | └ 入力したメールアドレスの監査が 10 件 |  |  |  |  |  |  | ◯ |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `locksAfterThresholdAndUnlocksAfterDuration`（4 回の失敗）— まだロックしない
- C02: `locksAfterThresholdAndUnlocksAfterDuration`（5 回目の失敗）— ロックする、理由は `PASSWORD_MISMATCH`
- C03: `locksAfterThresholdAndUnlocksAfterDuration`（期限の 1 秒前に正しいパスワード）— 401・`AUTHENTICATION_FAILED`（パスワードの誤りと同じ本文）・監査は `ACCOUNT_LOCKED`、数は 5 のまま
- C04: `locksAfterThresholdAndUnlocksAfterDuration`（期限ちょうどに正しいパスワード）— 200、数とロックが戻る
- C05: `wrongPasswordRightAfterUnlockCountsFromOne` — ロックが解けた直後の失敗は 1 から数える
- C06: `successResetsCount` — 4 回失敗・成功・4 回失敗でもロックしない
- C07: `unknownEmailNeverLocksAnyone` — 未登録を 10 回失敗しても負の行はロックされず、監査は 10 件
- C08: `suspendedUserFailuresDoNotChangeCount`（停止中の失敗）— 数は 3 のまま
- C09: `suspendedUserFailuresDoNotChangeCount`（停止を解いて正しいパスワード）— 200
- C10: `missingAttemptRowIsCreatedOnLogin` — 状態の行が無くても失敗で行を作り、数は 1

## 3. 変換メモ・抜け漏れ/要確認事項

- C01〜C04 は1つのテストの一連のシナリオ（前の段の状態を引き継ぐ）で、段ごとに列を分けた。C08/C09 も同じ。
- C06 は失敗・成功・失敗の一連の操作で、ロックしないこと（`locked_until` が空）だけを確かめる。成功の直後に数が 0 になったことは直接は確かめていない。
- C09 は、停止中の失敗を数えなかったため（3 回のまま）正しいパスワードで 200 になることの確認。
- C05 はロックの期限ちょうどでの誤りの扱い。ロックの解けた後の誤りで再びロックに向けて 1 から数える。
- 直した: C03 で、ロック中の失敗の応答が `AUTHENTICATION_FAILED`・`Set-Cookie` なしで、本文が C02（パスワードの誤り）と `instance`・`traceId` を除いて同じことを確かめる（`03-auth.md` の AUTH-022・AUTH-075。理由によらず同じ応答で、理由は監査にだけ残す）。
- C07 の負の `subject_id` の行の確認は、ほかのテストの未登録のメールアドレスの行も含めた全体の数（0 件）で見ている。
- 閾値・ロックの長さを設定で変えた場合は確かめていない（既定の 5 回・30 分だけ）。
