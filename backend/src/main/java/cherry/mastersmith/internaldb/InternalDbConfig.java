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

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 内部DB の種類の判断・接続プール・移行（PLT-030 の 2・3、PLT-040〜042）。 */
@Configuration(proxyBeanMethods = false)
public class InternalDbConfig {

    private static final Logger log = LoggerFactory.getLogger(InternalDbConfig.class);

    /** 接続先の URL から種類を決める。決められなければ ERROR を1件出して起動を止める。 */
    @Bean
    public InternalDbKind internalDbKind(DataSourceProperties properties) {
        InternalDbKind kind;
        try {
            kind = InternalDbUrlResolver.resolve(properties.getUrl());
        } catch (InternalDbStartupException e) {
            throw InternalDbStartupFailure.reportUrlProblem(e.failureKind());
        }
        log.atInfo()
                .setMessage("Internal DB kind resolved")
                .addKeyValue("internalDbKind", kind.name())
                .log();
        return kind;
    }

    /** 内部DB の接続プール。設定は {@code spring.datasource.hikari.*} から当てる。 */
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    public HikariDataSource dataSource(DataSourceProperties properties, InternalDbKind kind) {
        HikariDataSource dataSource = properties
                .initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
        if (kind.connectionInitSql() != null) {
            dataSource.setConnectionInitSql(kind.connectionInitSql());
        }
        return dataSource;
    }

    /** 種類ごとの移行の置き場を使う。 */
    @Bean
    public FlywayConfigurationCustomizer internalDbFlywayLocations(InternalDbKind kind) {
        return configuration -> configuration.locations(kind.migrationLocation());
    }

    /** 移行を当て、成功は INFO を1行、失敗は ERROR を1件出して起動を止める。 */
    @Bean
    public FlywayMigrationStrategy internalDbMigrationStrategy() {
        return flyway -> {
            long start = System.nanoTime();
            MigrateResult result;
            try {
                result = flyway.migrate();
            } catch (RuntimeException e) {
                throw InternalDbStartupFailure.report(e);
            }
            long millis = (System.nanoTime() - start) / 1_000_000L;
            log.atInfo()
                    .setMessage("Internal DB migration finished")
                    .addKeyValue("migrationMillis", millis)
                    .addKeyValue("migrationCount", result.migrationsExecuted)
                    .log();
        };
    }
}
