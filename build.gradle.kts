/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

plugins {
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.spotbugs) apply false
}

// ---- 1コマンドの検査（PLT-090・PLT-091）。段を順に流し、失敗したら後ろの段を流さない ----

fun run(vararg command: String): String {
    val builder = ProcessBuilder(*command).directory(rootDir).redirectErrorStream(true)
    // git のフックから起きたデーモンが持つ git の環境変数を、呼ぶ道具に渡さない（別のリポジトリの索引を見てしまう）
    listOf("GIT_INDEX_FILE", "GIT_DIR", "GIT_WORK_TREE", "GIT_PREFIX").forEach { builder.environment().remove(it) }
    val process = builder.start()
    val out = process.inputStream.bufferedReader().readText()
    if (process.waitFor() != 0) {
        throw GradleException("${command.joinToString(" ")} が失敗しました:\n$out")
    }
    return out
}

val verifyPrepare = tasks.register("verifyPrepare") {
    group = "verification"
    description = "0: 道具の確認（Node 26・npm・git）と、サブモジュールの中身が変わっていないこと"
    doLast {
        val node = try {
            run("node", "--version").trim()
        } catch (e: Exception) {
            throw GradleException("Node.js 26 が要ります。https://nodejs.org/ から 26 系を入れてください。")
        }
        if (!node.startsWith("v26.")) {
            throw GradleException("Node.js は 26 系が要ります（今は $node）。26 系を入れてください。")
        }
        run("npm", "--version")
        for (module in listOf("vendor/make-you-chic-ui", "vendor/java-mustache-processor")) {
            val changed = run("git", "-C", module, "status", "--porcelain", "--untracked-files=no").trim()
            if (changed.isNotEmpty()) {
                throw GradleException("$module の追跡されるファイルが変わっています。サブモジュールの中身は変えません。\n$changed")
            }
        }
    }
}

val licenseHeaderTargets = listOf("frontend/src", "frontend/index.html", "frontend/public", "frontend/vite.config.ts",
    "frontend/scripts", "frontend/eslint.config.js", "frontend/stylelint.config.js", "frontend/e2e",
    "frontend/playwright.config.ts")
val licenseExtensions = setOf("ts", "tsx", "js", "mjs", "cjs", "css", "html", "svg", "py")

val verifyLicense = tasks.register("verifyLicense") {
    group = "verification"
    description = "3: 画面のファイルのライセンスヘッダーと、自作の SVG の中身"
    doLast {
        val missing = mutableListOf<String>()
        for (target in licenseHeaderTargets) {
            val base = file(target)
            if (!base.exists()) continue
            val files = if (base.isDirectory) base.walkTopDown().filter { it.isFile }.toList() else listOf(base)
            for (f in files) {
                if (f.extension !in licenseExtensions) continue
                val head = f.readLines().take(20).joinToString("\\n")
                if (!head.contains("Licensed under the Apache License, Version 2.0")) missing += f.relativeTo(rootDir).path
                if (f.extension == "svg") {
                    val text = f.readText()
                    // 先頭のライセンスの注記を除いた中身だけを見る（注記の文の「on」などに当たらないように）
                    val body = text.substringAfter("-->", "")
                    val forbidden = listOf("<script", "href", "style", "<?", "<![CDATA[")
                    val eventAttribute = Regex("""\son[a-z]+\s*=""", RegexOption.IGNORE_CASE)
                    if (text.length > 4096 || forbidden.any { body.contains(it, ignoreCase = true) } ||
                        eventAttribute.containsMatchIn(body) ||
                        Regex("<!--").findAll(text).count() != 1 || !text.startsWith("<!--")) {
                        missing += "${f.relativeTo(rootDir).path}（SVG の中身が許可リストに合わない）"
                    }
                }
            }
        }
        if (missing.isNotEmpty()) throw GradleException("ライセンスヘッダーが無いファイル:\n" + missing.joinToString("\n"))
    }
}

val verifyFormat = tasks.register("verifyFormat") {
    group = "verification"
    description = "1: フォーマット（Spotless・Prettier）"
    dependsOn(verifyPrepare, ":backend:spotlessCheck", ":backend:frontendFormatCheck")
}

