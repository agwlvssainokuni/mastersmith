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

package cherry.mastersmith.common.error;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 問題の種類（ERR-010）。
 *
 * @param code 安定した値（{@code ^[A-Z][A-Z0-9_]*$}）
 * @param status 状態コード（400〜599）
 * @param title 名前
 * @param description どんなときに起きるか
 * @param resolution 利用者がすべきこと（無ければ null）
 */
public record ProblemType(
        String code, int status, LocalizedText title, LocalizedText description, LocalizedText resolution) {

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    public ProblemType {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("invalid problem code: " + code);
        }
        if (status < 400 || status > 599) {
            throw new IllegalArgumentException("invalid problem status: " + code + " " + status);
        }
        requireNotBlank(code, title);
        requireNotBlank(code, description);
        if (resolution != null) {
            requireNotBlank(code, resolution);
        }
    }

    private static void requireNotBlank(String code, LocalizedText text) {
        if (text == null || text.ja().isBlank() || text.en().isBlank()) {
            throw new IllegalArgumentException("problem text must not be blank: " + code);
        }
    }

    /** {@code code} を小文字にし {@code _} を {@code -} にした値（ERR-003）。 */
    public String slug() {
        return toSlug(code);
    }

    public static String toSlug(String code) {
        return code.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static String toCode(String slug) {
        return slug.toUpperCase(Locale.ROOT).replace('-', '_');
    }
}
