# InvitationApiIT

- 対象: `backend/src/test/java/cherry/mastersmith/invitation/InvitationApiIT.java`
- 種別: 結合テスト（`@WebIntegrationTest`：Spring Boot をランダムポートで起動し、組み込み H2（メモリ）に実 HTTP で API を呼ぶ。GreenMail のテスト用 SMTP を立て、ベース URL `https://app.example.com/` を設定。時計は `MutableClock` で進める）
- 対象クラス: `cherry.mastersmith.invitation.InvitationController`・`InvitationService`・`RegistrationService`・`InvitationCleanup`・`InvitationTokens`
- 仕様メモ: 管理者による招待の作成・再送・取り消し・一覧（USR-012〜015・USR-019）、招待のメール（URL は `{ベース URL}/register#token=…`、USR-018。トークンは 43 文字、USR-017）、招待のリンクの確かめと登録の完了（USR-021〜024）、招待の定期の削除（USR-020。終わった招待は保持期間 90 日を過ぎたら消す）。メールアドレスは前後の空白を除き小文字にして扱う。登録済みのメールアドレス・未完了の招待があるメールアドレスへは招待できず、期限切れの招待は新しい招待で置き換え（REPLACED）。再送はトークンを作り直し古いトークンを無効にする。登録の完了は入力の検証をリンクの確認より先に行い、リンクが使えない理由（使用済み・期限切れ・取り消し・見つからない・登録済み）は応答では区別せず 404（`REGISTRATION_LINK_INVALID`）で、監査 `REGISTRATION_FAILED` の failure_reason にだけ残す。有効期間は既定の 24 時間。各テストの前に表示名「招待 太郎」の管理者を作ってログイン。補助：`invite`（招待の作成）、`lastToken`（最後に届いたメールの本文からトークンを取り出す）、`completeBody`（表示名「 新 規 」・言語 en・theme dark・fontSize lg の登録の本文）、`lastRegistrationFailure`（最新の REGISTRATION_FAILED の failure_reason）、`assertProblem`（誤りの応答の状態コードと code を両方確かめる）、`auditCount`（その招待・その管理者の成功の監査の件数）。

## 1. マトリクス型PCL

