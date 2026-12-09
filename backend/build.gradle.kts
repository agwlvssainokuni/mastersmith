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
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    alias(libs.plugins.spotless)
    jacoco
    alias(libs.plugins.spotbugs)
    java
    war
    alias(libs.plugins.spring.boot)
}

dependencyLocking {
    lockAllConfigurations()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    providedRuntime(platform(SpringBootPlugin.BOM_COORDINATES))
    testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    implementation(libs.cherry.mustache)
    implementation(libs.nimbus.jose.jwt)
    implementation("org.yaml:snakeyaml")

    runtimeOnly("com.h2database:h2")
    implementation(libs.otel.logback.appender)
    spotbugsPlugins(libs.findsecbugs)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.mariadb)
    runtimeOnly("com.mysql:mysql-connector-j")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")

    providedRuntime("org.springframework.boot:spring-boot-starter-tomcat")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
    testImplementation(libs.greenmail.junit5)
    testImplementation("io.opentelemetry:opentelemetry-sdk-testing")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testImplementation("org.testcontainers:testcontainers-mariadb")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

// DSL の JSON Schema の正本を静的なファイルの置き場にも写して配る（DSL-001・PLT-080）
tasks.processResources {
    from("src/main/resources/dsl/dsl-schema-v2.json") {
        into("static/dsl")
    }
}

// ---- 画面のビルド（npm。make-you-chic-ui を lockfile どおりに入れてビルドしてから画面をビルドする。PLT-011） ----

val uiKitDir = rootProject.file("vendor/make-you-chic-ui")
val frontendDir = rootProject.file("frontend")
val npm = if (System.getProperty("os.name").lowercase().contains("windows")) "npm.cmd" else "npm"

val uiKitInstall = tasks.register<Exec>("uiKitInstall") {
    group = "frontend"
    description = "make-you-chic-ui の依存を lockfile どおりに入れる"
    workingDir = uiKitDir
    commandLine(npm, "ci", "--ignore-scripts")
    inputs.file(uiKitDir.resolve("package-lock.json"))
    outputs.dir(uiKitDir.resolve("node_modules"))
}

val uiKitBuild = tasks.register<Exec>("uiKitBuild") {
    group = "frontend"
    description = "make-you-chic-ui をビルドする"
    dependsOn(uiKitInstall)
    workingDir = uiKitDir
    commandLine(npm, "run", "build")
    inputs.dir(uiKitDir.resolve("packages/make-you-chic-ui/src"))
    inputs.file(uiKitDir.resolve("packages/make-you-chic-ui/package.json"))
    outputs.dir(uiKitDir.resolve("packages/make-you-chic-ui/dist"))
}

val frontendInstall = tasks.register<Exec>("frontendInstall") {
    group = "frontend"
    description = "画面の依存を lockfile どおりに入れる"
    dependsOn(uiKitBuild)
    workingDir = frontendDir
    commandLine(npm, "ci")
    inputs.file(frontendDir.resolve("package-lock.json"))
    inputs.dir(uiKitDir.resolve("packages/make-you-chic-ui/dist"))
    outputs.dir(frontendDir.resolve("node_modules"))
}

val frontendBuild = tasks.register<Exec>("frontendBuild") {
    group = "frontend"
    description = "画面をビルドする（型の検査と Vite のビルド）"
    dependsOn(frontendInstall)
    workingDir = frontendDir
    commandLine(npm, "run", "build")
    inputs.dir(frontendDir.resolve("src"))
    inputs.dir(frontendDir.resolve("public"))
    inputs.files(frontendDir.resolve("index.html"), frontendDir.resolve("package.json"),
        frontendDir.resolve("vite.config.ts"), frontendDir.resolve("tsconfig.json"))
    inputs.dir(uiKitDir.resolve("packages/make-you-chic-ui/dist"))
    outputs.dir(frontendDir.resolve("dist"))
}

val frontendTest = tasks.register<Exec>("frontendTest") {
    group = "verification"
    description = "画面の単体テスト（Vitest）"
    dependsOn(frontendInstall)
    workingDir = frontendDir
    commandLine(npm, "test")
}

val frontendCoverage = tasks.register<Exec>("frontendCoverage") {
    group = "verification"
    description = "画面のカバレッジ（@vitest/coverage-v8。全体で行・文 80%、分岐 70%。PLT-092）"
    dependsOn(frontendInstall)
    workingDir = frontendDir
    commandLine(npm, "run", "test:coverage")
}

