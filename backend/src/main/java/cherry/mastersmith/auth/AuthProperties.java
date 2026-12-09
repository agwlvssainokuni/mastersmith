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

package cherry.mastersmith.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 認証の設定（AUTH-001）。値の検証は {@link AuthSettings} で行う（誤りの文に値を載せないため、結び付けの段では検証しない）。
 */
@ConfigurationProperties("mastersmith.auth")
public record AuthProperties(
        String signingKey,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Integer lockThreshold,
        Duration lockDuration,
        Integer passwordBcryptCost,
        String initialAdminEmail,
        String initialAdminPassword,
        Duration refreshTokenCleanupRetention,
        String refreshTokenCleanupCron) {

    @Override
    public String toString() {
        return "AuthProperties[***]";
    }
}
