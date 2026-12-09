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

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * DSL の設定（DSL-072・DSL-089）。範囲の外は起動を止める。
 *
 * @param maxSubmitSize 投入の API の本文の上限
 * @param historyLimit 適用の履歴の件数の上限
 */
@ConfigurationProperties("mastersmith.dsl")
public record DslProperties(DataSize maxSubmitSize, Integer historyLimit) {

    public DslProperties {
        if (maxSubmitSize == null) {
            maxSubmitSize = DataSize.ofMegabytes(10);
        }
        if (maxSubmitSize.toBytes() < 1) {
            throw new IllegalArgumentException("MASTERSMITH_DSL_MAX_SUBMIT_SIZE must be at least 1 byte");
        }
        if (historyLimit == null) {
            historyLimit = 20;
        }
        if (historyLimit < 1) {
            throw new IllegalArgumentException("MASTERSMITH_DSL_HISTORY_LIMIT must be at least 1");
        }
    }
}
