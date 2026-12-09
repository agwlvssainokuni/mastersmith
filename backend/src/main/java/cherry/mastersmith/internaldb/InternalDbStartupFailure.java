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
package cherry.mastersmith.internaldb;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;

/**
 * 内部DB の起動の失敗を分類し、ERROR を1件だけ記録する（PLT-031・IDB-038）。
 *
 * <p>接続先・利用者名・パスワード・例外の文は、どのキーにも入れない。
 */
public final class InternalDbStartupFailure {

    private static final Logger log = LoggerFactory.getLogger(InternalDbStartupFailure.class);

    static final String MESSAGE = "Internal DB startup failed";
    static final String SETTING_NAME = "spring.datasource.url";
    static final String SUPPORTED_KINDS = "H2,POSTGRESQL";
    private static final int MAX_DEPTH = 10;

    private static final Pattern MIGRATE_VERSION = Pattern.compile("V(\\d+)__");
    private static final Pattern VALIDATE_VERSION = Pattern.compile("migration version (\\d+)");

    /** 分類の結果。 */
    public record Classification(InternalDbFailureKind kind, String sqlState, String migrationVersion) {}

    private InternalDbStartupFailure() {}

    /** 例外を分類する。 */
    public static Classification classify(Throwable failure) {
        List<Throwable> chain = chain(failure);
        String sqlState = firstSqlState(chain);
        if (sqlState != null && (sqlState.startsWith("08") || sqlState.startsWith("28") || sqlState.startsWith("3D"))) {
            return new Classification(InternalDbFailureKind.CONNECTION_FAILED, sqlState, null);
        }
        for (Throwable t : chain) {
            if (isClass(t, "FlywayMigrateException")) {
                return new Classification(
                        InternalDbFailureKind.MIGRATION_FAILED, sqlState, find(MIGRATE_VERSION, t.getMessage()));
            }
        }
        if ("55P03".equals(sqlState)) {
            return new Classification(InternalDbFailureKind.MIGRATION_FAILED, sqlState, null);
        }
        for (Throwable t : chain) {
            if (isClass(t, "FlywayValidateException")) {
                return new Classification(
                        InternalDbFailureKind.MIGRATION_VALIDATION_FAILED,
                        sqlState,
                        find(VALIDATE_VERSION, t.getMessage()));
            }
        }
        return new Classification(InternalDbFailureKind.UNKNOWN, sqlState, null);
    }

    /** 例外の連なりから分類して ERROR を1件出し、起動を止める例外を返す。 */
    public static InternalDbStartupException report(Throwable failure) {
        Classification c = classify(failure);
        LoggingEventBuilder event = log.atError()
                .setMessage(MESSAGE)
                .addKeyValue("failureKind", c.kind().name());
        event.addKeyValue("exceptionTypes", exceptionTypes(failure));
        if (c.sqlState() != null) {
            event.addKeyValue("sqlState", c.sqlState());
        }
        if (c.migrationVersion() != null) {
            event.addKeyValue("migrationVersion", c.migrationVersion());
        }
        event.log();
        return new InternalDbStartupException(c.kind());
    }

    /** 接続先の誤り（空・対応しない種類）を ERROR を1件出して返す。 */
    public static InternalDbStartupException reportUrlProblem(InternalDbFailureKind kind) {
        log.atError()
                .setMessage(MESSAGE)
                .addKeyValue("failureKind", kind.name())
                .addKeyValue("settingName", SETTING_NAME)
                .addKeyValue("supportedKinds", SUPPORTED_KINDS)
                .log();
        return new InternalDbStartupException(kind);
    }

    static String exceptionTypes(Throwable failure) {
        List<String> names = new ArrayList<>();
        for (Throwable t : chain(failure)) {
            names.add(t.getClass().getName());
        }
        return String.join(",", names);
    }

    private static List<Throwable> chain(Throwable failure) {
        List<Throwable> chain = new ArrayList<>();
        Map<Throwable, Boolean> seen = new IdentityHashMap<>();
        Throwable t = failure;
        while (t != null && chain.size() < MAX_DEPTH && seen.put(t, Boolean.TRUE) == null) {
            chain.add(t);
            t = t.getCause();
        }
        return chain;
    }

    private static String firstSqlState(List<Throwable> chain) {
        for (Throwable t : chain) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    private static boolean isClass(Throwable t, String simpleName) {
        for (Class<?> c = t.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getSimpleName().equals(simpleName)) {
                return true;
            }
        }
        return false;
    }

    private static String find(Pattern pattern, String message) {
        if (message == null) {
            return null;
        }
        Matcher m = pattern.matcher(message);
        return m.find() ? m.group(1) : null;
    }
}
