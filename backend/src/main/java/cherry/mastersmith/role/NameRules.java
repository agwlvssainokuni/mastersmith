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
package cherry.mastersmith.role;

import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.user.UserInputRules;
import java.util.Locale;

/** ロールとグループの名前（ROLE-004）と、権限の対象の名前（ROLE-030）の決まり。 */
public final class NameRules {

    public static final int NAME_MAX = 64;
    public static final int TARGET_NAME_MAX = 128;

    private NameRules() {}

    /** 前後の White_Space を除いた値。 */
    public static String normalize(String value) {
        return UserInputRules.stripWhiteSpace(value);
    }

    /** 一意の判定の鍵（言語に依らない小文字化）。 */
    public static String key(String normalized) {
        return normalized.toLowerCase(Locale.ROOT);
    }

    /** ロール・グループの名前の検証。誤りが無ければ null。 */
    public static String violation(String value) {
        if (value == null) {
            return FieldViolation.REQUIRED;
        }
        String stripped = normalize(value);
        if (stripped.codePoints()
                .allMatch(cp -> UserInputRules.isWhiteSpace(cp) || Character.getType(cp) == Character.FORMAT)) {
            return FieldViolation.REQUIRED;
        }
        if (stripped.codePointCount(0, stripped.length()) > NAME_MAX) {
            return FieldViolation.TOO_LONG;
        }
        if (hasControl(stripped)) {
            return FieldViolation.INVALID_CHARACTER;
        }
        return null;
    }

    /** 制御文字（Cc）か U+2028・U+2029 を含むか。 */
    public static boolean hasControl(String value) {
        return value.codePoints()
                .anyMatch(cp -> Character.getType(cp) == Character.CONTROL || cp == 0x2028 || cp == 0x2029);
    }

    /** 権限の対象の名前の検証（空・長さ・制御文字）。空は {@code emptyReason}。誤りが無ければ null。 */
    public static String targetViolation(String value, String emptyReason) {
        if (value == null || value.isEmpty()) {
            return emptyReason;
        }
        if (value.codePointCount(0, value.length()) > TARGET_NAME_MAX) {
            return FieldViolation.TOO_LONG;
        }
        if (hasControl(value)) {
            return FieldViolation.INVALID_CHARACTER;
        }
        return null;
    }
}
