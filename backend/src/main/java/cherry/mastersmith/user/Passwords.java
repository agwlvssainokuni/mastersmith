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

package cherry.mastersmith.user;

import cherry.mastersmith.common.error.FieldViolation;
import java.nio.charset.StandardCharsets;

/** パスワードの決まり（USR-008）。 */
public final class Passwords {

    public static final int MIN_CODE_POINTS = 12;
    public static final int MAX_UTF8_BYTES = 72;

    private Passwords() {}

    /** 新しく設定するパスワードの検証。誤りが無ければ null。 */
    public static String violation(String value) {
        if (value == null || value.isEmpty()) {
            return FieldViolation.REQUIRED;
        }
        if (value.codePointCount(0, value.length()) < MIN_CODE_POINTS) {
            return FieldViolation.TOO_SHORT;
        }
        if (exceedsBcryptLimit(value)) {
            return FieldViolation.TOO_LONG;
        }
        return null;
    }

    /** UTF-8 で 72 バイトを超えるか。 */
    public static boolean exceedsBcryptLimit(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES;
    }

    /** 確かめの値の検証。誤りが無ければ null。 */
    public static String confirmationViolation(String password, String confirmation) {
        if (confirmation == null || confirmation.isEmpty()) {
            return FieldViolation.REQUIRED;
        }
        return confirmation.equals(password) ? null : FieldViolation.MISMATCH;
    }
}