// 画面のビルドの結果を WAR の WEB-INF/classes/static/ に入れる（PLT-002・PLT-080）
tasks.bootWar {
    dependsOn(frontendBuild)
    from(frontendDir.resolve("dist")) {
        into("WEB-INF/classes/static")
    }
}

tasks.bootWar {
    archiveFileName.set("mastersmith.war")
}

// 普通の（実行可能でない）WAR は作らない（PLT-080）
tasks.war {
    enabled = false
}

// テストの JVM にそろえる値を渡す（PLT-083・PLT-095）
val commonTestJvmArgs = listOf("-Duser.timezone=Asia/Tokyo", "-Dh2.compactThreads=1")

// 対象DB の結合テストのコンテナ（Testcontainers）が colima の Docker を見つけられるようにする
val colimaSocket = file("${System.getProperty("user.home")}/.colima/default/docker.sock")

// CI（環境変数 CI=true）か
val runningOnCi = System.getenv("CI").equals("true", ignoreCase = true)

/**
 * コンテナの実行環境の扱い（PLT-090・PLT-096）。手元で実行環境が無いときは、コンテナを使うテストのクラスだけを警告を出して飛ばし、
 * 飛ばしたクラスを最後に警告として並べる。required が true（CI・-PitTests の指定など）なら飛ばさずに失敗にする。
 * 判断はテストの側の JUnit の条件（cherry.mastersmith.targetdb.ContainerRuntimeCondition。拡張の自動の登録で効かせる）が行う。
 */
fun Test.useContainerRuntime(required: Boolean) {
    if (System.getenv("DOCKER_HOST").isNullOrEmpty() && colimaSocket.exists()) {
        environment("DOCKER_HOST", "unix://${colimaSocket.absolutePath}")
        environment("TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE", "/var/run/docker.sock")
    }
    val skipReport = layout.buildDirectory.file("container-runtime/$name-skipped.txt").get().asFile
    systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
    systemProperty("mastersmith.containers.required", required.toString())
    systemProperty("mastersmith.containers.skipReport", skipReport.absolutePath)
    doFirst {
        skipReport.delete()
    }
    doLast {
        if (skipReport.exists()) {
            val classes = skipReport.readLines().filter { it.isNotBlank() }.distinct().sorted()
            logger.warn("警告: コンテナの実行環境が無いため、次の ${classes.size} クラスのテストを飛ばしました（統合しないこと。PLT-090）:\n" +
                classes.joinToString("\n") { "  - $it" })
        }
    }
}

tasks.test {
    useJUnitPlatform()
    jvmArgs(commonTestJvmArgs)
    filter {
        includeTestsMatching("*Test")
    }
}

val integrationTest = tasks.register<Test>("integrationTest") {
    description = "結合テスト（名前が IT で終わるクラス）を流す"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    jvmArgs(commonTestJvmArgs)
    // 並べて流す JVM の数（-PitForks=<1〜8>。CI の手動の入力から渡す）
    val forks = (findProperty("itForks") as String?)?.toIntOrNull() ?: 1
    if (forks !in 1..8) {
        throw GradleException("itForks は 1〜8 の整数にしてください")
    }
    maxParallelForks = forks
    useJUnitPlatform {
        excludeTags("internal-db-postgres")
    }
    // -PitTests=<クラス名の形,...> を付けたときは当たる結合テストだけを流す（verifyQuick で使う。PLT-091）
    val itTests = findProperty("itTests") as String?
    // CI と -PitTests の指定のときは、コンテナの実行環境が無ければ飛ばさずに失敗にする（PLT-090・PLT-091）
    useContainerRuntime(required = runningOnCi || itTests != null)
    filter {
        if (itTests == null) {
            includeTestsMatching("*IT")
        } else {
            val patterns = itTests.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (patterns.isEmpty()) {
                throw GradleException("itTests に流す結合テストのクラス名の形を書いてください")
            }
            patterns.forEach { includeTestsMatching(it) }
            isFailOnNoMatchingTests = true
        }
    }
    shouldRunAfter(tasks.test)
}

