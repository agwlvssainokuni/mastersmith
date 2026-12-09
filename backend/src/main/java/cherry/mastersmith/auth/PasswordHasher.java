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

import cherry.mastersmith.user.Passwords;
import java.security.SecureRandom;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * パスワードのハッシュと照合（AUTH-060・AUTH-061）。どの経路でも bcrypt の照合を1回だけ行う。
 */
@Component
public class PasswordHasher {

    private static final Logger log = LoggerFactory.getLogger(PasswordHasher.class);

    private final BCryptPasswordEncoder encoder;
    private final String dummyHash;
    private final String dummyInput;

    public PasswordHasher(AuthSettings settings) {
        SecureRandom random = new SecureRandom();
        this.encoder = new BCryptPasswordEncoder(settings.bcryptCost(), random);
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        this.dummyInput = Base64.getEncoder().encodeToString(bytes);
        this.dummyHash = encoder.encode(dummyInput);
        long start = System.nanoTime();
        encoder.matches(dummyInput + "x", dummyHash);
        long millis = (System.nanoTime() - start) / 1_000_000L;
        if (millis < 100 || millis > 500) {
            log.atWarn()
                    .setMessage("bcrypt の照合の時間が目安（100〜500 ミリ秒）の外です。MASTERSMITH_AUTH_PASSWORD_BCRYPT_COST を見直してください")
                    .addKeyValue("verifyMillis", millis)
                    .addKeyValue("bcryptCost", settings.bcryptCost())
                    .log();
        } else {
            log.atInfo()
                    .setMessage("bcrypt の照合の時間を測りました")
                    .addKeyValue("verifyMillis", millis)
                    .addKeyValue("bcryptCost", settings.bcryptCost())
                    .log();
        }
    }

    /** ハッシュを作る（72 バイト以内であることは呼び出し側が確かめる）。 */
    public String hash(String password) {
        return encoder.encode(password);
    }

    /**
     * 照合する。ハッシュが無い（利用者がいない）・72 バイトを超えるときは、ダミーのハッシュと照合して「一致しない」とする。
     */
    public boolean matches(String password, String hash) {
        if (hash == null || password == null || Passwords.exceedsBcryptLimit(password)) {
            encoder.matches(dummyInput + "-", dummyHash);
            return false;
        }
        try {
            return encoder.matches(password, hash);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
