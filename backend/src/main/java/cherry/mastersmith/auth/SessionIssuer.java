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

import cherry.mastersmith.user.UserRecord;
import java.time.Instant;
import org.springframework.stereotype.Component;

/** 新しいリフレッシュトークン（行）とアクセストークンを発行する（AUTH-024・AUTH-028）。 */
@Component
public class SessionIssuer {

    private final RefreshTokenRepository refreshTokens;
    private final AccessTokenService accessTokens;
    private final AuthSettings settings;

    public SessionIssuer(
            RefreshTokenRepository refreshTokens, AccessTokenService accessTokens, AuthSettings settings) {
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.settings = settings;
    }

    public SessionTokens issue(UserRecord user, Instant now) {
        String refresh = RefreshTokens.newValue();
        refreshTokens.insert(user.userId(), RefreshTokens.hash(refresh), now, now.plus(settings.refreshTokenTtl()));
        return new SessionTokens(accessTokens.issue(user.userId()), refresh, user);
    }
}
