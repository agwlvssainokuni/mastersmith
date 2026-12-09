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
import java.util.Base64;

/**
 * 検証済みの認証の設定（AUTH-002・AUTH-003）。範囲の外の値は起動を止める。誤りの文には設定の名前と範囲だけを載せる。
 */
public final class AuthSettings {

    static final int MIN_KEY_BYTES = 32;

    private final byte[] signingKey;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;
    private final int lockThreshold;
    private final Duration lockDuration;
    private final int bcryptCost;
    private final Duration cleanupRetention;

    public AuthSettings(AuthProperties p) {
        this.signingKey = decodeKey(p.signingKey());
        this.accessTokenTtl = positive(p.accessTokenTtl(), Duration.ofMinutes(5), "MASTERSMITH_AUTH_ACCESS_TOKEN_TTL");
        this.refreshTokenTtl = positive(p.refreshTokenTtl(), Duration.ofHours(24), "MASTERSMITH_AUTH_REFRESH_TOKEN_TTL");
        this.lockThreshold = p.lockThreshold() == null ? 5 : p.lockThreshold();
        if (lockThreshold < 1) {
            throw new IllegalStateException("MASTERSMITH_AUTH_LOCK_THRESHOLD must be at least 1");
        }
        this.lockDuration = positive(p.lockDuration(), Duration.ofMinutes(30), "MASTERSMITH_AUTH_LOCK_DURATION");
        this.bcryptCost = p.passwordBcryptCost() == null ? 12 : p.passwordBcryptCost();
        if (bcryptCost < 4 || bcryptCost > 31) {
            throw new IllegalStateException("MASTERSMITH_AUTH_PASSWORD_BCRYPT_COST must be between 4 and 31");
        }
        Duration retention = p.refreshTokenCleanupRetention() == null
                ? Duration.ofDays(7)
                : p.refreshTokenCleanupRetention();
        if (retention.isNegative()) {
            throw new IllegalStateException("MASTERSMITH_AUTH_REFRESH_TOKEN_CLEANUP_RETENTION must not be negative");
        }
        this.cleanupRetention = retention;
    }

    private static byte[] decodeKey(String value) {
        String message = "MASTERSMITH_AUTH_SIGNING_KEY must be a Base64 value that decodes to at least "
                + MIN_KEY_BYTES + " bytes";
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(message);
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(value.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(message);
        }
        if (decoded.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(message);
        }
        return decoded;
    }

    private static Duration positive(Duration value, Duration fallback, String name) {
        Duration d = value == null ? fallback : value;
        if (d.isNegative() || d.isZero()) {
            throw new IllegalStateException(name + " must be positive");
        }
        return d;
    }

    byte[] signingKey() {
        return signingKey.clone();
    }

    public Duration accessTokenTtl() {
        return accessTokenTtl;
    }

    public Duration refreshTokenTtl() {
        return refreshTokenTtl;
    }

    public int lockThreshold() {
        return lockThreshold;
    }

    public Duration lockDuration() {
        return lockDuration;
    }

    public int bcryptCost() {
        return bcryptCost;
    }

    public Duration cleanupRetention() {
        return cleanupRetention;
    }

    @Override
    public String toString() {
        return "AuthSettings[***]";
    }
}
