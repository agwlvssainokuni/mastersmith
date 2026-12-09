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

package cherry.mastersmith.common.i18n;

import java.util.Locale;

/** 表示言語（PLT-100）。既定は日本語。 */
public enum DisplayLanguage {
    JA("ja"),
    EN("en");

    private final String code;

    DisplayLanguage(String code) {
        this.code = code;
    }

    /** 言語の値（`ja`・`en`）。 */
    public String code() {
        return code;
    }

    public Locale locale() {
        return Locale.forLanguageTag(code);
    }

    /** 既定の言語（日本語）。 */
    public static DisplayLanguage defaultLanguage() {
        return JA;
    }

    /** 値（大文字と小文字を区別しない）から言語を得る。当たらなければ null。 */
    public static DisplayLanguage fromCode(String value) {
        if (value == null) {
            return null;
        }
        for (DisplayLanguage language : values()) {
            if (language.code.equalsIgnoreCase(value)) {
                return language;
            }
        }
        return null;
    }
}