val verifyLint = tasks.register("verifyLint") {
    group = "verification"
    description = "2: リンタ（oxlint・ESLint・Stylelint）"
    dependsOn(":backend:frontendLint", ":backend:frontendEslint", ":backend:frontendStylelint")
    mustRunAfter(verifyFormat)
}

val verifyBuild = tasks.register("verifyBuild") {
    group = "verification"
    description = "4: ビルド（Java のコンパイル・画面の型の検査と Vite のビルド）"
    dependsOn(":backend:compileTestJava", ":backend:frontendBuild")
    mustRunAfter(verifyLicense)
}

val verifyUnitTest = tasks.register("verifyUnitTest") {
    group = "verification"
    description = "5: 単体テスト（JUnit・Vitest）"
    dependsOn(":backend:test", ":backend:frontendTest")
    mustRunAfter(verifyBuild)
}

val verifyIntegrationTest = tasks.register("verifyIntegrationTest") {
    group = "verification"
    description = "6: 結合テスト（Spring・H2・対象DB の3種類のコンテナ・SMTP）"
    dependsOn(":backend:integrationTest")
    mustRunAfter(verifyUnitTest)
}

val verifyCoverage = tasks.register("verifyCoverage") {
    group = "verification"
    description = "7: カバレッジ（JaCoCo の単体＋結合。全体とすべてのパッケージごとに行 80%・分岐 70%。画面は全体で行 80%・分岐 70%）"
    dependsOn(":backend:coverageCheck", ":backend:frontendCoverage")
    mustRunAfter(verifyIntegrationTest)
}

