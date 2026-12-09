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

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 対象DB の設定（BIZ-001）。不正な値でも起動を止めないよう、すべて文字で受けて {@link TargetDbSettings} で点検する。
 */
@ConfigurationProperties("mastersmith.target-db")
public record TargetDbProperties(
        String type,
        String host,
        String port,
        String database,
        String schema,
        String username,
        String password,
        String connectTimeout,
        QueryTimeout queryTimeout,
        String referenceReadTotal,
        Pool pool,
        Write write) {

    public record QueryTimeout(
            String generate, String compare, String list, String detail, String reference, String write) {}

    public record Pool(String maximumSize, String idleTimeout) {}

    public record WritePool(String maximumSize) {}

    public record Write(String username, String password, WritePool pool) {
        @Override
        public String toString() {
            return "Write[username=" + TargetDbSettings.mask(username) + ", password=" + TargetDbSettings.mask(password)
                    + "]";
        }
    }

    @Override
    public String toString() {
        return "TargetDbProperties[type=" + type + ", schema=" + schema + ", host=" + TargetDbSettings.mask(host)
                + ", port=" + TargetDbSettings.mask(port) + ", database=" + TargetDbSettings.mask(database)
                + ", username=" + TargetDbSettings.mask(username) + ", password=" + TargetDbSettings.mask(password)
                + ", write=" + write + "]";
    }
}
