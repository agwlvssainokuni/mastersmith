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

import cherry.mastersmith.common.i18n.DisplayLanguage;
import java.util.Objects;

/**
 * 日本語と英語の組の文。
 *
 * @param ja 日本語
 * @param en 英語
 */
public record LocalizedText(String ja, String en) {

    public LocalizedText {
        Objects.requireNonNull(ja, "ja");
        Objects.requireNonNull(en, "en");
    }

    public static LocalizedText of(String ja, String en) {
        return new LocalizedText(ja, en);
    }

    /** 表示言語の文を返す。 */
    public String get(DisplayLanguage language) {
        return language == DisplayLanguage.EN ? en : ja;
    }
}
