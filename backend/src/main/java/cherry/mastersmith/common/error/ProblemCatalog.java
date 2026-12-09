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

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 問題の種類の一覧。{@code code} と {@code slug} の重なりがあれば作れない（起動を失敗させる。ERR-010）。
 */
public class ProblemCatalog {

    private final Map<String, ProblemType> byCode;
    private final Map<String, ProblemType> bySlug;

    public ProblemCatalog(Collection<ProblemType> types) {
        Map<String, ProblemType> codes = new LinkedHashMap<>();
        Map<String, ProblemType> slugs = new LinkedHashMap<>();
        for (ProblemType type : types) {
            if (codes.putIfAbsent(type.code(), type) != null) {
                throw new IllegalStateException("duplicate problem code: " + type.code());
            }
            if (slugs.putIfAbsent(type.slug(), type) != null) {
                throw new IllegalStateException("duplicate problem slug: " + type.slug());
            }
        }
        this.byCode = Collections.unmodifiableMap(codes);
        this.bySlug = Collections.unmodifiableMap(slugs);
    }

    /** {@code code} の問題の種類。無ければ例外（作りの誤り）。 */
    public ProblemType get(String code) {
        ProblemType type = byCode.get(code);
        if (type == null) {
            throw new IllegalArgumentException("unknown problem code: " + code);
        }
        return type;
    }

    public Optional<ProblemType> findBySlug(String slug) {
        return Optional.ofNullable(bySlug.get(slug));
    }

    public Collection<ProblemType> all() {
        return byCode.values();
    }
}
