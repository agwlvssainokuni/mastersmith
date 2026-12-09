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

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.boot.convert.DurationStyle;

/**
 * 点検した対象DB の設定（BIZ-002・BIZ-003）。起動時に1回だけ決め、動いている間は変わらない。接続情報は文字列にするとき伏せる（BIZ-007）。
 */
public final class TargetDbSettings {

    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9._-]+|\\[[0-9A-Fa-f:.]+\\]");
    private static final Pattern PORT = Pattern.compile("[0-9]{1,5}");
    private static final String PREFIX = "mastersmith.target-db.";

    /** 読み取りの状態。 */
    public enum State {
        NOT_USED,
        INVALID,
        USABLE
    }

    /** 文の待ちの目的。 */
    public enum Purpose {
        GENERATE,
        COMPARE,
        LIST,
        DETAIL,
        REFERENCE,
        WRITE
    }

    private final State state;
    private final List<String> invalidItems;
    private final List<String> invalidWriteItems;
    private final boolean writeEnabled;
    private final DbProduct product;
    private final String host;
    private final int port;
    private final String database;
    private final String schema;
    private final String username;
    private final String password;
    private final String writeUsername;
    private final String writePassword;
    private final Duration connectTimeout;
    private final Duration generate;
    private final Duration compare;
    private final Duration list;
    private final Duration detail;
    private final Duration reference;
    private final Duration write;
    private final Duration referenceReadTotal;
    private final int poolMaximumSize;
    private final Duration poolIdleTimeout;
    private final int writePoolMaximumSize;

    private TargetDbSettings(Builder b) {
        this.state = b.state;
        this.invalidItems = List.copyOf(b.invalid);
        this.invalidWriteItems = List.copyOf(b.invalidWrite);
        this.writeEnabled = b.writeEnabled;
        this.product = b.product;
        this.host = b.host;
        this.port = b.port;
        this.database = b.database;
        this.schema = b.schema;
        this.username = b.username;
        this.password = b.password;
        this.writeUsername = b.writeUsername;
        this.writePassword = b.writePassword;
        this.connectTimeout = b.connectTimeout;
        this.generate = b.generate;
        this.compare = b.compare;
        this.list = b.list;
        this.detail = b.detail;
        this.reference = b.reference;
        this.write = b.write;
        this.referenceReadTotal = b.referenceReadTotal;
        this.poolMaximumSize = b.poolMaximumSize;
        this.poolIdleTimeout = b.poolIdleTimeout;
        this.writePoolMaximumSize = b.writePoolMaximumSize;
    }

    private static final class Builder {
        State state;
        List<String> invalid = new ArrayList<>();
        List<String> invalidWrite = new ArrayList<>();
        boolean writeEnabled;
        DbProduct product;
        String host;
        int port;
        String database;
        String schema;
        String username;
        String password;
        String writeUsername;
        String writePassword;
        Duration connectTimeout;
        Duration generate;
        Duration compare;
        Duration list;
        Duration detail;
        Duration reference;
        Duration write;
        Duration referenceReadTotal;
        int poolMaximumSize;
        Duration poolIdleTimeout;
        int writePoolMaximumSize;
    }

    static String mask(String value) {
        return value == null || value.isEmpty() ? "(empty)" : "***";
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static Duration duration(String value, Duration fallback, List<String> invalid, String name) {
        if (blank(value)) {
            return fallback;
        }
        try {
            return DurationStyle.detectAndParse(value.strip());
        } catch (RuntimeException e) {
            invalid.add(PREFIX + name);
            return fallback;
        }
    }

    private static int integer(String value, int fallback, List<String> invalid, String name) {
        if (blank(value)) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            invalid.add(PREFIX + name);
            return fallback;
        }
    }

    /** 設定を点検する。 */
    public static TargetDbSettings evaluate(TargetDbProperties p) {
        Builder b = new Builder();
        TargetDbProperties.QueryTimeout qt = p.queryTimeout() == null
                ? new TargetDbProperties.QueryTimeout(null, null, null, null, null, null)
                : p.queryTimeout();
        TargetDbProperties.Pool pool = p.pool() == null ? new TargetDbProperties.Pool(null, null) : p.pool();
        TargetDbProperties.Write w = p.write() == null ? new TargetDbProperties.Write(null, null, null) : p.write();
        String[] seven = {p.type(), p.host(), p.port(), p.database(), p.schema(), p.username(), p.password()};
        boolean allBlank = true;
        for (String v : seven) {
            allBlank &= blank(v);
        }
        if (allBlank) {
            b.state = State.NOT_USED;
            return new TargetDbSettings(b);
        }
        List<String> invalid = b.invalid;
        String type = blank(p.type()) ? "" : p.type().strip().toLowerCase(Locale.ROOT);
        switch (type) {
            case "mysql" -> b.product = DbProduct.MYSQL;
            case "mariadb" -> b.product = DbProduct.MARIADB;
            case "postgresql" -> b.product = DbProduct.POSTGRESQL;
            default -> invalid.add(PREFIX + "type");
        }
        if (blank(p.host()) || !HOST.matcher(p.host()).matches()) {
            invalid.add(PREFIX + "host");
        } else {
            b.host = p.host();
        }
        if (blank(p.port())
                || !PORT.matcher(p.port()).matches()
                || Integer.parseInt(p.port()) < 1
                || Integer.parseInt(p.port()) > 65535) {
            invalid.add(PREFIX + "port");
        } else {
            b.port = Integer.parseInt(p.port());
        }
        if (blank(p.database())
                || p.database()
                        .chars()
                        .anyMatch(c -> "/?&;#@=:\\'\"".indexOf(c) >= 0
                                || Character.isWhitespace(c)
                                || Character.isISOControl(c))) {
            invalid.add(PREFIX + "database");
        } else {
            b.database = p.database();
        }
        if (blank(p.schema())) {
            invalid.add(PREFIX + "schema");
        } else {
            b.schema = p.schema();
        }
        if (blank(p.username())) {
            invalid.add(PREFIX + "username");
        } else {
            b.username = p.username();
        }
        if (blank(p.password())) {
            invalid.add(PREFIX + "password");
        } else {
            b.password = p.password();
        }
        b.connectTimeout = duration(p.connectTimeout(), Duration.ofSeconds(3), invalid, "connect-timeout");
        if (b.connectTimeout.toMillis() < 250) {
            invalid.add(PREFIX + "connect-timeout");
        }
        b.generate = atLeastSecond(
                duration(qt.generate(), Duration.ofSeconds(20), invalid, "query-timeout.generate"),
                invalid,
                "query-timeout.generate");
        b.compare = atLeastSecond(
                duration(qt.compare(), Duration.ofSeconds(5), invalid, "query-timeout.compare"),
                invalid,
                "query-timeout.compare");
        b.list = atLeastSecond(
                duration(qt.list(), Duration.ofSeconds(5), invalid, "query-timeout.list"),
                invalid,
                "query-timeout.list");
        b.detail = atLeastSecond(
                duration(qt.detail(), Duration.ofSeconds(5), invalid, "query-timeout.detail"),
                invalid,
                "query-timeout.detail");
        b.reference = atLeastSecond(
                duration(qt.reference(), Duration.ofSeconds(5), invalid, "query-timeout.reference"),
                invalid,
                "query-timeout.reference");
        b.referenceReadTotal = atLeastSecond(
                duration(p.referenceReadTotal(), Duration.ofSeconds(10), invalid, "reference-read-total"),
                invalid,
                "reference-read-total");
        b.poolMaximumSize = integer(pool.maximumSize(), 10, invalid, "pool.maximum-size");
        if (b.poolMaximumSize < 1 && !invalid.contains(PREFIX + "pool.maximum-size")) {
            invalid.add(PREFIX + "pool.maximum-size");
        }
        b.poolIdleTimeout = duration(pool.idleTimeout(), Duration.ofSeconds(60), invalid, "pool.idle-timeout");
        if (b.poolIdleTimeout.compareTo(Duration.ofSeconds(10)) < 0
                && !invalid.contains(PREFIX + "pool.idle-timeout")) {
            invalid.add(PREFIX + "pool.idle-timeout");
        }
        b.state = invalid.isEmpty() ? State.USABLE : State.INVALID;
        // 書き込み（BIZ-003）
        List<String> invalidWrite = b.invalidWrite;
        boolean userBlank = blank(w.username());
        boolean passBlank = blank(w.password());
        b.write = duration(qt.write(), Duration.ofSeconds(5), invalidWrite, "query-timeout.write");
        b.writePoolMaximumSize =
                integer(w.pool() == null ? null : w.pool().maximumSize(), 5, invalidWrite, "write.pool.maximum-size");
        if (userBlank && passBlank || b.state != State.USABLE) {
            invalidWrite.clear();
            b.writeEnabled = false;
            return new TargetDbSettings(b);
        }
        if (userBlank) {
            invalidWrite.add(PREFIX + "write.username");
        }
        if (passBlank) {
            invalidWrite.add(PREFIX + "write.password");
        }
        if (b.write.getSeconds() < 1 && !invalidWrite.contains(PREFIX + "query-timeout.write")) {
            invalidWrite.add(PREFIX + "query-timeout.write");
        }
        if (b.writePoolMaximumSize < 1 && !invalidWrite.contains(PREFIX + "write.pool.maximum-size")) {
            invalidWrite.add(PREFIX + "write.pool.maximum-size");
        }
        b.writeEnabled = invalidWrite.isEmpty();
        if (b.writeEnabled) {
            b.writeUsername = w.username();
            b.writePassword = w.password();
        }
        return new TargetDbSettings(b);
    }

    private static Duration atLeastSecond(Duration value, List<String> invalid, String name) {
        if (value.getSeconds() < 1 && !invalid.contains(PREFIX + name)) {
            invalid.add(PREFIX + name);
        }
        return value;
    }

    public State state() {
        return state;
    }

    public boolean usable() {
        return state == State.USABLE;
    }

    public List<String> invalidItems() {
        return invalidItems;
    }

    public List<String> invalidWriteItems() {
        return invalidWriteItems;
    }

    public boolean writeEnabled() {
        return writeEnabled;
    }

    public DbProduct product() {
        return product;
    }

    public String schema() {
        return schema;
    }

    /** JDBC の URL（資格情報を入れない）。 */
    String jdbcUrl() {
        String scheme = switch (product) {
            case MYSQL -> "mysql";
            case MARIADB -> "mariadb";
            case POSTGRESQL -> "postgresql";
        };
        return "jdbc:" + scheme + "://" + host + ":" + port + "/" + database;
    }

    String username() {
        return username;
    }

    String password() {
        return password;
    }

    String writeUsername() {
        return writeUsername;
    }

    String writePassword() {
        return writePassword;
    }

    public Duration connectTimeout() {
        return connectTimeout;
    }

    public Duration referenceReadTotal() {
        return referenceReadTotal;
    }

    int poolMaximumSize() {
        return poolMaximumSize;
    }

    Duration poolIdleTimeout() {
        return poolIdleTimeout;
    }

    int writePoolMaximumSize() {
        return writePoolMaximumSize;
    }

    /** 目的ごとの文1回の待ち。 */
    public Duration timeout(Purpose purpose) {
        return switch (purpose) {
            case GENERATE -> generate;
            case COMPARE -> compare;
            case LIST -> list;
            case DETAIL -> detail;
            case REFERENCE -> reference;
            case WRITE -> write;
        };
    }

    /** 読み取りの通信の待ち（生成・照合・一覧・詳細・参照先の最大 + 5 秒）。 */
    Duration readSocketTimeout() {
        Duration max = generate;
        for (Duration d : List.of(compare, list, detail, reference)) {
            if (d.compareTo(max) > 0) {
                max = d;
            }
        }
        return max.plusSeconds(5);
    }

    @Override
    public String toString() {
        return "TargetDbSettings[state=" + state + ", product=" + product + ", schema=" + schema + ", host="
                + mask(host) + ", port=" + (port == 0 ? "(empty)" : "***") + ", database=" + mask(database)
                + ", username=" + mask(username) + ", password=" + mask(password) + ", writeUsername="
                + mask(writeUsername) + ", writePassword=" + mask(writePassword) + ", connectTimeout=" + connectTimeout
                + "]";
    }
}
