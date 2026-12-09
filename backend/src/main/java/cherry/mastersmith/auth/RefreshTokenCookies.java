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

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** リフレッシュトークンの Cookie（AUTH-030・AUTH-031・AUTH-037）。 */
@Component
public class RefreshTokenCookies {

    public static final String NAME = "mastersmith_refresh";
    public static final String PATH = "/api/auth/session";

    private final AuthSettings settings;

    public RefreshTokenCookies(AuthSettings settings) {
        this.settings = settings;
    }

    /** 発行の Cookie。 */
    public String issue(String value) {
        return build(value, settings.refreshTokenTtl());
    }

    /** 消す指示の Cookie（値を空、Max-Age=0）。 */
    public String clear() {
        return build("", Duration.ZERO);
    }

    private static String build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .path(PATH)
                .maxAge(maxAge)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .build()
                .toString();
    }

    /** 名前が一致し値が空・空白だけでない最初の Cookie の値。 */
    public static String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (NAME.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
