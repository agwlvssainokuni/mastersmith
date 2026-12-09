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

package cherry.mastersmith.health;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ヘルスチェックの設定（PLT-021）。
 *
 * @param dbTimeout 内部DB の確認の制限時間
 */
@ConfigurationProperties("mastersmith.health")
public record HealthProperties(Duration dbTimeout) {

    public HealthProperties {
        if (dbTimeout == null) {
            dbTimeout = Duration.ofSeconds(2);
        }
        if (dbTimeout.isNegative() || dbTimeout.isZero()) {
            throw new IllegalArgumentException("mastersmith.health.db-timeout must be positive");
        }
    }
}