// 内部DB を PostgreSQL にした結合テスト（必要なときに明示して流す。verify・CI の通常の実行には入れない。PLT-091）
val internalDbPostgresTest = tasks.register<Test>("internalDbPostgresTest") {
    description = "内部DB を PostgreSQL にした結合テスト（タグ internal-db-postgres）"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("internal-db-postgres")
    }
    jvmArgs(commonTestJvmArgs)
    // 手元でコンテナの実行環境が無ければ警告を出して飛ばし、CI では失敗にする（PLT-096）
    useContainerRuntime(required = runningOnCi)
    // 1件も流れなければ失敗にする（タグの付け忘れ・絞り込みの誤りを見逃さない。PLT-096）。
    // 実行環境が無くて飛ばしたときは、飛ばしたクラスの警告を出して通す
    val skipReport = layout.buildDirectory.file("container-runtime/$name-skipped.txt").get().asFile
    var executed = 0L
    addTestListener(object : TestListener {
        override fun beforeSuite(suite: TestDescriptor) {}
        override fun beforeTest(testDescriptor: TestDescriptor) {}
        override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {}
        override fun afterSuite(suite: TestDescriptor, result: TestResult) {
            if (suite.parent == null) {
                executed = result.testCount - result.skippedTestCount
            }
        }
    })
    doLast {
        if (executed == 0L && !skipReport.exists()) {
            throw GradleException("内部DB の PostgreSQL の結合テストが1件も流れませんでした（タグ internal-db-postgres。PLT-096）")
        }
    }
}

// ---- フォーマット（palantir-java-format・インデント 4・1行 120 文字）とライセンスヘッダー（PLT-090 の 1 の段） ----
spotless {
    java {
        target("src/**/*.java")
        palantirJavaFormat(libs.versions.palantir.java.format.get()).style("PALANTIR")
        licenseHeaderFile(rootProject.file("config/license-header-java.txt"))
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
    kotlinGradle {
        target("*.gradle.kts", "../*.gradle.kts")
        licenseHeaderFile(rootProject.file("config/license-header-java.txt"), "(plugins|import|rootProject|dependencyResolutionManagement|pluginManagement)")
    }
}

val frontendFormatCheck = tasks.register<Exec>("frontendFormatCheck") {
    group = "verification"
    description = "画面のフォーマット（Prettier）を確かめる"
    dependsOn(frontendInstall)
    workingDir = frontendDir
    commandLine(npm, "run", "format:check")
}

val frontendLintInstall = tasks.register<Exec>("frontendLintInstall") {
    group = "frontend"
    description = "画面の ESLint・Stylelint を lockfile どおりに入れる（frontend/lint。TypeScript 6 とともに分けて置く）"
    workingDir = frontendDir.resolve("lint")
    commandLine(npm, "ci")
    inputs.file(frontendDir.resolve("lint/package-lock.json"))
    outputs.dir(frontendDir.resolve("lint/node_modules"))
}

val frontendLint = tasks.register<Exec>("frontendLint") {
    group = "verification"
    description = "画面のリンタ（oxlint）"
    dependsOn(frontendInstall)
    workingDir = frontendDir
    commandLine(npm, "run", "lint")
}

val frontendEslint = tasks.register<Exec>("frontendEslint") {
    group = "verification"
    description = "画面のリンタ（ESLint。フックの決まり）"
    dependsOn(frontendInstall, frontendLintInstall)
    workingDir = frontendDir.resolve("lint")
    commandLine(npm, "run", "eslint")
}

val frontendStylelint = tasks.register<Exec>("frontendStylelint") {
    group = "verification"
    description = "画面のリンタ（Stylelint）"
    dependsOn(frontendLintInstall)
    workingDir = frontendDir.resolve("lint")
    commandLine(npm, "run", "stylelint")
}

// ---- カバレッジ（JaCoCo。単体＋結合。全体とすべてのパッケージごとに行 80%・分岐 70%。PLT-092） ----
jacoco {
    toolVersion = "0.8.16"
}

val coverageExcludes = listOf("**/MasterSmithApplication*", "**/*Properties.class", "**/*Properties$*.class")

val coverageReport = tasks.register<JacocoReport>("coverageReport") {
    group = "verification"
    description = "単体と結合のカバレッジの報告"
    executionData(tasks.test.get(), integrationTest.get())
    sourceSets(sourceSets.main.get())
    classDirectories.setFrom(files(sourceSets.main.get().output.classesDirs).asFileTree.matching { exclude(coverageExcludes) })
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(true)
    }
}

