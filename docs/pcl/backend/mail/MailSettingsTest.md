# MailSettingsTest

- 対象: `backend/src/test/java/cherry/mastersmith/mail/MailSettingsTest.java`
- 種別: 単体テスト（`MailProperties`・`AppMailProperties` を直接作って判定する）
- 対象クラス: `MailSettings`
- 仕様メモ: メールの送信の設定の状態（USR-027）を起動のときに1回だけ判定する。`spring.mail.host` と `mastersmith.mail.from` がどちらも無ければ NOT_CONFIGURED。どちらかがあれば、誤りのある設定の名前を `invalidSettings` に並べ、1つでもあれば INVALID、無ければ CONFIGURED。誤りの判定: host が空、from が無い・改行を含む・正規化した形（小文字など）と違う・形が正しくない、from-name が改行を含む、username と password の片方だけ、port が 1〜65535 の外、protocol が `smtp`・`smtps` 以外、タイムアウトの設定が正の整数でない、暗号化なしで username と password を使う（`spring.mail.username` を誤りにする）。暗号化は `smtps`（または SSL の有効）なら SMTPS、`starttls.enable` と `starttls.required` の両方が true なら STARTTLS、それ以外は NONE。CONFIGURED のときはタイムアウトの既定 3000 ミリ秒・差出人名の既定 `MasterSmith` を補い、暗号化ありならサーバーの名前の確かめ（`ssl.checkserveridentity=true`）を付ける。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[送り先（host・port）]** | | | | | | | | | | | | |
| IN | IN-1.1 | └ host も port も設定しない | ◯ | | | | | | | | | | | |
| IN | IN-1.2 | └ host あり・port 1025 | | ◯ | ◯ | ◯ | ◯ | ◯ | | ◯ | ◯ | | | |
| IN | IN-1.3 | └ host あり・port 70000（範囲の外） | | | | | | | ◯ | | | | | |
| IN | IN-1.4 | └ host あり・port 587 | | | | | | | | | | ◯ | ◯ | |
| IN | IN-1.5 | └ host あり・port を設定しない | | | | | | | | | | | | ◯ |
| IN | IN-2 | **[protocol]** | | | | | | | | | | | | |
| IN | IN-2.1 | └ 設定しない（既定の `smtp`） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | | ◯ | ◯ | |
| IN | IN-2.2 | └ 空の文字列 | | | | | | | | | ◯ | | | |
| IN | IN-2.3 | └ `smtps` | | | | | | | | | | | | ◯ |
| IN | IN-3 | **[差出人（mastersmith.mail.from）]** | | | | | | | | | | | | |
| IN | IN-3.1 | └ 設定しない | ◯ | | | | | ◯ | | | | | | |
| IN | IN-3.2 | └ 正規化した形の正しいアドレス | | ◯ | ◯ | ◯ | | | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-3.3 | └ 大文字を含む（正規化した形と違う）アドレス | | | | | ◯ | | | | | | | |
| IN | IN-4 | **[認証情報]** | | | | | | | | | | | | |
| IN | IN-4.1 | └ username も password も無い | ◯ | ◯ | | | ◯ | ◯ | ◯ | ◯ | ◯ | | ◯ | ◯ |
| IN | IN-4.2 | └ username だけ | | | ◯ | | | | | | | | | |
| IN | IN-4.3 | └ username と password の両方 | | | | ◯ | | | | | | ◯ | | |
| IN | IN-5 | **[JavaMail の追加の設定（spring.mail.properties）]** | | | | | | | | | | | | |
| IN | IN-5.1 | └ 無し | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | | ◯ | | | ◯ |
| IN | IN-5.2 | └ `mail.smtp.connectiontimeout=0` | | | | | | | | ◯ | | | | |
| IN | IN-5.3 | └ `mail.smtp.starttls.enable=true` と `mail.smtp.starttls.required=true` | | | | | | | | | | ◯ | | |
| IN | IN-5.4 | └ `mail.smtp.starttls.enable=true` だけ | | | | | | | | | | | ◯ | |
| OU | OU-1 | **[状態（state）]** | | | | | | | | | | | | |
| OU | OU-1.1 | └ NOT_CONFIGURED | ◯ | | | | | | | | | | | |
| OU | OU-1.2 | └ CONFIGURED | | ◯ | | | | | | | | ◯ | | |
| OU | OU-1.3 | └ INVALID | | | | | | | | | ◯ | | | |
| OU | OU-2 | **[誤りのある設定（invalidSettings）]** | | | | | | | | | | | | |
| OU | OU-2.1 | └ 空 | ◯ | | | | | | | | | | | |
| OU | OU-2.2 | └ `spring.mail.password` だけ | | | ◯ | | | | | | | | | |
| OU | OU-2.3 | └ `spring.mail.username` だけ | | | | ◯ | | | | | | | | |
| OU | OU-2.4 | └ `mastersmith.mail.from` だけ | | | | | ◯ | ◯ | | | | | | |
| OU | OU-2.5 | └ `spring.mail.port` だけ | | | | | | | ◯ | | | | | |
| OU | OU-2.6 | └ `spring.mail.properties.mail.smtp.connectiontimeout` だけ | | | | | | | | ◯ | | | | |
| OU | OU-3 | **[暗号化（encryption）]** | | | | | | | | | | | | |
| OU | OU-3.1 | └ NONE | | ◯ | | | | | | | | | ◯ | |
| OU | OU-3.2 | └ STARTTLS | | | | | | | | | | ◯ | | |
| OU | OU-3.3 | └ SMTPS | | | | | | | | | | | | ◯ |
| OU | OU-4 | **[送信に使う値]** | | | | | | | | | | | | |
| OU | OU-4.1 | └ 差出人名は既定の `MasterSmith` | | ◯ | | | | | | | | | | |
| OU | OU-4.2 | └ `mail.smtp.connectiontimeout` は既定の `3000` | | ◯ | | | | | | | | | | |
| OU | OU-4.3 | └ `mail.smtp.ssl.checkserveridentity` は `true` | | | | | | | | | | ◯ | | |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `notConfiguredWhenNothingIsSet` — 何も設定しなければ未設定で、誤りは無い
- C02: `configuredWithHostPortAndFrom` — host・port・from があれば設定済みで、既定の値を補う
- C03: `invalidCases（username だけ）` — password が足りない
- C04: `invalidCases（暗号化なしで username と password）` — 平文での認証を誤りにする
- C05: `invalidCases（from が正規化した形と違う）` — 差出人の誤り
- C06: `invalidCases（from が無い）` — host だけでは差出人の誤り
- C07: `invalidCases（port 70000）` — port の範囲の誤り
- C08: `invalidCases（connectiontimeout=0）` — タイムアウトが正の整数でない
- C09: `invalidCases（protocol が空）` — 状態が INVALID
- C10: `classifiesEncryption（STARTTLS）` — STARTTLS の両方が true なら STARTTLS で、サーバーの名前を確かめる
- C11: `classifiesEncryption（starttls.enable だけ）` — required が無ければ NONE
- C12: `classifiesEncryption（smtps）` — protocol が smtps なら SMTPS

