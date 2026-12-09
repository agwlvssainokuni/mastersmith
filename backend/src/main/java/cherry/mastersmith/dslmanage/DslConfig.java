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

package cherry.mastersmith.dslmanage;

import cherry.mastersmith.dsl.DslLoader;
import cherry.mastersmith.dsl.DslSchemaValidator;
import cherry.mastersmith.targetdb.TargetDbException;
import cherry.mastersmith.targetdb.TargetSchemaSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** DSL の部品。同梱の JSON Schema は起動時に1回だけ読み、組み立てたものを使い回す（DSL-031）。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DslProperties.class)
public class DslConfig {

    @Bean
    public DslLoader dslLoader() {
        return new DslLoader(DslSchemaValidator.bundled());
    }

    /** 対象DB の読み取りが無いときの代わり（常に「設定が無い」）。 */
    @Bean
    @ConditionalOnMissingBean(TargetSchemaSource.class)
    public TargetSchemaSource unconfiguredTargetSchemaSource() {
        return purpose -> {
            throw new TargetDbException(TargetDbException.Reason.UNCONFIGURED);
        };
    }
}
