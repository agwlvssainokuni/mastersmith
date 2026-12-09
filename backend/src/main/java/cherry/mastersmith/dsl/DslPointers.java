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

package cherry.mastersmith.dsl;

import java.util.ArrayList;
import java.util.List;

/** DSL の中の場所（JSON Pointer と、応答の点でつないだ形）。 */
public final class DslPointers {

    private DslPointers() {}

    /** 子の場所。 */
    public static String child(String parent, String token) {
        String escaped = token.replace("~", "~0").replace("/", "~1");
        return (parent == null ? "" : parent) + "/" + escaped;
    }

    public static String child(String parent, int index) {
        return child(parent, Integer.toString(index));
    }

    /** 点でつないだ形（根は null）。 */
    public static String toPath(String pointer) {
        if (pointer == null || pointer.isEmpty()) {
            return null;
        }
        List<String> tokens = tokens(pointer);
        return String.join(".", tokens);
    }

    static List<String> tokens(String pointer) {
        List<String> tokens = new ArrayList<>();
        for (String raw : pointer.substring(1).split("/", -1)) {
            tokens.add(raw.replace("~1", "/").replace("~0", "~"));
        }
        return tokens;
    }
}
