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

import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** 定義の識別（BIZ-014）。 */
public record DefinitionId(String dslHash, Long workRoleId) {

    /** 応答の形。 */
    public Map<String, Object> toJson() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("dslHash", dslHash);
        map.put("workRoleId", workRoleId);
        return map;
    }

    /** 要求の項目が無い（項目なし・null）か。 */
    public static boolean absent(JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull();
    }

    /** 要求の識別が今と違うか（形の正しくない値も違うものとして扱う）。項目が無ければ false。 */
    public boolean changedFrom(JsonNode node) {
        if (absent(node)) {
            return false;
        }
        return !matches(node);
    }

    /** 要求の識別が今と一致するか（無い・形の正しくない値は一致しない）。 */
    public boolean matches(JsonNode node) {
        if (absent(node) || !node.isObject()) {
            return false;
        }
        JsonNode hash = node.get("dslHash");
        if (hash == null || !hash.isString() || !hash.asString().equals(dslHash)) {
            return false;
        }
        JsonNode role = node.get("workRoleId");
        if (workRoleId == null) {
            return role == null || role.isNull();
        }
        return role != null && role.isIntegralNumber() && role.canConvertToLong() && role.asLong() == workRoleId;
    }
}