### 1-1. 招待の作成・登録の完了・重複・期限切れ

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ ベース URL・SMTP 設定済みで、表示名「招待 太郎」の管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ そのメールアドレスに未完了の招待がある |  | ◯ | ◯ |  |  |  |  | ◯ |  |  |
| IN | IN-1.3 | └ その招待で登録を完了済み |  |  |  | ◯ | ◯ |  |  |  |  |  |
| IN | IN-1.4 | └ 同じメールアドレスの利用者が登録済み |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-1.5 | └ 招待から 24 時間たった（期限切れ） |  |  |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-1.6 | └ 期限切れの招待を新しい招待で置き換え済み |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-2 | **[招待の作成（POST /api/admin/invitations）]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 前後に空白があり大文字のメールアドレス・言語 en | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ メールアドレスが空・言語 fr |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ 登録済みの利用者のメールアドレス |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.4 | └ 未完了の招待があるメールアドレス |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.5 | └ 期限切れの招待があるメールアドレス |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3 | **[登録の API（未認証）]** |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 招待のトークンでリンクの確かめを2回 |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 招待のトークンで登録を完了 |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 使用済みのトークンで登録を完了 |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3.4 | └ 置き換えられた古いトークンで登録を完了 |  |  |  |  |  |  |  |  |  | ◯ |
| IN | IN-4 | 招待の一覧（GET /api/admin/invitations） |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-1 | **[作成の結果]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 201 を返す | ◯ |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.2 | └ 応答の項目がちょうど invitationId・email・language・invitedBy・invitedAt・expiresAt・sendResult・expired の順 | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ email が前後の空白を除き小文字にした値 | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ sendResult が SENT・invitedBy が招待者の表示名 | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 応答の本文に token を含まない | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.6 | └ 監査 INVITATION_ISSUED がその招待・その管理者で1件 | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.7 | └ 新しい invitationId は古い招待のものと違う |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-1.8 | └ 古い招待の state が REPLACED |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-2 | **[招待のメール]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 件名が "Invitation to MasterSmith"（言語 en） | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ 本文に https://app.example.com/register#token= を含む（ベース URL の末尾の / を除く） | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-3 | **[作成の誤り]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 400・code `VALIDATION_FAILED`・fieldErrors が email REQUIRED と language INVALID_VALUE の2件 |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-3.2 | └ 409・code `INVITATION_EMAIL_REGISTERED` |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.3 | └ 409・code `INVITATION_ALREADY_PENDING`・既存の invitationId・page 1 |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-4 | **[登録の結果]** |  |  |  |  |  |  |  |  |  |  |
| OU | OU-4.1 | └ 確かめは2回とも 200 で、email と language en を返す |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-4.2 | └ 204 を返す |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-4.3 | └ users の行：表示名が前後の空白を除いた「新 規」・管理者でない・theme dark |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-4.4 | └ 登録したパスワードでログインでき 200 |  |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-4.5 | └ 404 を返す |  |  |  | ◯ |  |  |  |  |  | ◯ |
| OU | OU-4.6 | └ code `REGISTRATION_LINK_INVALID` |  |  |  | ◯ |  |  |  |  |  | ◯ |
| OU | OU-4.7 | └ 最新の REGISTRATION_FAILED の failure_reason が INVITATION_ALREADY_USED |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-4.8 | └ 最新の REGISTRATION_FAILED の failure_reason が INVITATION_EXPIRED |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-5 | 招待の一覧に、完了した招待のメールアドレスを含まない |  |  |  |  | ◯ |  |  |  |  |  |

