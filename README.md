# MasterSmith

業務のデータベースのマスタを、ブラウザから見る・直すためのアプリです。どのテーブルを誰がどう扱えるかを DSL（YAML）で決め、ロールと権限で絞ります。

- バックエンド: Java 25・Spring Boot 4（`backend/`）
- 画面: React 19・TypeScript・Vite・make-you-chic-ui（`frontend/`、UI キットは `vendor/make-you-chic-ui` の Git サブモジュール）
- 内部DB（利用者・ロール・DSL・監査など）: H2（既定）または PostgreSQL。Flyway で移行する
- 業務データの DB（対象DB）: PostgreSQL・MySQL・MariaDB

作業の記録（計画・判断・日々のログ）は [docs/worklog/](docs/worklog/README.md) にあります。

## 用意するもの

| 道具 | 用途 |
|---|---|
| JDK 25 | ビルドと実行 |
| Node.js 26 と npm | 画面のビルド（Gradle から呼ぶ） |
| Docker（Docker Desktop・colima など） | 結合テスト（Testcontainers）・コンテナでの実行 |
| gitleaks・osv-scanner | 安全の検査（`verify` の中で使う。CI では版を固定して入れる） |
| Python 3 | 補助の道具（`scripts/`） |

サブモジュールを取り、コミットの直前の確かめ（Gitleaks・書式）を入れてから始めます。

```sh
git submodule update --init
git config core.hooksPath .githooks
```

## ビルドと起動

```sh
./gradlew :backend:bootWar          # UI キット → 画面 → バックエンドの順に作り、backend/build/libs/mastersmith.war を作る
cp .env.example .env                # 値を入れる（下の「設定」）
set -a; . ./.env; set +a
java -jar backend/build/libs/mastersmith.war
```

`http://localhost:8080/` を開きます。利用者が1人もいなければ、`MASTERSMITH_AUTH_INITIAL_ADMIN_EMAIL`・`_PASSWORD` の管理者が作られます。

### コンテナで動かす

```sh
./gradlew :backend:bootWar
docker compose up --build           # 127.0.0.1:8080 で待つ。内部DB（H2）はボリューム mastersmith-data に置く
```

必要に応じてプロファイルを足します。

| プロファイル | 中身 |
|---|---|
| `internal-db-postgres` | 内部DB を PostgreSQL にする（`.env` の `MASTERSMITH_DB_URL` などもそろえる） |
| `targetdb-postgres`・`targetdb-mysql`・`targetdb-mariadb` | 見本のデータを入れた対象DB（`.env.targetdb.example` を見る） |
| `mail` | メールの受け手（Mailpit。画面は `http://127.0.0.1:8025/`）。`SPRING_MAIL_HOST=mailpit`・`SPRING_MAIL_PORT=1025` と `MASTERSMITH_MAIL_FROM` を設定する |
| `observability` | OTLP の受け手（受けた信号を標準出力に出す） |
| `monitoring` | 手元の監視（Grafana・Prometheus・Loki・Tempo。画面は `http://127.0.0.1:3000/`） |

```sh
docker compose --profile targetdb-postgres --profile mail up --build
```

### 内部DB を対象DB にして試す

内部DB を PostgreSQL にし、対象DB の接続先をその内部DB そのもの（スキーマ `public`）にすると、アプリ自身の表を業務の画面で見られます。`.env` に次をそろえます（パスワードは同じ値）。

```sh
MASTERSMITH_INTERNAL_DB_POSTGRES_USER=mastersmith
MASTERSMITH_INTERNAL_DB_POSTGRES_PASSWORD=...
MASTERSMITH_INTERNAL_DB_POSTGRES_DATABASE=mastersmith
MASTERSMITH_DB_URL=jdbc:postgresql://internal-db-postgres:5432/mastersmith
MASTERSMITH_DB_USERNAME=mastersmith
MASTERSMITH_DB_PASSWORD=...
MASTERSMITH_TARGET_DB_TYPE=postgresql
MASTERSMITH_TARGET_DB_HOST=internal-db-postgres
MASTERSMITH_TARGET_DB_PORT=5432
MASTERSMITH_TARGET_DB_DATABASE=mastersmith
MASTERSMITH_TARGET_DB_SCHEMA=public
MASTERSMITH_TARGET_DB_USERNAME=mastersmith
MASTERSMITH_TARGET_DB_PASSWORD=...
```

```sh
docker compose --profile internal-db-postgres --profile mail up --build
```

管理の画面の DSL から [deploy/dsl/internal-db.yaml](deploy/dsl/internal-db.yaml) をアップロードして適用すると、表示名とメニューの階層（利用者・役割と権限・グループ・DSL・運用）がそろいます。業務の画面から書き込むとアプリ自身の表が変わるので、役割の権限は読み取り（`READ`）だけにするのが安全です。

### 画面の開発

```sh
./gradlew :backend:bootRun          # 8080 で API を出す
cd frontend && npm run dev          # Vite の開発用サーバー（API は 8080 へ中継）
```

## 設定

設定はすべて環境変数で渡します。見本と既定値は [.env.example](.env.example) にあります。`.env` は Git の管理外です。秘密情報は `.env`（または実行環境の秘密の置き場）だけに置きます。

