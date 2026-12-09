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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * `Accept-Language` から表示言語を決める（PLT-100・ERR-004）。
 *
 * <ul>
 *   <li>項目を q 値の大きい順（同じ q は書かれた順）に並べ、q=0 の項目は除く。
 *   <li>先頭の言語部分が最初に `ja` か `en` に当たったものを使う（大文字と小文字を区別しない）。
 *   <li>形式の誤りの項目は捨てる。見るのは先頭から 50 個まで。どれにも当たらなければ日本語。
 * </ul>
 */
public final class AcceptLanguageResolver {

    /** 見る言語の数の上限。 */
    static final int MAX_ENTRIES = 50;

    private static final Pattern LANGUAGE_RANGE = Pattern.compile("\\*|[A-Za-z]{1,8}(-[A-Za-z0-9]{1,8})*");
    private static final Pattern QVALUE = Pattern.compile("0(\\.[0-9]{0,3})?|1(\\.0{0,3})?");
    private static final Pattern QPARAM = Pattern.compile("[qQ]\\s*=\\s*(.*)");

    private AcceptLanguageResolver() {}

    /** ヘッダーの値から表示言語を決める。null・空は既定（日本語）。 */
    public static DisplayLanguage resolve(String header) {
        if (header == null || header.isBlank()) {
            return DisplayLanguage.defaultLanguage();
        }
        record Entry(String primary, double q, int order) {}
        List<Entry> entries = new ArrayList<>();
        String[] items = header.split(",", -1);
        int count = Math.min(items.length, MAX_ENTRIES);
        for (int i = 0; i < count; i++) {
            String[] parts = items[i].split(";", -1);
            String range = parts[0].trim();
            if (!LANGUAGE_RANGE.matcher(range).matches()) {
                continue;
            }
            double q = 1.0;
            boolean valid = true;
            for (int p = 1; p < parts.length; p++) {
                String param = parts[p].trim();
                var m = QPARAM.matcher(param);
                if (!m.matches()) {
                    valid = false;
                    break;
                }
                String value = m.group(1).trim();
                if (!QVALUE.matcher(value).matches()) {
                    valid = false;
                    break;
                }
                q = Double.parseDouble(value);
            }
            if (!valid || q <= 0.0) {
                continue;
            }
            int dash = range.indexOf('-');
            String primary = (dash < 0 ? range : range.substring(0, dash)).toLowerCase(Locale.ROOT);
            entries.add(new Entry(primary, q, i));
        }
        entries.sort(Comparator.comparingDouble(Entry::q).reversed().thenComparingInt(Entry::order));
        for (Entry entry : entries) {
            DisplayLanguage language = DisplayLanguage.fromCode(entry.primary());
            if (language != null) {
                return language;
            }
        }
        return DisplayLanguage.defaultLanguage();
    }
}
