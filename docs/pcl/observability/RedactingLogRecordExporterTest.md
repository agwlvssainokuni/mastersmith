# RedactingLogRecordExporterTest

- 対象: `backend/src/test/java/cherry/mastersmith/observability/RedactingLogRecordExporterTest.java`
- 種別: 単体テスト（OpenTelemetry の `InMemoryLogRecordExporter` を送り先にして、ログの記録を直接渡す）
- 対象クラス: `ObservabilityConfig`（`redactingLogRecordExporterPostProcessor`・`RedactingLogRecordExporter`）、`Sanitizers`（`logRecord`・`redactLogAttributes`）
- 仕様メモ: 外部へ送るログの個人に関する値を送る直前に伏せる（PLT-063・SEC-018）。伏せるキーは `email`・`enteredEmail`・`sourceIp`・`userAgent`（`REDACTED_KEYS`）。同じ名前で型の違う属性（文字列・数・真偽など）は別の属性として並びうるため、名前が同じものを型によらずすべて消してから、文字列の伏せ字 `[REDACTED]` を1つだけ置く。伏せるキーが無い記録は元のまま送る。`BeanPostProcessor` は `LogRecordExporter` の部品を `RedactingLogRecordExporter` で1回だけ包む。テストの `BeanWrap` は、送り先を後処理で包んだ送り手を作る補助。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[送るログの記録の属性]** | | | | | | | | |
| IN | IN-1.1 | └ 伏せるキー `email` が文字列と数の2つの型で並ぶ | ◯ | | | ◯ | | | | |
| IN | IN-1.2 | └ 伏せるキーが文字列以外の型だけ（`sourceIp` は真偽・`userAgent` は小数・`enteredEmail` は文字列の配列） | | ◯ | | ◯ | | | | |
| IN | IN-1.3 | └ 伏せないキー（`other`） | | | ◯ | ◯ | | | | |
| IN | IN-1.4 | └ 伏せるキーが1つも無い（`elapsedMs` だけ） | | | | | ◯ | | | |
| IN | IN-2 | **[後処理に渡す部品]** | | | | | | | | |
| IN | IN-2.1 | └ 包まれていない `LogRecordExporter` | | | | | | ◯ | | |
| IN | IN-2.2 | └ 既に包んだ `RedactingLogRecordExporter` | | | | | | | ◯ | |
| IN | IN-2.3 | └ `LogRecordExporter` でない部品 | | | | | | | | ◯ |
| OU | OU-1 | **[送り先が受け取った属性]** | | | | | | | | |
| OU | OU-1.1 | └ 文字列の属性の値が `[REDACTED]` になる | ◯ | ◯ | | | | | | |
| OU | OU-1.2 | └ 同じ名前の文字列以外の型の属性は残らない | ◯ | ◯ | | | | | | |
| OU | OU-1.3 | └ 伏せないキーは値（`keep`）のまま残る | | | ◯ | | | | | |
| OU | OU-1.4 | └ 属性の数は5（伏せるキー4つの伏せ字と `other`） | | | | ◯ | | | | |
| OU | OU-1.5 | └ 属性の文字列の表現に元の値（`a@example.com`・`b@example.com`・`42`）が出ない | | | | ◯ | | | | |
| OU | OU-2 | **[送り先が受け取った記録のほかの項目]** | | | | | | | | |
| OU | OU-2.1 | └ 本文と重大度（ERROR）は元のまま | | | | ◯ | | | | |
| OU | OU-2.2 | └ 元の記録と等しい記録だけを受け取る | | | | | ◯ | | | |
| OU | OU-3 | **[後処理の結果]** | | | | | | | | |
| OU | OU-3.1 | └ `RedactingLogRecordExporter` で包んで返す | | | | | | ◯ | | |
| OU | OU-3.2 | └ 渡したものと同じものを返す（包み直さない・包まない） | | | | | | | ◯ | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `removesSameNamedAttributesOfAnyTypeAndSetsString（email：文字列と数が同名）` — 同名の型違いをすべて消し、文字列の伏せ字を1つ置く
- C02: `removesSameNamedAttributesOfAnyTypeAndSetsString（sourceIp・userAgent・enteredEmail：文字列以外の型）` — 文字列以外の型の値を消し、文字列の伏せ字を置く
- C03: `removesSameNamedAttributesOfAnyTypeAndSetsString（other）` — 伏せないキーは残す
- C04: `removesSameNamedAttributesOfAnyTypeAndSetsString（記録全体）` — 属性の数・元の値が出ないこと・本文と重大度が変わらないこと
- C05: `keepsRecordsWithoutRedactedKeys` — 伏せるキーが無い記録は元のまま送る
- C06: `wrapsExporterBeansOnce（包まれていない送り手）` — 送り手の部品を包む
- C07: `wrapsExporterBeansOnce（包んだ送り手）` — 2回目は包み直さない
- C08: `wrapsExporterBeansOnce（ほかの部品）` — 送り手でない部品はそのまま

## 3. 変換メモ・抜け漏れ/要確認事項

- `removesSameNamedAttributesOfAnyTypeAndSetsString` は1回の送信の結果を、属性の種類ごと（C01〜C03）と記録全体（C04）に分けて4列にした。C04 の IN は、その記録に入れた属性すべて（IN-1.1〜IN-1.3）。
- `wrapsExporterBeansOnce` は後処理に渡すものが3通りあるので3列に分けた。
- C05 の確認は `containsExactly(original)`（等しさ）で、同じインスタンスかどうかは確かめていない。実装は伏せるキーが無ければ元の記録をそのまま返す。
- 伏せた記録の `getTotalAttributeCount` の値、`flush`・`shutdown` が元の送り手へ渡ることは確かめていない。
- 実際に起動した文脈で外部へ送るログの送り手が包まれていることは、このクラスでは確かめていない（`ExportEnabledIT` もアペンダーの有無だけを見る）。
