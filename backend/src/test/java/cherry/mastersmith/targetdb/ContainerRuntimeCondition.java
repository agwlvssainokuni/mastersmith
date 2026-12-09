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
package cherry.mastersmith.targetdb;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

/**
 * コンテナの実行環境が無いときの、コンテナを使うテスト（{@link TargetDbContainers} を使うクラス）の扱い（PLT-090・PLT-096）。
 *
 * <ul>
 *   <li>実行環境があれば、そのまま流す。
 *   <li>無いとき、飛ばしてよい場面（手元の全件の実行）なら、警告を出してクラスごと飛ばす（黙って飛ばさない）。飛ばしたクラスは
 *       システムプロパティ {@value #SKIP_REPORT_PROPERTY} のファイルに書き、Gradle が最後に警告として出す。
 *   <li>無いとき、飛ばせない場面（CI＝環境変数 {@code CI=true}、またはシステムプロパティ {@value #REQUIRED_PROPERTY}＝{@code true}）なら、
 *       失敗にする。
 * </ul>
 *
 * <p>JUnit の拡張の自動の登録（{@code junit.jupiter.extensions.autodetection.enabled}）で、結合テストの Gradle のタスクだけに効かせる。
 */
public class ContainerRuntimeCondition implements ExecutionCondition {

    /** 飛ばさずに失敗にするかのシステムプロパティ。 */
    public static final String REQUIRED_PROPERTY = "mastersmith.containers.required";

    /** 飛ばしたクラスを書き出すファイルのシステムプロパティ。 */
    public static final String SKIP_REPORT_PROPERTY = "mastersmith.containers.skipReport";

    private static final byte[] MARKER =
            TargetDbContainers.class.getName().replace('.', '/').getBytes(StandardCharsets.UTF_8);

    private static final Map<Class<?>, Boolean> USES_CONTAINERS = new ConcurrentHashMap<>();

    private static volatile Boolean available;

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        if (context.getTestMethod().isPresent() || context.getTestClass().isEmpty()) {
            return ConditionEvaluationResult.enabled("クラスの単位で判断する");
        }
        Class<?> testClass = context.getTestClass().get();
        if (!usesContainers(testClass)) {
            return ConditionEvaluationResult.enabled("コンテナを使わない");
        }
        if (isAvailable()) {
            return ConditionEvaluationResult.enabled("コンテナの実行環境がある");
        }
        if (isRequired()) {
            throw new IllegalStateException("コンテナの実行環境（Docker 互換）が見つかりません。" + testClass.getName()
                    + " は CI・-PitTests の指定・内部DB の PostgreSQL の結合テストの CI では飛ばせません。"
                    + "colima などを起動するか DOCKER_HOST を設定してください");
        }
        String reason = "コンテナの実行環境が無いため飛ばしました（PLT-090）: " + testClass.getName();
        System.err.println("WARN " + reason);
        report(testClass.getName());
        return ConditionEvaluationResult.disabled(reason);
    }

    static boolean isRequired() {
        return "true".equalsIgnoreCase(System.getenv("CI")) || Boolean.getBoolean(REQUIRED_PROPERTY);
    }

    static boolean isAvailable() {
        Boolean result = available;
        if (result == null) {
            synchronized (ContainerRuntimeCondition.class) {
                result = available;
                if (result == null) {
                    try {
                        result = DockerClientFactory.instance().isDockerAvailable();
                    } catch (RuntimeException | LinkageError e) {
                        result = false;
                    }
                    available = result;
                }
            }
        }
        return result;
    }

    /** クラス（とその親）のクラスファイルが {@link TargetDbContainers} を参照するか。 */
    static boolean usesContainers(Class<?> testClass) {
        for (Class<?> c = testClass; c != null && c != Object.class; c = c.getSuperclass()) {
            if (USES_CONTAINERS.computeIfAbsent(c, ContainerRuntimeCondition::referencesMarker)) {
                return true;
            }
        }
        return false;
    }

    private static boolean referencesMarker(Class<?> c) {
        String resource = c.getName().replace('.', '/') + ".class";
        ClassLoader loader = c.getClassLoader();
        if (loader == null) {
            return false;
        }
        try (InputStream in = loader.getResourceAsStream(resource)) {
            if (in == null) {
                return false;
            }
            return indexOf(in.readAllBytes(), MARKER) >= 0;
        } catch (IOException e) {
            return false;
        }
    }

    static int indexOf(byte[] data, byte[] pattern) {
        outer:
        for (int i = 0; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static synchronized void report(String className) {
        String path = System.getProperty(SKIP_REPORT_PROPERTY);
        if (path == null || path.isBlank()) {
            return;
        }
        try {
            Path file = Path.of(path);
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(
                    file,
                    className + System.lineSeparator(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("WARN 飛ばしたテストの記録を書けませんでした: " + e.getClass().getName());
        }
    }
}