// verifyQuick の参考値（単体テストの記録だけ。判定しない。PLT-091）
val coverageQuickReport = tasks.register<JacocoReport>("coverageQuickReport") {
    group = "verification"
    description = "単体テストだけのカバレッジの参考値（build/reports/jacoco/quick）"
    executionData(tasks.test.get())
    sourceSets(sourceSets.main.get())
    classDirectories.setFrom(files(sourceSets.main.get().output.classesDirs).asFileTree.matching { exclude(coverageExcludes) })
    reports {
        csv.required.set(true)
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/quick/html"))
        csv.outputLocation.set(layout.buildDirectory.file("reports/jacoco/quick/quick.csv"))
    }
    doLast {
        var lm = 0L
        var lc = 0L
        var bm = 0L
        var bc = 0L
        layout.buildDirectory.file("reports/jacoco/quick/quick.csv").get().asFile.readLines().drop(1).forEach {
            val c = it.split(',')
            bm += c[5].toLong()
            bc += c[6].toLong()
            lm += c[7].toLong()
            lc += c[8].toLong()
        }
        logger.lifecycle("バックエンドのカバレッジ（単体だけの参考値・判定しない）: 行 %.1f%%・分岐 %.1f%%".format(
            100.0 * lc / maxOf(lm + lc, 1), 100.0 * bc / maxOf(bm + bc, 1)))
    }
}

val coverageCheck = tasks.register<JacocoCoverageVerification>("coverageCheck") {
    group = "verification"
    description = "カバレッジの下限（全体とパッケージごとに行 80%・分岐 70%）"
    dependsOn(coverageReport)
    executionData(tasks.test.get(), integrationTest.get())
    sourceSets(sourceSets.main.get())
    classDirectories.setFrom(files(sourceSets.main.get().output.classesDirs).asFileTree.matching { exclude(coverageExcludes) })
    violationRules {
        rule {
            element = "BUNDLE"
            limit { counter = "LINE"; minimum = "0.80".toBigDecimal() }
            limit { counter = "BRANCH"; minimum = "0.70".toBigDecimal() }
        }
        rule {
            element = "PACKAGE"
            limit { counter = "LINE"; minimum = "0.80".toBigDecimal() }
            limit { counter = "BRANCH"; minimum = "0.70".toBigDecimal() }
        }
    }
}

// ---- 安全の検査（SpotBugs＋FindSecBugs。本体だけ。PLT-093） ----
spotbugs {
    toolVersion.set(libs.versions.spotbugs.tool.get())
    ignoreFailures.set(true)
    excludeFilter.set(file("config/spotbugs-exclude.xml"))
}

tasks.named<com.github.spotbugs.snom.SpotBugsTask>("spotbugsTest") {
    enabled = false
}

tasks.named<com.github.spotbugs.snom.SpotBugsTask>("spotbugsMain") {
    reports.create("xml") { required.set(true) }
    reports.create("html") { required.set(true) }
}

// 確からしさ 1（High）か、パターンが SQL_・PREDICTABLE_RANDOM・SMTP_HEADER_INJECTION の指摘で失敗にする。ほかは警告だけ
val spotbugsGate = tasks.register("spotbugsGate") {
    group = "verification"
    description = "SpotBugs の指摘のうち統合を止めるものがあれば失敗にする"
    dependsOn("spotbugsMain")
    doLast {
        val report = layout.buildDirectory.file("reports/spotbugs/main.xml").get().asFile
        val text = report.readText()
        val bugs = Regex("<BugInstance [^>]*>").findAll(text).map { it.value }.toList()
        val blocking = bugs.filter {
            val type = Regex("type=\"([^\"]+)\"").find(it)?.groupValues?.get(1) ?: ""
            val priority = Regex("priority=\"(\\d)\"").find(it)?.groupValues?.get(1)
            priority == "1" || type.startsWith("SQL_") || type == "PREDICTABLE_RANDOM" || type == "SMTP_HEADER_INJECTION"
        }
        if (bugs.isNotEmpty()) logger.warn("SpotBugs の指摘: ${bugs.size} 件（統合を止めるもの ${blocking.size} 件）。$report")
        if (blocking.isNotEmpty()) {
            throw GradleException("SpotBugs が統合を止める指摘を出しました:\n" + blocking.joinToString("\n"))
        }
    }
}
