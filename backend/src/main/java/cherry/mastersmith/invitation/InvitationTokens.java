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

package cherry.mastersmith.invitation;

import cherry.mastersmith.auth.RefreshTokens;
import java.util.regex.Pattern;

/** 招待のトークン（USR-017）。値の作り方とハッシュはリフレッシュトークンと同じ。 */
public final class InvitationTokens {

    private static final Pattern SHAPE = Pattern.compile("[A-Za-z0-9_-]{43}");

    private InvitationTokens() {}

    public static String newValue() {
        return RefreshTokens.newValue();
    }

    public static byte[] hash(String token) {
        return RefreshTokens.hash(token);
    }

    /** 形が合うか。 */
    public static boolean hasValidShape(String token) {
        return token != null && SHAPE.matcher(token).matches();
    }
}
