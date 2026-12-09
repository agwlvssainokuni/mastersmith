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
| Python 3 | 補助の道具（`scripts/`・`frontend/scripts/`） |

サブモジュールを取ってから始めます。

```sh
git submodule update --init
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
- **元のアプリからの引き継ぎ**: 内部DB はそのまま使えます（同じ移行の履歴を持つ）。確かめ方と道具は [scripts/handover/README.md](scripts/handover/README.md) にあります。
- **掃除**: 古いリフレッシュトークン・招待は、決まった時刻（`*_CLEANUP_CRON`）に消します。

## 検査（verify）

統合の前に、ひととおりの検査を流します。

```sh
./gradlew verify        # すべて（結合テストに Docker を使う）
./gradlew verifyQuick   # 結合テスト・カバレッジを除いた速い版
```

`verify` は次の段を順に流します。どこかで失敗すると止まります。

| 段 | 中身 |
|---|---|
| verifyPrepare | UI キットと画面の依存を入れる |
| verifyFormat | 書式（Spotless・Prettier） |
| verifyLint | 静的な検査（oxlint） |
| verifyLicense | ソースの先頭のライセンスの見出し |
| verifyBuild | コンパイルと型の検査 |
| verifyUnitTest | 単体テスト（バックエンド・画面） |
| verifyIntegrationTest | 結合テスト（Testcontainers で PostgreSQL・MySQL・MariaDB を起こす） |
| verifyCoverage | カバレッジの下限（バックエンド: 全体とパッケージごとに行 80%・分岐 70%） |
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

依存の版は固定しています（Gradle は `backend/gradle.lockfile`・`settings-gradle.lockfile`、npm は `package-lock.json`）。Gradle の依存を変えたら `./gradlew :backend:dependencies --write-locks` で固定し直します。

## ライセンス

[Apache License 2.0](LICENSE)
