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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 項目ごとの誤り（ERR-008）。利用者が入れた値を載せない。
 *
 * @param field 項目の名前
 * @param reason 理由（大文字とアンダースコアの値）
 * @param message 業務データだけの説明（無ければ null）
 */
public record FieldViolation(String field, String reason, LocalizedText message) {

    public static final String REQUIRED = "REQUIRED";
    public static final String TOO_SHORT = "TOO_SHORT";
    public static final String TOO_LONG = "TOO_LONG";
    public static final String INVALID_CHARACTER = "INVALID_CHARACTER";
    public static final String INVALID_VALUE = "INVALID_VALUE";
    public static final String MISMATCH = "MISMATCH";

    public static FieldViolation of(String field, String reason) {
        return new FieldViolation(field, reason, null);
    }

    /** 応答の JSON の要素。 */
    public Map<String, Object> toJson() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("field", field);
        map.put("reason", reason);
        if (message != null) {
            Map<String, String> text = new LinkedHashMap<>();
            text.put("ja", message.ja());
            text.put("en", message.en());
            map.put("message", text);
        }
        return map;
    }
}