## 3. 変換メモ・抜け漏れ/要確認事項

- `invalidCases` は7つ、`classifiesEncryption` は3つの独立した設定の組を順に判定しているので、組ごとに列を分けた（C03〜C09、C10〜C12）。
- C09 は状態が INVALID であることだけを確かめ、`invalidSettings` の中身（実装では `spring.mail.protocol`）は確かめていない。C11・C12 は暗号化だけを確かめ、状態は確かめていない（C12 は username・password が無く、実装では CONFIGURED になる見込み）。
- C04 で、暗号化なしで username と password を両方設定した誤りを `spring.mail.username` で示すのは仕様どおり（`04-users.md` の USR-027 の AC「資格情報の両方を足し、暗号化なし → `INVALID`（項目 `spring.mail.username`）」）。テストにもその旨のコメントを足した。C03（username だけ → `spring.mail.password`）・C05・C06・C07・C08 の項目の名前も同じ AC の表にある。
- host が空白だけ・from-name の改行・from の形の誤り（`@` が無いなど）・`timeout`・`writetimeout` の誤り・`spring.mail.ssl.enabled` や `mail.smtps.ssl.enable` による SMTPS・SMTPS のときの `ssl.protocols` などは確かめていない。
- 誤りが複数重なるときの並び順は確かめていない（どの列も `containsExactly` で1つだけ）。
