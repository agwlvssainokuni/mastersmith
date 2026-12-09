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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 対象DB の部品。設定は起動時に1回だけ点検し、どの場合も起動を続ける（BIZ-002・BIZ-003）。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TargetDbProperties.class)
public class TargetDbConfig {

    private static final Logger log = LoggerFactory.getLogger(TargetDbConfig.class);

    @Bean
    public TargetDbSettings targetDbSettings(TargetDbProperties properties) {
        TargetDbSettings settings = TargetDbSettings.evaluate(properties);
        if (settings.state() == TargetDbSettings.State.INVALID) {
            log.atWarn()
                    .setMessage("対象DB の設定に欠けか誤りがあるため、対象DB を使いません")
                    .addKeyValue("invalidSettings", String.join(",", settings.invalidItems()))
                    .log();
        }
        if (!settings.invalidWriteItems().isEmpty()) {
            log.atWarn()
                    .setMessage("対象DB の書き込みの設定に欠けか誤りがあるため、書き込みを使いません")
                    .addKeyValue("invalidSettings", String.join(",", settings.invalidWriteItems()))
                    .log();
        }
        return settings;
    }

    @Bean
    public TargetConnections targetConnections(TargetDbSettings settings) {
        return new TargetConnections(settings);
    }

    @Bean
    public TargetSchemaSource targetSchemaSource(TargetConnections connections) {
        return new SchemaSnapshotReader(connections);
    }
}
