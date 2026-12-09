# 内部DB の引き継ぎの確かめ（AC-IDB-039）

> **注意: 内部DB の引き継ぎは、もうできません。** 内部DB の移行（H2 用・PostgreSQL 用の V1〜V14）を、最終の形を直接作る
> `V1__initial_schema.sql` の1本にまとめたため（2026-12-10、[decisions.md](../../docs/worklog/decisions.md)）、元のアプリが作った内部DB では
> このアプリは起動しません（Flyway の検証で止まる）。下の手順と道具は記録として残しています（`client.py` は `scripts/compare/` も使う）。

元のアプリが作った内部DB で、このアプリが移し替えずに起動し、同じ答えを返すかを確かめる道具です。

1. 元のアプリの WAR を、内部DB（H2 のファイルか PostgreSQL）と手元のメールの受け手（mailpit。`localhost:1025`・`localhost:8025`）を指して `localhost:8092` で起動する（`MASTERSMITH_WEB_BASE_URL=http://localhost:8092`）。
2. `BASE=http://localhost:8092 python3 scripts/handover/build_data.py scripts/handover <DSL の YAML> before.json` で、DSL の適用とプレビュー・招待と登録・グループ・ロール・権限の設定・割り当て・作業ロールの選択を作り、答えと2人目の利用者のリフレッシュトークンを記録する。
3. 元のアプリを止め、同じ内部DB でこのアプリの WAR を起動する（起動のログの `migrationCount` が 0）。
4. `BASE=http://localhost:8092 python3 scripts/handover/check.py scripts/handover before.json` で、元のアプリのリフレッシュトークンでの更新・両方の利用者のログイン・管理の領域・自分の権限・業務のメニュー・ロールの一覧・DSL の状態と履歴が同じかを比べる。
5. 止めた後に `audit_events` の行が残り、後ろに足されていることを確かめる。

DSL の YAML は `backend/src/test/resources/cherry/mastersmith/dsl/valid-sample.yaml` を使える。
