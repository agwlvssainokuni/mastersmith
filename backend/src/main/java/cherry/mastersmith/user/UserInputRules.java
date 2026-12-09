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
import cherry.mastersmith.common.web.JsonBody.Field;
import cherry.mastersmith.common.web.JsonBody.Kind;
import java.time.ZoneId;
import java.util.Set;

/** 氏名・言語・テーマ・文字の大きさ・表示のタイムゾーンの決まり（USR-006・USR-007・USR-047）。 */
public final class UserInputRules {

    public static final int DISPLAY_NAME_MAX = 254;
    public static final Set<String> LANGUAGES = Set.of("ja", "en");
    public static final Set<String> THEMES = Set.of("light", "dark", "system");
    public static final Set<String> FONT_SIZES = Set.of("sm", "md", "lg");
    static final int TIME_ZONE_MAX = 64;

    private UserInputRules() {}

    /** Unicode の White_Space の文字か（USR-006 の一覧）。 */
    public static boolean isWhiteSpace(int cp) {
        return (cp >= 0x0009 && cp <= 0x000D)
                || cp == 0x0020
                || cp == 0x0085
                || cp == 0x00A0
                || cp == 0x1680
                || (cp >= 0x2000 && cp <= 0x200A)
                || cp == 0x2028
                || cp == 0x2029
                || cp == 0x202F
                || cp == 0x205F
                || cp == 0x3000;
    }

    /** 前後の White_Space を除く。 */
    public static String stripWhiteSpace(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int cp = value.codePointAt(start);
            if (!isWhiteSpace(cp)) {
                break;
            }
            start += Character.charCount(cp);
        }
        while (end > start) {
            int cp = value.codePointBefore(end);
            if (!isWhiteSpace(cp)) {
                break;
            }
            end -= Character.charCount(cp);
        }
        return value.substring(start, end);
    }

    /** 氏名の検証。誤りが無ければ null。 */
    public static String displayNameViolation(Field field) {
        if (field.kind() != Kind.STRING) {
            return field.kind() == Kind.OTHER ? FieldViolation.INVALID_VALUE : FieldViolation.REQUIRED;
        }
        String stripped = stripWhiteSpace(field.value());
        if (stripped.isEmpty()) {
            return FieldViolation.REQUIRED;
        }
        if (stripped.codePointCount(0, stripped.length()) > DISPLAY_NAME_MAX) {
            return FieldViolation.TOO_LONG;
        }
        if (stripped.codePoints().anyMatch(cp -> {
            int type = Character.getType(cp);
            return type == Character.CONTROL || type == Character.FORMAT;
        })) {
            return FieldViolation.INVALID_CHARACTER;
        }
        return null;
    }

    /** 列挙の値（完全一致）の検証。誤りが無ければ null。 */
    public static String enumViolation(Field field, Set<String> allowed) {
        if (field.isAbsentOrEmpty()) {
            return FieldViolation.REQUIRED;
        }
        if (field.kind() != Kind.STRING || !allowed.contains(field.value())) {
            return FieldViolation.INVALID_VALUE;
        }
        return null;
    }

    /** 表示のタイムゾーンの検証（項目なし・null は誤りでない）。誤りが無ければ null。 */
    public static String timeZoneViolation(Field field) {
        return switch (field.kind()) {
            case MISSING, NULL -> null;
            case OTHER -> FieldViolation.INVALID_VALUE;
            case STRING -> {
                String v = field.value();
                yield !v.isEmpty()
                                && v.length() <= TIME_ZONE_MAX
                                && ZoneId.getAvailableZoneIds().contains(v)
                        ? null
                        : FieldViolation.INVALID_VALUE;
            }
        };
    }
}
