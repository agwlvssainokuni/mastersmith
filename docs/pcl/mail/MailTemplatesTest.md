# MailTemplatesTest

- 対象: `backend/src/test/java/cherry/mastersmith/mail/MailTemplatesTest.java`
- 種別: 単体テスト（クラスパスの `mail/templates/*.html` を読み込む、または中身を直接渡す）
- 対象クラス: `MailTemplates`、`MailService`（`subject`）
- 仕様メモ: メールのテンプレート（USR-028）。起動のときに `classpath:mail/templates/` のすべてを読み込んで Mustache で準備し、誤りがあれば起動を止める（`IllegalStateException`）。テンプレートの一覧（規範）は `invitation`（差し込む値は `registrationUrl`・`validityHours`）で、言語は `ja`・`en` の両方が必要。差し込む値は HTML のエスケープをする。ライセンスの見出しは Mustache の注釈 `{{! ... }}` なので描いた本文には出ない。件名は描いた本文の最初の `<title>` から作る（`MailService.subject`）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[テンプレートの元]** | | | | | |
| IN | IN-1.1 | └ クラスパスの置き場から読み込む（`load`） | ◯ | ◯ | ◯ | | |
| IN | IN-1.2 | └ `invitation_ja.html` だけを渡す（`en` が無い） | | | | ◯ | |
| IN | IN-1.3 | └ `invitation_ja.html` に Mustache の構文の誤り（閉じていない `{{#a}}`）がある | | | | | ◯ |
| IN | IN-2 | **[描く]** | | | | | |
| IN | IN-2.1 | └ 描かずに準備したテンプレートの名前を見る | ◯ | | | | |
| IN | IN-2.2 | └ `invitation`・`ja` を、URL と有効時間 `24` で描く | | ◯ | | | |
| IN | IN-2.3 | └ `invitation`・`en` を、HTML の特別な文字（`<x>&"`）を含む値と有効時間 `48` で描く | | | ◯ | | |
| OU | OU-1 | **[準備の結果]** | | | | | |
| OU | OU-1.1 | └ 名前は `invitation_ja`・`invitation_en` の順のちょうど2つ | ◯ | | | | |
| OU | OU-1.2 | └ `IllegalStateException` で準備を止める | | | | ◯ | ◯ |
| OU | OU-1.3 | └ 文が `mail template is missing: invitation_en.html`（足りないファイルの名前） |  |  |  | ◯ |  |
| OU | OU-1.4 | └ 文が `mail template has a syntax error: invitation_ja.html`（誤りのあるファイルの名前） |  |  |  |  | ◯ |
| OU | OU-2 | **[描いた本文]** | | | | | |
| OU | OU-2.1 | └ 件名は `MasterSmith への招待` | | ◯ | | | |
| OU | OU-2.2 | └ 件名は `Invitation to MasterSmith` | | | ◯ | | |
| OU | OU-2.3 | └ 差し込みの印 `{{` とライセンスの見出し（`Licensed under`）が残らない | | ◯ | | | |
| OU | OU-2.4 | └ `<a href="{URL}">` のリンクと `このリンクは 24 時間有効です。` を含む | | ◯ | | | |
| OU | OU-2.5 | └ URL が本文にちょうど2回出る | | ◯ | | | |
| OU | OU-2.6 | └ 特別な文字はエスケープされ（`&lt;x&gt;&amp;&quot;`）、`<x>` のまま出ない | | | ◯ | | |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `rendersBothLanguagesWithEscaping（読み込んだ名前）` — 置き場の2言語のテンプレートを準備する
- C02: `rendersBothLanguagesWithEscaping（ja を描く）` — 日本語の件名・本文・差し込みの値
- C03: `rendersBothLanguagesWithEscaping（en を描く・エスケープ）` — 英語の件名と、差し込む値の HTML のエスケープ
- C04: `failsWhenALanguageIsMissing` — 言語のそろわないテンプレートでは準備を止める
- C05: `failsOnSyntaxError` — 構文の誤りのあるテンプレートでは準備を止める

## 3. 変換メモ・抜け漏れ/要確認事項

- `rendersBothLanguagesWithEscaping` は、読み込み・日本語を描く・英語を描くの独立した3つの確認なので3列に分けた。
- C02 の「URL が2回」は `split(...)` の結果の数が3であることを根拠にした（テンプレートではリンクの `href` と本文の両方に URL を出す）。
- C04・C05 は、もとは例外の型だけを確かめていた。例外の文（足りない・誤りのあるファイルの名前を含む）の確かめを足した（OU-1.3・OU-1.4）。
- 置き場にカタログに無いテンプレートや名前の形の違うファイルがある場合（`load` の誤り）、カタログに無いテンプレートを `render` した場合（`IllegalArgumentException`）は確かめていない。
- 英語の本文の有効時間の文（`This link is valid for 48 hours.`）は確かめていない。