val verifySecurity = tasks.register("verifySecurity") {
    group = "verification"
    description = "8: 安全の検査（SpotBugs＋FindSecBugs・OSV-Scanner・Gitleaks）"
    dependsOn(":backend:spotbugsGate")
    mustRunAfter(verifyCoverage)
    doLast {
        // 秘密情報（履歴全体）
        try {
            run("gitleaks", "git", "--no-banner", "--redact", "-c", ".gitleaks.toml", ".")
        } catch (e: GradleException) {
            throw GradleException("Gitleaks が秘密情報を見つけました（または gitleaks がありません）。\n${e.message}")
        }
        // 依存の脆弱性
        val buildTools = file("config/npm-build-tools.txt").readLines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
        val process = ProcessBuilder("osv-scanner", "scan", "--format", "json",
            "--lockfile", "backend/gradle.lockfile", "--lockfile", "frontend/package-lock.json",
            "--lockfile", "vendor/make-you-chic-ui/package-lock.json")
            .directory(rootDir).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val json = process.inputStream.bufferedReader().readText()
        process.waitFor()
        // JSON の値は型を確かめながら取り出す（型の決まらないキャストをしない）
        fun Any?.maps(): List<Map<*, *>> = (this as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
        val root = groovy.json.JsonSlurper().parseText(json.ifBlank { "{}" }) as? Map<*, *> ?: emptyMap<Any, Any>()
        val blocking = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        for (result in root["results"].maps()) {
            val source = ((result["source"] as? Map<*, *>)?.get("path") as? String).orEmpty()
            for (pkg in result["packages"].maps()) {
                val info = pkg["package"] as? Map<*, *> ?: continue
                val name = info["name"] as? String ?: continue
                val dev = (pkg["dependency_groups"] as? List<*>)?.contains("dev") == true
                for (group in pkg["groups"].maps()) {
                    val ids = (group["ids"] as? List<*>).orEmpty().joinToString(",")
                    val severity = (group["max_severity"] as? String)?.toDoubleOrNull()
                    val line = "$name ${info["version"]} $ids (CVSS ${severity ?: "?"}) ${source.substringAfterLast('/')}"
                    val high = severity != null && severity >= 7.0
                    val malicious = ids.split(",").any { it.startsWith("MAL-") }
                    if (malicious || (high && (!dev || name in buildTools))) blocking += line else warnings += line
                }
            }
        }
        if (warnings.isNotEmpty()) logger.warn("依存の脆弱性（警告だけ）:\n" + warnings.joinToString("\n"))
        if (blocking.isNotEmpty()) throw GradleException("依存の脆弱性（統合を止める）:\n" + blocking.joinToString("\n"))
    }
}

val verifyArtifact = tasks.register("verifyArtifact") {
    group = "verification"
    description = "9: 成果物（実行可能 WAR の中身・JSON Schema の一致・移行の数・素材の一致）"
    dependsOn(":backend:bootWar")
    mustRunAfter(verifyIntegrationTest, verifyCoverage, verifySecurity)
    doLast {
        val war = file("backend/build/libs/mastersmith.war")
        val entries = java.util.zip.ZipFile(war).use { zip ->
            zip.entries().toList().associate { it.name to zip.getInputStream(it).readBytes() }
        }
        val problems = mutableListOf<String>()
        for (name in listOf("WEB-INF/classes/static/index.html", "WEB-INF/classes/static/dsl/dsl-schema-v2.json")) {
            if (name !in entries) problems += "$name が無い"
        }
        if (entries.keys.none { it.startsWith("WEB-INF/classes/static/assets/") && it.endsWith(".js") }) {
            problems += "WEB-INF/classes/static/assets/ に JavaScript が無い"
        }
        val schema = file("backend/src/main/resources/dsl/dsl-schema-v2.json").readBytes()
        if (!entries["WEB-INF/classes/static/dsl/dsl-schema-v2.json"].contentEquals(schema)) {
            problems += "WAR の中の DSL の JSON Schema が正本と違う"
        }
        fun migrations(dir: String) = entries.keys.filter { it.startsWith(dir) && it.endsWith(".sql") }
            .map { it.substringAfterLast('/') }.toSortedSet()
        if (migrations("WEB-INF/classes/db/migration/") != migrations("WEB-INF/classes/db/migration-postgresql/")) {
            problems += "PostgreSQL 用の移行が H2 用と同じ名前・同じ数でない"
        }
        for (asset in listOf("favicon.svg", "favicon.ico", "app-icon.svg")) {
            if (!entries["WEB-INF/classes/static/$asset"].contentEquals(file("frontend/public/$asset").readBytes())) {
                problems += "$asset が frontend/public/ と違う"
            }
        }
        val index = String(entries["WEB-INF/classes/static/index.html"] ?: ByteArray(0))
        val initial = Regex("""/assets/[^"]+\.js""").findAll(index).sumOf { entries["WEB-INF/classes/static" + it.value]?.size ?: 0 }
        if (initial > 500 * 1024) logger.warn("初回の読み込みの JavaScript が 500KB を超えています（${initial / 1024}KB）")
        if (problems.isNotEmpty()) throw GradleException("成果物の確かめに失敗しました:\n" + problems.joinToString("\n"))
    }
}

tasks.register("verify") {
    group = "verification"
    description = "統合の前の全件の検査"
    dependsOn(verifyPrepare, verifyFormat, verifyLint, verifyLicense, verifyBuild, verifyUnitTest, verifyIntegrationTest,
        verifyCoverage, verifySecurity, verifyArtifact)
}

tasks.register("verifyQuick") {
    group = "verification"
    description = "統合の前の速い入口（結合テスト・バックエンドのカバレッジの判定を外し、画面のテストは計測つきの1回だけ流す）"
    dependsOn(verifyPrepare, verifyFormat, verifyLint, verifyLicense, verifyBuild, ":backend:test",
        ":backend:coverageQuickReport", ":backend:frontendCoverage", verifySecurity, verifyArtifact)
    // -PitTests を付けたときだけ、当たる結合テストを 6 の段の位置で流す
    if (project.hasProperty("itTests")) {
        dependsOn(":backend:integrationTest")
    }
}

// verify は全件を流す入口のため、-PitTests を受け付けない（PLT-091）
if (project.hasProperty("itTests") && gradle.startParameter.taskNames.any { it == "verify" || it == ":verify" }) {
    throw GradleException("verify は全件を流します。-PitTests は verifyQuick に付けてください")
}

verifyLint { mustRunAfter(verifyPrepare) }
verifyLicense { mustRunAfter(verifyLint) }

// ---- E2E（Playwright。PLT-096）: 見本の対象DB（PostgreSQL）のコンテナとビルドした WAR を起こして流す。verify・CI には入れない ----
tasks.register("e2eTest") {
    group = "verification"
    description = "画面からの一連の操作（E2E、Playwright）。ビルドした WAR と見本の対象DB を起こして流す"
    dependsOn(":backend:bootWar", ":backend:frontendInstall")
    doLast {
        val work = layout.buildDirectory.dir("e2e").get().asFile
        work.deleteRecursively()
        work.mkdirs()
        val suffix = System.currentTimeMillis().toString(36)
        val container = "mastersmith-e2e-targetdb-$suffix"
        val mailContainer = "mastersmith-e2e-mail-$suffix"
        val dbPassword = java.util.UUID.randomUUID().toString()
        val readerPassword = java.util.UUID.randomUUID().toString()
        val adminPassword = "E2e-" + java.util.UUID.randomUUID().toString()
        val signingKey = java.util.Base64.getEncoder().encodeToString(java.security.SecureRandom().generateSeed(48))
        val port = (project.findProperty("e2ePort") as String?) ?: "18080"
        var app: Process? = null
        // 前の実行のアプリが残っていると、起動の確かめもテストもそちらに当たってしまうため、先に止める
        try {
            java.net.Socket("localhost", port.toInt()).use {
                throw GradleException("ポート $port がすでに使われています。前の E2E のアプリが残っていないか確かめてください（-Pe2ePort で変えられます）")
            }
        } catch (e: java.io.IOException) {
            // 使われていない
        }
        try {
            // 見本の対象DB（版を固定したイメージ。見本のスキーマと読み取り専用の利用者を入れる）
            run("docker", "run", "-d", "--name", container, "-p", "127.0.0.1::5432",
                "-e", "POSTGRES_PASSWORD=$dbPassword", "-e", "POSTGRES_DB=sample",
                "-e", "MASTERSMITH_SAMPLE_TARGETDB_READER_PASSWORD=$readerPassword",
                "-v", "${file("deploy/targetdb/postgres").absolutePath}:/docker-entrypoint-initdb.d:ro",
                "postgres:18.6@sha256:e3d24f6906d0760bf4da0dae872415391ededefad23fd471c47dc53b0ddf3c42")
            val dbPort = run("docker", "port", container, "5432/tcp").trim().lines().first().substringAfterLast(':')
            // 招待のメールの受け手（compose の mail と同じ版）
            run("docker", "run", "-d", "--name", mailContainer, "-p", "127.0.0.1::1025", "-p", "127.0.0.1::8025",
                "axllent/mailpit:v1.33.1@sha256:aef2aacc11f075ec0fb6874275ee4a421e688e11a96ebb296134d1735c7761ce")
            val smtpPort = run("docker", "port", mailContainer, "1025/tcp").trim().lines().first().substringAfterLast(':')
            val mailWebPort = run("docker", "port", mailContainer, "8025/tcp").trim().lines().first().substringAfterLast(':')
            val deadline = System.currentTimeMillis() + 120_000
            while (true) {
                val probe = ProcessBuilder("docker", "exec", "-e", "PGPASSWORD=$readerPassword", container, "psql", "-h",
                    "127.0.0.1", "-U", "mastersmith_reader", "-d", "sample", "-c", "SELECT 1 FROM sample.emp LIMIT 1")
                    .redirectErrorStream(true).start()
                probe.inputStream.readAllBytes()
                if (probe.waitFor() == 0) break
                if (System.currentTimeMillis() > deadline) throw GradleException("見本の対象DB が起きません")
                Thread.sleep(1000)
            }

            // アプリ（本番と同じ JVM の引数。内部DB は作業の場所の H2）
            val war = project(":backend").layout.buildDirectory.file("libs/mastersmith.war").get().asFile
            val log = work.resolve("app.log")
            val builder = ProcessBuilder("java", "-XX:+ExitOnOutOfMemoryError", "-Duser.timezone=Asia/Tokyo",
                "-Dh2.compactThreads=1", "-jar", war.absolutePath)
                .directory(work).redirectErrorStream(true).redirectOutput(log)
            builder.environment().putAll(mapOf(
                "SERVER_PORT" to port,
                "MASTERSMITH_DB_URL" to "jdbc:h2:file:${work.absolutePath}/data/mastersmith;DEFRAG_ALWAYS=TRUE",
                "MASTERSMITH_AUTH_SIGNING_KEY" to signingKey,
                "MASTERSMITH_AUTH_INITIAL_ADMIN_EMAIL" to "e2e-admin@example.com",
                "MASTERSMITH_AUTH_INITIAL_ADMIN_PASSWORD" to adminPassword,
                "MASTERSMITH_WEB_BASE_URL" to "http://localhost:$port",
                "MASTERSMITH_TARGET_DB_TYPE" to "postgresql",
                "MASTERSMITH_TARGET_DB_HOST" to "127.0.0.1",
                "MASTERSMITH_TARGET_DB_PORT" to dbPort,
                "MASTERSMITH_TARGET_DB_DATABASE" to "sample",
                "MASTERSMITH_TARGET_DB_SCHEMA" to "sample",
                "MASTERSMITH_TARGET_DB_USERNAME" to "mastersmith_reader",
                "MASTERSMITH_TARGET_DB_PASSWORD" to readerPassword,
                "MASTERSMITH_TARGET_DB_WRITE_USERNAME" to "postgres",
                "MASTERSMITH_TARGET_DB_WRITE_PASSWORD" to dbPassword,
                "SPRING_MAIL_HOST" to "127.0.0.1",
                "SPRING_MAIL_PORT" to smtpPort,
                "MASTERSMITH_MAIL_FROM" to "noreply@example.com",
                "TZ" to "Asia/Tokyo",
            ))
            app = builder.start()
            val appDeadline = System.currentTimeMillis() + 120_000
            while (true) {
                val up = try {
                    val c = java.net.URI("http://localhost:$port/actuator/health").toURL().openConnection()
                        as java.net.HttpURLConnection
                    c.connectTimeout = 1000
                    c.readTimeout = 2000
                    c.responseCode == 200
                } catch (e: java.io.IOException) {
                    false
                }
                if (up) break
                if (!app.isAlive) throw GradleException("アプリが止まりました。${log.absolutePath} を見てください")
                if (System.currentTimeMillis() > appDeadline) throw GradleException("アプリが起きません。${log.absolutePath}")
                Thread.sleep(1000)
            }

            // Playwright
            val npm = if (System.getProperty("os.name").lowercase().contains("windows")) "npm.cmd" else "npm"
            val args = mutableListOf(npm, "run", "e2e")
            (project.findProperty("e2eGrep") as String?)?.let { args += listOf("--", "--grep", it) }
            val pw = ProcessBuilder(args).directory(file("frontend")).redirectErrorStream(true)
            pw.environment().putAll(mapOf(
                "E2E_BASE_URL" to "http://localhost:$port",
                "E2E_ADMIN_EMAIL" to "e2e-admin@example.com",
                "E2E_ADMIN_PASSWORD" to adminPassword,
                "E2E_MAILPIT_URL" to "http://127.0.0.1:$mailWebPort",
            ))
            val started = pw.start()
            started.inputStream.bufferedReader().forEachLine { println(it) }
            val code = started.waitFor()
            if (code != 0) throw GradleException("E2E が失敗しました（報告: frontend/build/e2e-report、アプリのログ: ${log.absolutePath}）")
        } finally {
            app?.let {
                it.destroy()
                if (!it.waitFor(45, java.util.concurrent.TimeUnit.SECONDS)) it.destroyForcibly()
            }
            ProcessBuilder("docker", "rm", "-f", "-v", container, mailContainer).redirectErrorStream(true).start().apply {
                inputStream.readAllBytes()
                waitFor()
            }
        }
    }
}