### 1-2. 再送・取り消し・登録の完了の拒否

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C11 | C12 | C13 | C14 | C15 | C16 | C17 | C18 | C19 | C20 | C21 | C22 | C23 | C24 | C25 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ ベース URL・SMTP 設定済みで、管理者でログイン | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  | ◯ | ◯ |
| IN | IN-1.2 | └ 招待済み（トークン t1） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  | ◯ | ◯ |
| IN | IN-1.3 | └ 再送済み（t1 → t2） |  | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ 取り消し済み |  |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 招待の後に同じメールアドレスの利用者が登録された |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2 | **[招待の操作（管理者）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 再送 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.2 | └ 取り消し |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.3 | └ 取り消し済みの招待を取り消し |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.4 | └ 取り消し済みの招待を再送 |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-2.5 | └ 存在しない ID（999999）を再送 |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-2.6 | └ 数字でない ID（abc）を再送 |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-3 | **[登録の API（未認証）]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 古いトークン t1 で確かめ |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.2 | └ 新しいトークン t2 で確かめ |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-3.3 | └ 取り消された招待のトークン t2 で完了 |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-3.4 | └ 形式の違うトークン "x"・短いパスワード・確認の不一致・theme auto で完了 |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-3.5 | └ 42 文字のトークンで完了 |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-3.6 | └ 43 文字の存在しないトークンで完了 |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-3.7 | └ GET で確かめを呼ぶ |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-3.8 | └ 招待のトークンで完了 |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-3.9 | └ 同じトークンで同時に2回完了 |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[招待の操作の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 200・invitedBy が招待者の表示名 | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 新しいメールのトークン t2 が t1 と違う | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ 204 を返す |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.4 | └ 404・code `INVITATION_NOT_FOUND` |  |  |  |  | ◯ | ◯ |  | ◯ |  |  |  |  |  |  |  |
| OU | OU-1.5 | └ 400・code `VALIDATION_FAILED` |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |
| OU | OU-1.6 | └ 監査 `INVITATION_RESENT`（その招待・その管理者・SUCCESS）が1件 | ◯ |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.7 | └ 監査 `INVITATION_CANCELLED`（その招待・その管理者・SUCCESS）が1件 |  |  |  | ◯ | ◯ | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-2 | **[登録の API の結果]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 200 を返す |  |  | ◯ |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.2 | └ 404・code `REGISTRATION_LINK_INVALID` |  | ◯ |  |  |  |  | ◯ |  |  |  | ◯ | ◯ |  | ◯ |  |
| OU | OU-2.3 | └ 400・code `VALIDATION_FAILED`・fieldErrors が password TOO_SHORT・passwordConfirmation MISMATCH・theme INVALID_VALUE の3件（token の誤りは含まない） |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |  |  |
| OU | OU-2.4 | └ 401 を返す |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.5 | └ 204 と 404 が1つずつ・404 の側の code が `REGISTRATION_LINK_INVALID` |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-3 | **[監査・内部DB]** |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ 最新の REGISTRATION_FAILED の failure_reason が INVITATION_CANCELLED |  |  |  |  |  |  | ◯ |  |  |  |  |  |  |  |  |
| OU | OU-3.2 | └ 最新の REGISTRATION_FAILED の failure_reason が INVITATION_NOT_FOUND |  |  |  |  |  |  |  |  |  |  | ◯ | ◯ |  |  |  |
| OU | OU-3.3 | └ 最新の REGISTRATION_FAILED の target_invitation_id が null |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-3.4 | └ 最新の REGISTRATION_FAILED の failure_reason が EMAIL_ALREADY_REGISTERED |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3.5 | └ そのメールアドレスの users の行は1件だけ |  |  |  |  |  |  |  |  |  |  |  |  |  |  | ◯ |

### 1-3. 一覧のページ分けと定期の削除

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C26 | C27 | C28 | C29 | C30 | C31 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |  |  |
| IN | IN-1.1 | └ 管理者でログインし、招待を全部消した状態から始める | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 未完了の招待が 21 件 | ◯ | ◯ | ◯ | ◯ |  |  |
| IN | IN-1.3 | └ 招待1件を作って取り消し済み |  |  |  |  | ◯ | ◯ |
| IN | IN-2 | **[操作]** |  |  |  |  |  |  |
| IN | IN-2.1 | └ 一覧 page=1 | ◯ |  |  |  |  |  |
| IN | IN-2.2 | └ 一覧 page=2 |  | ◯ |  |  |  |  |
| IN | IN-2.3 | └ 一覧 page=3 |  |  | ◯ |  |  |  |
| IN | IN-2.4 | └ 最も古い招待のメールアドレスにもう一度招待 |  |  |  | ◯ |  |  |
| IN | IN-2.5 | └ 取り消しから 90 日－1 秒後に定期の削除 |  |  |  |  | ◯ |  |
| IN | IN-2.6 | └ さらに 1 秒後（ちょうど 90 日）に定期の削除 |  |  |  |  |  | ◯ |
| OU | OU-1 | **[一覧]** |  |  |  |  |  |  |
| OU | OU-1.1 | └ items 20 件・total 21・invitationEnabled true・unavailableReasons 0 件 | ◯ |  |  |  |  |  |
| OU | OU-1.2 | └ items 1 件 |  | ◯ |  |  |  |  |
| OU | OU-1.3 | └ items 0 件 |  |  | ◯ |  |  |  |
| OU | OU-1.4 | └ 重複の応答の page が 2 |  |  |  | ◯ |  |  |
| OU | OU-2 | **[定期の削除]** |  |  |  |  |  |  |
| OU | OU-2.1 | └ deleted が 0 |  |  |  |  | ◯ |  |
| OU | OU-2.2 | └ ended が 1 |  |  |  |  |  | ◯ |

### 1-4. 管理者でない者の拒否

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C32 | C33 | C34 | C35 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[前提]** |  |  |  |  |
| IN | IN-1.1 | └ ベース URL・SMTP 設定済み。管理者でない利用者でログインし、管理者が作った未完了の招待が1件ある | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[管理者でない者の要求]** |  |  |  |  |
| IN | IN-2.1 | └ 招待の作成 | ◯ |  |  |  |
| IN | IN-2.2 | └ 招待の一覧 |  | ◯ |  |  |
| IN | IN-2.3 | └ その招待の再送 |  |  | ◯ |  |
| IN | IN-2.4 | └ その招待の取り消し |  |  |  | ◯ |
| OU | OU-1 | **[結果]** |  |  |  |  |
| OU | OU-1.1 | └ 403・code `ACCESS_DENIED` | ◯ | ◯ | ◯ | ◯ |
| OU | OU-1.2 | └ 作成しようとしたメールアドレスの招待の行が無い | ◯ |  |  |  |
| OU | OU-1.3 | └ その招待の state が PENDING のまま |  |  | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `invitesAndCompletesRegistration`（招待の作成・メール・監査）— 正規化・応答の形・メール
- C02: `invitesAndCompletesRegistration`（確かめの2回の繰り返し）— 確かめは何度でもできる
- C03: `invitesAndCompletesRegistration`（登録の完了・利用者の行・ログイン）— 登録できる
- C04: `invitesAndCompletesRegistration`（使用済みのトークンで再完了）— 404・REGISTRATION_LINK_INVALID と INVITATION_ALREADY_USED
- C05: `invitesAndCompletesRegistration`（完了後の一覧）— 完了した招待は一覧に出ない
- C06: `validatesAndRejectsDuplicates`（空のメール・fr）— 400・VALIDATION_FAILED と入力誤り2件
- C07: `validatesAndRejectsDuplicates`（登録済みのメール）— 409・INVITATION_EMAIL_REGISTERED
- C08: `validatesAndRejectsDuplicates`（未完了の招待があるメール）— 409 と既存の招待の位置
- C09: `replacesExpiredInvitation`（期限切れ後の招待）— 置き換え
- C10: `replacesExpiredInvitation`（古いトークンで完了）— 404・REGISTRATION_LINK_INVALID と INVITATION_EXPIRED
- C11: `resendReplacesTokenAndCancelEnds`（再送）— 200 と新しいトークン、監査 INVITATION_RESENT
- C12: `resendReplacesTokenAndCancelEnds`（t1 の確かめ）— 404・REGISTRATION_LINK_INVALID
- C13: `resendReplacesTokenAndCancelEnds`（t2 の確かめ）— 200
- C14: `resendReplacesTokenAndCancelEnds`（取り消し）— 204、監査 INVITATION_CANCELLED
- C15: `resendReplacesTokenAndCancelEnds`（再取り消し）— 404・INVITATION_NOT_FOUND、監査は増えない
- C16: `resendReplacesTokenAndCancelEnds`（取り消し後の再送）— 404・INVITATION_NOT_FOUND、監査は増えない
- C17: `resendReplacesTokenAndCancelEnds`（取り消し後の完了）— 404・REGISTRATION_LINK_INVALID と INVITATION_CANCELLED
- C18: `resendReplacesTokenAndCancelEnds`（存在しない ID の再送）— 404・INVITATION_NOT_FOUND
- C19: `resendReplacesTokenAndCancelEnds`（ID abc の再送）— 400・VALIDATION_FAILED
- C20: `completeValidatesBeforeLinkAndRejectsBadTokens`（入力誤り）— リンクより先に入力を検証
- C21: `completeValidatesBeforeLinkAndRejectsBadTokens`（42 文字のトークン）— 404・REGISTRATION_LINK_INVALID と INVITATION_NOT_FOUND
- C22: `completeValidatesBeforeLinkAndRejectsBadTokens`（43 文字の存在しないトークン）— 404・REGISTRATION_LINK_INVALID と INVITATION_NOT_FOUND、監査に招待 ID なし
- C23: `completeValidatesBeforeLinkAndRejectsBadTokens`（GET で確かめ）— 401
- C24: `emailRegisteredAfterInvitationIsRejected` — 招待後に登録されたメールは完了できない（404・REGISTRATION_LINK_INVALID）
- C25: `concurrentCompletionCreatesOneUser` — 同時の完了で利用者は1人だけ、負けた側は REGISTRATION_LINK_INVALID
- C32: `rejectsNonAdmin`（作成）— 403・ACCESS_DENIED、招待は作られない
- C33: `rejectsNonAdmin`（一覧）— 403・ACCESS_DENIED
- C34: `rejectsNonAdmin`（再送）— 403・ACCESS_DENIED、招待は PENDING のまま
- C35: `rejectsNonAdmin`（取り消し）— 403・ACCESS_DENIED、招待は PENDING のまま
- C26: `listsPendingInvitationsWithPaging`（page=1）— 20 件と合計・招待を使える
- C27: `listsPendingInvitationsWithPaging`（page=2）— 1 件
- C28: `listsPendingInvitationsWithPaging`（page=3）— 0 件
- C29: `listsPendingInvitationsWithPaging`（最も古い招待の重複）— page 2
- C30: `cleanupDeletesOldInvitations`（90 日－1 秒）— まだ消さない
- C31: `cleanupDeletesOldInvitations`（90 日）— 終わった招待を消す

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 10 ／ 列 35。各メソッドは状態を引き継ぐ一連のシナリオだが、assert のまとまりごとに列に分け、引き継ぐ状態は IN の「前提」行で表した。35 列あるので表を4つに分けた（C32〜C35 は後から足したテスト `rejectsNonAdmin` のため、表 1-4 に置いた）。
- C02 は確かめを2回繰り返すループだが、同じ IN/OU なので1列にまとめた。C25 は2つの並行の要求を1列として扱った。
- C10 の古い招待は C09 で state REPLACED になっていて、監査の理由は INVITATION_EXPIRED。仕様どおり（`04-users.md` の USR-023 の表「`INVITATION_EXPIRED`: 招待が `REPLACED`、または `PENDING` で今が有効期限以後」。応答は理由によらず同じ 404 `REGISTRATION_LINK_INVALID`）。テストにもその旨のコメントを足した。
- 再送ではトークンを同じ行の中で作り直すため、再送前のトークン t1（C12）は「見つからない」扱いになる（state は PENDING のまま）。C12 の監査の理由は確かめていない。
- OU-1.6・OU-1.7 の監査の件数は、C16（取り消し後の再送の失敗）の後にまとめて確かめ直しており、失敗した取り消し・再送が監査を残さないことの根拠にした。
- C29 の page 2 は、一覧が新しい順に並び最も古い招待が2ページ目にあることを示すと読めるが、一覧の並び順そのものは確かめていない。
- C30・C31 は取り消した招待（終わった招待）だけを扱い、`expiredPending`（期限切れのまま残った未完了の招待）の削除は確かめていない。C31 は ended だけで、行が実際に消えたことは確かめていない。
- 直した: 誤りの応答で状態コードか code の片方しか見ていなかった列（C06・C07・C10・C12・C15〜C19・C21・C22・C24・C25）は両方を確かめる。C22 の failure_reason（INVITATION_NOT_FOUND）、再送（C11）・取り消し（C14）の監査、管理者でない利用者による招待の API の拒否（C32〜C35）を足した。
- C13・C23 は状態コードだけ。言語 ja の招待のメールの件名・本文は確かめていない。
- `listsPendingInvitationsWithPaging`・`cleanupDeletesOldInvitations` は始めに招待を全部消す（`DELETE FROM invitations`）。このクラスは独自の設定（`@TestPropertySource`）で別の Spring の文脈・別の内部DB を使うため、ほかのクラスには影響しないが、同じクラスの中の後のテストには影響しうる（今の確かめはどれも自分で作った招待を使う）。
- C20 で displayName "a" は誤りにならない（1 文字で通る）と読めるが、表示名の検証そのものは確かめていない。
