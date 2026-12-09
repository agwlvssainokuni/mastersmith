# HTTP の API の振る舞いの比べ（差分テスト）

元のアプリとこのアプリに同じ要求を同じ順で送り、応答（状態コード・ヘッダー・本文）を比べる道具です。

- `scenario.py`: 要求の筋書き。起動したばかりのアプリ（空の内部DB、初期管理者 `admin@example.com` / `admin-password-123`、見本の対象DB）に約 700 件の要求を送り、要求と応答をすべて JSON に書きます。認証・自分の設定・利用者の管理・招待と登録・ロールとグループ・権限・DSL・業務データ・権限の受け渡し・基盤（見つからない道・画面の道・ヘッダー・413・415・HEAD・OPTIONS）を、誤りの場面を含めて流します。`scripts/handover/client.py` の `Client` を広げて使います。
- `diff.py`: 2つの記録を、UUID・時刻・トークン・トレース ID・Cookie の値・画面のファイルの名前を伏せてから比べます。`detail`・`description`・`resolution` の文（`02-errors-security.md` の ERR-012 で文言は自由）と、`Vary`・`Last-Modified` のヘッダーは、別にまとめて出します。
- `custom.yaml`: 筋書きで投入する DSL（見本の対象DB から生成した DSL に、正規表現・LOOKUP・下限と上限・対象DB に無いテーブル・入れ子のメニューを足したもの）。

## 使い方

1. 見本の対象DB（`deploy/targetdb/postgres` を初期化に使う PostgreSQL）を2つと、メールの受け手（mailpit）を1つ起こす（版は `build.gradle.kts` の `e2eTest` と同じ）。
2. 2つのアプリを、別のポート・別の新しい H2 のファイル・別の対象DB で起動する。環境変数はどちらも同じにする（`MASTERSMITH_AUTH_INITIAL_ADMIN_EMAIL=admin@example.com`・`MASTERSMITH_AUTH_INITIAL_ADMIN_PASSWORD=admin-password-123`・`MASTERSMITH_WEB_BASE_URL=http://localhost:<ポート>`・対象DB の読み取りは `mastersmith_reader`、書き込みは `postgres`・`SPRING_MAIL_HOST`/`SPRING_MAIL_PORT` は mailpit・`MASTERSMITH_MAIL_FROM`・`TZ=Asia/Tokyo`、JVM に `-Duser.timezone=Asia/Tokyo -Dh2.compactThreads=1`）。
3. 招待のメールを mailpit から読むため、筋書きは1つずつ流す（筋書きは始めに mailpit のメールを消す）。

   ```sh
   python3 scripts/compare/scenario.py http://localhost:18501 http://127.0.0.1:<mailpit の 8025 の口> scripts/compare/custom.yaml out-original.json
   python3 scripts/compare/scenario.py http://localhost:18502 http://127.0.0.1:<mailpit の 8025 の口> scripts/compare/custom.yaml out-clone.json
   python3 scripts/compare/diff.py out-original.json out-clone.json report.txt
   ```

4. `report.txt` の `===` の行が、違いのあった要求です。

アクセストークンの期限（既定 5 分）で筋書きが崩れないよう、段の頭でトークンを取り直します（記録しない。両方のアプリで同じ順）。記録の JSON と報告は Git に入れません。
