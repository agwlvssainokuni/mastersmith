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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

class AcceptLanguageResolverTest {

    @ParameterizedTest(name = "[{index}] \"{0}\" -> {1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "en-US,en;q=0.9,ja;q=0.8 | EN",
                "fr-FR,fr;q=0.9 | JA",
                "ja;q=0,en;q=0.5 | EN",
                "de,EN-gb;q=0.7 | EN",
                "!!! | JA",
                "en-US,en;q=0.9 | EN",
                "'fr-FR, en;q=0.5, ja;q=0.8' | JA",
                "'fr, de' | JA",
                "'en;q=0, ja;q=0.1' | JA",
                "en;q=abc | JA",
                "en;q=1.0001 | JA",
                "en;q=1.000 | EN",
                "* | JA",
                "ja-JP | JA",
                "'en;q=0.5, ja;q=0.5' | EN",
            })
    void resolvesLanguageFromHeader(String header, DisplayLanguage expected) {
        assertThat(AcceptLanguageResolver.resolve(header)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void defaultsToJapaneseWhenMissing(String header) {
        assertThat(AcceptLanguageResolver.resolve(header)).isEqualTo(DisplayLanguage.JA);
    }

    @org.junit.jupiter.api.Test
    void looksAtOnlyFirstFiftyEntries() {
        String header = "fr,".repeat(50) + "en";
        assertThat(AcceptLanguageResolver.resolve(header)).isEqualTo(DisplayLanguage.JA);
        String header49 = "fr,".repeat(49) + "en";
        assertThat(AcceptLanguageResolver.resolve(header49)).isEqualTo(DisplayLanguage.EN);
    }
}
