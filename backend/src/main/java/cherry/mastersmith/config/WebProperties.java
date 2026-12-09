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

package cherry.mastersmith.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Web の設定（PLT-021）。
 *
 * @param baseUrl ベースURL（空なら要求から組み立てる）
 * @param trustForwardedHeaders 転送元のヘッダーを信頼するか（PLT-025）
 * @param maxRequestBodySize 要求の本文の大きさの上限（SEC-014）
 */
@ConfigurationProperties("mastersmith.web")
public record WebProperties(String baseUrl, boolean trustForwardedHeaders, DataSize maxRequestBodySize) {

    public WebProperties {
        if (maxRequestBodySize == null) {
            maxRequestBodySize = DataSize.ofMegabytes(1);
        }
        if (maxRequestBodySize.toBytes() < 1) {
            throw new IllegalArgumentException("mastersmith.web.max-request-body-size must be at least 1 byte");
        }
    }
}
