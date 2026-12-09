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

package cherry.mastersmith.business;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** 監査の detail の形 {"key":{…},"keyTruncated":真偽}（BIZ-055）。 */
public final class AuditKeyDetail {

    static final int MAX_LENGTH = 16_384;
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private AuditKeyDetail() {}

    private static String json(Map<String, String> key, boolean truncated) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("key", key);
        map.put("keyTruncated", truncated);
        return MAPPER.writeValueAsString(map);
    }

    /** 主キーの順の値（null 可）から作る。上限を超えたら後ろのカラムの値の後ろから削る。 */
    public static String of(Map<String, String> key) {
        if (key == null) {
            return null;
        }
        Map<String, String> values = new LinkedHashMap<>(key);
        String text = json(values, false);
        if (text.length() <= MAX_LENGTH) {
            return text;
        }
        List<String> names = new ArrayList<>(values.keySet());
        for (int i = names.size() - 1; i >= 0; i--) {
            String name = names.get(i);
            String v = values.get(name);
            while (v != null && !v.isEmpty()) {
                text = json(values, true);
                int excess = text.length() - MAX_LENGTH;
                if (excess <= 0) {
                    return text;
                }
                int cut = Math.max(0, v.length() - Math.max(1, excess));
                if (cut > 0 && Character.isHighSurrogate(v.charAt(cut - 1))) {
                    cut--;
                }
                v = v.substring(0, cut);
                values.put(name, v);
            }
        }
        return json(values, true);
    }
}
