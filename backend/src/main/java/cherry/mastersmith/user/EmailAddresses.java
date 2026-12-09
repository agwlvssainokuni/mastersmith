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
import java.util.Locale;
import java.util.regex.Pattern;

/** メールアドレスの正規化と形（USR-005）。 */
public final class EmailAddresses {

    public static final int MAX_LENGTH = 254;
    private static final Pattern FORM = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private EmailAddresses() {}

    /** 前後の U+0020 以下の文字を除き、{@code Locale.ROOT} で小文字にそろえる。 */
    public static String normalize(String value) {
        return value == null ? null : trimControl(value).toLowerCase(Locale.ROOT);
    }

    private static String trimControl(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) <= ' ') {
            start++;
        }
        while (end > start && value.charAt(end - 1) <= ' ') {
            end--;
        }
        return value.substring(start, end);
    }

    /** 正規化した値が形に合うか（1〜254 文字で正規表現に合う）。 */
    public static boolean isValidNormalized(String normalized) {
        return normalized != null
                && !normalized.isEmpty()
                && normalized.length() <= MAX_LENGTH
                && FORM.matcher(normalized).matches();
    }

    /** 招待などの入力の検証（USR-005 の順）。誤りが無ければ null。 */
    public static String violation(String value) {
        if (value == null || value.isEmpty()) {
            return FieldViolation.REQUIRED;
        }
        if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            return FieldViolation.INVALID_CHARACTER;
        }
        String normalized = normalize(value);
        if (normalized.isEmpty()) {
            return FieldViolation.REQUIRED;
        }
        if (normalized.length() > MAX_LENGTH) {
            return FieldViolation.TOO_LONG;
        }
        if (!FORM.matcher(normalized).matches()) {
            return FieldViolation.INVALID_VALUE;
        }
        return null;
    }

    /** ログに出す伏せ字（ローカル部の先頭の1文字＋{@code ***}＋{@code @}＋ドメイン）。 */
    public static String mask(String email) {
        if (email == null) {
            return null;
        }
        int at = email.lastIndexOf('@');
        if (at <= 0) {
            return "***";
        }
        int firstEnd = email.offsetByCodePoints(0, 1);
        return email.substring(0, firstEnd) + "***" + email.substring(at);
    }
}
