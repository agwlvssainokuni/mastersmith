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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 機能が決めた想定内の失敗（業務エラー）。応答の {@code code}・{@code detail}・追加の項目を持つ（ERR-013 の1行目）。
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;
    private final transient LocalizedText detail;
    private final transient Map<String, Object> extensions;

    public ApiException(String code) {
        this(code, null, Map.of());
    }

    public ApiException(String code, LocalizedText detail, Map<String, Object> extensions) {
        super(code, null, false, false);
        this.code = code;
        this.detail = detail;
        this.extensions = Collections.unmodifiableMap(new LinkedHashMap<>(extensions));
    }

    /** 入力の検証の失敗（項目ごとの誤りつき）。 */
    public static ApiException validation(List<FieldViolation> violations) {
        return new ApiException(
                ProblemCodes.VALIDATION_FAILED,
                null,
                Map.of(
                        "fieldErrors",
                        violations.stream().map(FieldViolation::toJson).toList()));
    }

    public static ApiException validation(String field, String reason) {
        return validation(List.of(FieldViolation.of(field, reason)));
    }

    public String code() {
        return code;
    }

    public LocalizedText detail() {
        return detail;
    }

    public Map<String, Object> extensions() {
        return extensions;
    }
}
