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

/**
 * ログイン・更新の成功で発行したトークンと、応答に載せる利用者。
 *
 * @param accessToken アクセストークン
 * @param refreshToken リフレッシュトークンの値（Cookie で渡す）
 * @param user 利用者（応答を作る時点の内部DB の値）
 */
public record SessionTokens(AccessTokenService.IssuedToken accessToken, String refreshToken, UserRecord user) {

    @Override
    public String toString() {
        return "SessionTokens[***]";
    }
}
