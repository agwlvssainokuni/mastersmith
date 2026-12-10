# InvitationSettingsTest

- 対象: `backend/src/test/java/cherry/mastersmith/invitation/InvitationSettingsTest.java`
- 種別: 単体テスト（Spring を起こさず `InvitationSettings` を直接作る）
- 対象クラス: `cherry.mastersmith.invitation.InvitationSettings`
- 仕様メモ: 招待の設定の検証と、招待を使える設定かの判定（USR-016・USR-020）。起動時に1回だけ判定する。有効期間（validity）は1時間以上の整数時間、保持期間（retention）は1日以上の整数日で、外れれば設定名（MASTERSMITH_INVITATION_VALIDITY／_RETENTION）を含む `IllegalStateException` で起動を止める。ベース URL の「使える値」（USR-016）は http/https でホストがあり、クエリ・フラグメント・利用者情報を含まないもので、末尾の / を除いて使う。使えなければ null。招待を使えない理由は BASE_URL_NOT_CONFIGURED → SMTP_NOT_CONFIGURED の順に並べる。補助：テスト内の `settings`（ベース URL なし・メールの設定なしで作る）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[usableBaseUrl に渡す値]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ https で末尾に / が1つ | ◯ |  |  |  |  |  |  |  |  |  |  |
| IN | IN-1.2 | └ https でパス付き・末尾に / が2つ |  | ◯ |  |  |  |  |  |  |  |  |  |
| IN | IN-1.3 | └ ftp のスキーム |  |  | ◯ |  |  |  |  |  |  |  |  |
| IN | IN-1.4 | └ クエリ付き（?a=1） |  |  |  | ◯ |  |  |  |  |  |  |  |
| IN | IN-1.5 | └ 利用者情報付き（user@） |  |  |  |  | ◯ |  |  |  |  |  |  |
| IN | IN-1.6 | └ 空文字 |  |  |  |  |  | ◯ |  |  |  |  |  |
| IN | IN-2 | **[招待の設定（ベース URL なし・メールの設定なし）]** |  |  |  |  |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 有効期間 48 時間・保持期間 90 日 |  |  |  |  |  |  | ◯ |  |  |  |  |
| IN | IN-2.2 | └ 有効期間 90 分（整数時間でない）・保持期間 90 日 |  |  |  |  |  |  |  | ◯ |  |  |  |
| IN | IN-2.3 | └ 有効期間 24 時間・保持期間 36 時間（整数日でない） |  |  |  |  |  |  |  |  | ◯ |  |  |
| IN | IN-2.4 | └ 有効期間 0・保持期間 1 日 |  |  |  |  |  |  |  |  |  | ◯ |  |
| IN | IN-2.5 | └ 有効期間 24 時間・保持期間 90 日 |  |  |  |  |  |  |  |  |  |  | ◯ |
| OU | OU-1 | **[使える値]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ 末尾の / を除いた URL（https://app.example.com） | ◯ |  |  |  |  |  |  |  |  |  |  |
| OU | OU-1.2 | └ 末尾の / を全部除いた URL（https://example.com/mastersmith） |  | ◯ |  |  |  |  |  |  |  |  |  |
| OU | OU-1.3 | └ null（使えない） |  |  | ◯ | ◯ | ◯ | ◯ |  |  |  |  |  |
| OU | OU-2 | **[設定の検証]** |  |  |  |  |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 作れて validity が 48 時間 |  |  |  |  |  |  | ◯ |  |  |  |  |
| OU | OU-2.2 | └ 例外のメッセージに MASTERSMITH_INVITATION_VALIDITY を含む |  |  |  |  |  |  |  | ◯ |  |  |  |
| OU | OU-2.3 | └ 例外のメッセージに MASTERSMITH_INVITATION_RETENTION を含む |  |  |  |  |  |  |  |  | ◯ |  |  |
| OU | OU-2.4 | └ IllegalStateException |  |  |  |  |  |  |  |  |  | ◯ |  |
| OU | OU-3 | 招待を使えない理由がちょうど BASE_URL_NOT_CONFIGURED, SMTP_NOT_CONFIGURED の順 |  |  |  |  |  |  |  |  |  |  | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `usableBaseUrl`（1つ目）— 末尾の / を除く
- C02: `usableBaseUrl`（2つ目）— パスを残し末尾の / を全部除く
- C03: `usableBaseUrl`（3つ目）— http/https 以外は使えない
- C04: `usableBaseUrl`（4つ目）— クエリ付きは使えない
- C05: `usableBaseUrl`（5つ目）— 利用者情報付きは使えない
- C06: `usableBaseUrl`（6つ目）— 空は使えない
- C07: `validatesDurations`（1つ目）— 正しい期間
- C08: `validatesDurations`（2つ目）— 有効期間が整数時間でない
- C09: `validatesDurations`（3つ目）— 保持期間が整数日でない
- C10: `validatesDurations`（4つ目）— 有効期間が 0
- C11: `reasonsAreOrdered` — 使えない理由の並び

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッド 3 ／ 列 11。`usableBaseUrl`・`validatesDurations` の assert はそれぞれ独立した入力なので1つずつ列に分けた。
- C08 の 90 分は1時間以上だが整数時間でない場合で、1時間未満で整数でもない値の区別はしていない。C10 は例外の型だけで、メッセージ（VALIDITY か）は確かめていない。保持期間の誤りは C09（36 時間：1日以上だが整数日でない）だけで、1日未満の値は確かめていない。
- 有効期間・保持期間を指定しないとき（null）の既定値（24 時間・90 日）は確かめていない。
- フラグメント（#）付きの URL、http のスキーム、前後の空白の除去、ホストの無い URL は確かめていない。
- 使えない理由の判定は「両方とも設定なし」の場合だけで、片方だけ欠ける場合・両方そろって enabled になる場合は確かめていない。
