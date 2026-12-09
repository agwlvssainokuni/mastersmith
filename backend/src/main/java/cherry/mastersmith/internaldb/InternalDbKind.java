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

/** 内部DB の種類（PLT-040・IDB-001）。 */
public enum InternalDbKind {
    H2("jdbc:h2:", "classpath:db/migration", null),
    POSTGRESQL("jdbc:postgresql:", "classpath:db/migration-postgresql", "SET lock_timeout = '2s'");

    private final String urlPrefix;
    private final String migrationLocation;
    private final String connectionInitSql;

    InternalDbKind(String urlPrefix, String migrationLocation, String connectionInitSql) {
        this.urlPrefix = urlPrefix;
        this.migrationLocation = migrationLocation;
        this.connectionInitSql = connectionInitSql;
    }

    public String urlPrefix() {
        return urlPrefix;
    }

    /** 移行の置き場。 */
    public String migrationLocation() {
        return migrationLocation;
    }

    /** 接続のたびに流す文（無ければ null）。 */
    public String connectionInitSql() {
        return connectionInitSql;
    }
}
