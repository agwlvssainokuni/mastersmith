# EffectiveTest

- 対象: `backend/src/test/java/cherry/mastersmith/permission/EffectiveTest.java`
- 種別: 単体テスト（Spring を起こさず `Effective.of` を直接呼ぶ）
- 対象クラス: `cherry.mastersmith.permission.Effective`（`Setting`・`Target` を入力に使う）
- 仕様メモ: 1つのロールの明示の設定（スキーマ・表・列の3階層。`Setting(main, create, delete)` で null は設定なし。ROLE-031）から、対象の実効の値と主権限の継承の元を求める（ROLE-032）。主権限は 列 → 表 → スキーマ の順に近い階層の明示値を採り、どこにも無ければ NONE・継承元 DEFAULT。継承元は対象自身の階層なら EXPLICIT、上位から受けたら TABLE／SCHEMA。作成・削除は表の明示値があればそれ、無ければスキーマの値（無ければ false）。下位の階層の設定は上位の対象に影響しない。テストの対象は `S`（スキーマ）・`T`（表 S.T）・`C`（列 S.T.C）。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[評価対象の階層]** |  |  |  |  |  |  |  |
| IN | IN-1.1 | └ スキーマ S |  |  |  |  |  | ◯ |  |
| IN | IN-1.2 | └ 表 S.T |  | ◯ |  |  | ◯ |  |  |
| IN | IN-1.3 | └ 列 S.T.C | ◯ |  | ◯ | ◯ |  |  | ◯ |
| IN | IN-2 | **[スキーマ S の明示の設定]** |  |  |  |  |  |  |  |
| IN | IN-2.1 | └ 設定なし | ◯ |  |  |  |  | ◯ |  |
| IN | IN-2.2 | └ 主権限 READ |  | ◯ | ◯ |  |  |  |  |
| IN | IN-2.3 | └ 主権限 FULL |  |  |  | ◯ | ◯ |  |  |
| IN | IN-2.4 | └ 主権限 NONE |  |  |  |  |  |  | ◯ |
| IN | IN-2.5 | └ 作成 true |  | ◯ |  |  |  |  |  |
| IN | IN-2.6 | └ 削除 true |  |  |  |  | ◯ |  |  |
| IN | IN-3 | **[表 S.T の明示の設定]** |  |  |  |  |  |  |  |
| IN | IN-3.1 | └ 設定なし | ◯ | ◯ |  | ◯ |  |  |  |
| IN | IN-3.2 | └ 主権限 FULL |  |  | ◯ |  |  |  |  |
| IN | IN-3.3 | └ 主権限 READ |  |  |  |  |  | ◯ | ◯ |
| IN | IN-3.4 | └ 主権限なし・削除 false |  |  |  |  | ◯ |  |  |
| IN | IN-4 | **[列 S.T.C の明示の設定（評価対象が列のとき）]** |  |  |  |  |  |  |  |
| IN | IN-4.1 | └ 設定なし | ◯ |  | ◯ |  |  |  | ◯ |
| IN | IN-4.2 | └ 主権限 NONE |  |  |  | ◯ |  |  |  |
| OU | OU-1 | **[実効の主権限]** |  |  |  |  |  |  |  |
| OU | OU-1.1 | └ NONE | ◯ |  |  | ◯ |  | ◯ |  |
| OU | OU-1.2 | └ READ |  | ◯ |  |  |  |  | ◯ |
| OU | OU-1.3 | └ FULL |  |  | ◯ |  | ◯ |  |  |
| OU | OU-2 | **[実効の作成・削除]** |  |  |  |  |  |  |  |
| OU | OU-2.1 | └ 作成 true・削除 false |  | ◯ |  |  |  |  |  |
| OU | OU-2.2 | └ 作成 false・削除 false | ◯ |  | ◯ | ◯ | ◯ | ◯ | ◯ |
| OU | OU-3 | **[主権限の継承の元（mainFrom）]** |  |  |  |  |  |  |  |
| OU | OU-3.1 | └ DEFAULT | ◯ |  |  |  |  | ◯ |  |
| OU | OU-3.2 | └ SCHEMA |  | ◯ |  |  | ◯ |  |  |
| OU | OU-3.3 | └ TABLE |  |  | ◯ |  |  |  | ◯ |
| OU | OU-3.4 | └ EXPLICIT |  |  |  | ◯ |  |  |  |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `inheritanceTable`（1つ目の assert：設定なし・列 C）— どこにも設定が無ければ NONE・DEFAULT
- C02: `inheritanceTable`（2つ目：S に READ・作成 true、表 T）— 表はスキーマの主権限と作成を受け継ぐ（SCHEMA）
- C03: `inheritanceTable`（3つ目：S READ・T FULL、列 C）— 列は近い方の表の FULL を受ける（TABLE）
- C04: `inheritanceTable`（4つ目：S FULL・C NONE、列 C）— 列の明示値 NONE が上位の FULL より優先（EXPLICIT）
- C05: `inheritanceTable`（5つ目：S FULL・削除 true、T 削除 false、表 T）— 主権限はスキーマから、削除は表の明示 false が優先
- C06: `inheritanceTable`（6つ目：T READ のみ、スキーマ S）— 下位の表の設定はスキーマに影響しない（NONE・DEFAULT）
- C07: `inheritanceTable`（7つ目：S NONE・T READ、列 C）— 表の READ がスキーマの NONE より優先（TABLE）

## 3. 変換メモ・抜け漏れ/要確認事項

- テストメソッドは `inheritanceTable` の1つだけだが、7つの assert が互いに独立した入力パターンなので7列に分けた（テストメソッド数 1 ／ 列 7）。
- 作成が true になるのは C02 だけで、削除が true になる組み合わせ（表の削除 true、またはスキーマの削除 true を表が上書きしない場合）は確かめていない。表の作成 true がスキーマの false を上書きする組み合わせも無い。
- 列の明示の作成・削除は `Effective.of` では見ていない（本体では列の作成・削除の指定は保存時に入力誤り）。このテストでは扱っていない。
- 列の主権限が表の主権限を上書きする組み合わせは C04（スキーマ FULL・列 NONE）のみで、表と列の両方に主権限がある組み合わせは無い。
