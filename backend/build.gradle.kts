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
    java
    war
    alias(libs.plugins.spring.boot)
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
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.mariadb)
    runtimeOnly("com.mysql:mysql-connector-j")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")

    providedRuntime("org.springframework.boot:spring-boot-starter-tomcat")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
    testImplementation(libs.greenmail.junit5)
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

fun Test.useContainerRuntime() {
    if (System.getenv("DOCKER_HOST").isNullOrEmpty() && colimaSocket.exists()) {
        environment("DOCKER_HOST", "unix://${colimaSocket.absolutePath}")
        environment("TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE", "/var/run/docker.sock")
    }
}

tasks.test {
    useJUnitPlatform()
    jvmArgs(commonTestJvmArgs)
    filter {
        includeTestsMatching("*Test")
    }
}

val integrationTest by tasks.registering(Test::class) {
    description = "結合テスト（名前が IT で終わるクラス）を流す"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    jvmArgs(commonTestJvmArgs)
    useContainerRuntime()
    filter {
        includeTestsMatching("*IT")
    }
    shouldRunAfter(tasks.test)
}