| 変数 | 内容 |
|---|---|
| `MASTERSMITH_AUTH_SIGNING_KEY` | アクセストークンの署名鍵（32 バイト以上の値を Base64 にしたもの）。必須 |
| `MASTERSMITH_AUTH_INITIAL_ADMIN_EMAIL`・`_PASSWORD` | 初期管理者 |
| `MASTERSMITH_DB_URL`・`_USERNAME`・`_PASSWORD` | 内部DB（既定は `./data` の H2） |
| `MASTERSMITH_TARGET_DB_*` | 対象DB の接続（種類・ホスト・ポート・DB・スキーマ・読み取りと書き込みの利用者・時間の上限・プール） |
| `MASTERSMITH_WEB_BASE_URL` | メールに書くリンクの頭（招待・登録） |
| `MASTERSMITH_WEB_TRUST_FORWARDED_HEADERS` | 手前の逆プロキシの `X-Forwarded-*` を信じるか |
| `SPRING_MAIL_*`・`MASTERSMITH_MAIL_FROM` | メールの送信（招待） |
| `MASTERSMITH_OBSERVABILITY_EXPORT_ENABLED`・`_ENDPOINT` | トレース・ログ・指標の OTLP での送信（既定で無効） |
| `MASTERSMITH_APPEARANCE_BRAND_COLOR`・`_FONT_FAMILY` | 見た目（色・書体） |

署名鍵の作り方の例:

```sh
openssl rand -base64 48
```

## 運用

- **健康状態**: `GET /actuator/health` が `UP`/`DOWN` だけを返します（内部DB を確かめる）。コンテナの healthcheck もこれを見ます。
- **ログ**: 標準出力に JSON で1行ずつ出します。パスワード・トークン・個人の値は伏せます。メソッドの呼び出しの追跡は、そのクラスのロガーを `TRACE` にしたときだけ出ます（例: `LOGGING_LEVEL_CHERRY_MASTERSMITH_BUSINESS=TRACE`）。
- **監視**: 指標は Micrometer で作り、`MASTERSMITH_OBSERVABILITY_EXPORT_ENABLED=true` で OTLP に送ります。`monitoring` のプロファイルで手元で見られます。
- **止め方**: `SIGTERM` で受け付けをやめ、動いている要求を最大 30 秒待ってから止まります。
- **バックアップ**: 内部DB（H2 なら `data/` のファイル、PostgreSQL ならそのデータベース）を取ります。H2 はアプリを止めてから写します。
- **元のアプリからの引き継ぎ**: できません。内部DB の移行を最終の形を直接作る1本（`V1__initial_schema.sql`）にまとめたため、元のアプリが作った内部DB（移行の履歴が違う）では起動しません。空の内部DB から始めてください。
- **掃除**: 古いリフレッシュトークン・招待は、決まった時刻（`*_CLEANUP_CRON`）に消します。

## 検査（verify）

統合の前に、ひととおりの検査を流します。

```sh
./gradlew verify        # すべて（結合テストに Docker を使う）
./gradlew verifyQuick   # 結合テストとバックエンドのカバレッジの判定を除いた速い版
./gradlew verifyQuick -PitTests='*BusinessWrite*'   # 当たる結合テストだけを足して流す
```

全件の `verify` は、まとまった変更の最後・リリースの前・依存の更新の取り込みの前に流し、それ以外の統合の前は `verifyQuick` を流します。CI（`.github/workflows/ci.yml`）は `develop` へのプッシュ・`v*` のタグ・手動の実行で `verify` を流し、WAR とカバレッジの報告を保存します。タグのときは WAR を添付したリリースを作ります。

`verify` は次の段を順に流します。どこかで失敗すると止まります。

| 段 | 中身 |
|---|---|
| verifyPrepare | UI キットと画面の依存を入れる |
| verifyFormat | 書式（Spotless・Prettier） |
| verifyLint | 静的な検査（oxlint・ESLint・Stylelint。ESLint と Stylelint は frontend/lint に分けて入れる） |
| verifyLicense | ソースの先頭のライセンスの見出し |
| verifyBuild | コンパイルと型の検査 |
| verifyUnitTest | 単体テスト（バックエンド・画面） |
| verifyIntegrationTest | 結合テスト（Testcontainers で PostgreSQL・MySQL・MariaDB を起こす） |
| verifyCoverage | カバレッジの下限（バックエンド: 全体とパッケージごとに行 80%・分岐 70%。画面: 全体で行 80%・分岐 70%） |
| verifySecurity | SpotBugs＋FindSecBugs・OSV-Scanner・Gitleaks |
| verifyArtifact | 成果物（war）を作る |

個別のタスク:

```sh
./gradlew :backend:test                     # 単体テスト
./gradlew :backend:integrationTest          # 結合テスト（-PitForks=4 で並べる数を変える）
./gradlew :backend:internalDbPostgresTest   # 内部DB を PostgreSQL にした結合テスト
./gradlew :backend:coverageReport           # カバレッジの報告（backend/build/reports/jacoco）
./gradlew :backend:spotlessApply            # バックエンドの書式を直す
cd frontend && npm test                     # 画面のテスト
```

### E2E（Playwright）

`verify`・CI には入れず、まとまった変更の最後とリリースの前に明示して流します。見本の対象DB（PostgreSQL）のコンテナとビルドした WAR を起こし、DSL の生成と適用・ロールと権限の準備をしてから、画面の一連の操作と、実際のブラウザの axe（20 の見た目の組 × すべての画面）を流します。

```sh
(cd frontend && npx playwright install chromium)   # 初回だけ
./gradlew e2eTest                                   # 報告は frontend/build/e2e-report、アプリのログは build/e2e/app.log
./gradlew e2eTest -Pe2eGrep=社員                    # 名前で絞る
```

依存の版は固定しています（Gradle は `backend/gradle.lockfile`・`settings-gradle.lockfile`、npm は `package-lock.json`）。Gradle の依存を変えたら `./gradlew :backend:dependencies --write-locks` で固定し直します。

## ライセンス

[Apache License 2.0](LICENSE)
