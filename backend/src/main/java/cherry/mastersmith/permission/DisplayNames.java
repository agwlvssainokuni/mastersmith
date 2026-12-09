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

package cherry.mastersmith.permission;

import cherry.mastersmith.common.i18n.DisplayLanguage;
import cherry.mastersmith.dsl.model.DslModel.Label;

/** 表示名の選び方（表示の言語 → もう一方の言語 → 物理名。DSL-003）。 */
public final class DisplayNames {

    private DisplayNames() {}

    public static String pick(Label label, DisplayLanguage language, String physical) {
        if (label == null) {
            return physical;
        }
        String first = language == DisplayLanguage.EN ? label.en() : label.ja();
        String second = language == DisplayLanguage.EN ? label.ja() : label.en();
        if (first != null && !first.isBlank()) {
            return first;
        }
        if (second != null && !second.isBlank()) {
            return second;
        }
        return physical;
    }
}
