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

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.FieldViolation;
import cherry.mastersmith.common.error.ProblemCodes;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 業務データの誤りの応答（BIZ-012）。 */
public final class BusinessErrors {

    private BusinessErrors() {}

    /** 400 VALIDATION_FAILED（誤りが無ければ fieldErrors を出さない。definitionChanged は必ず付ける）。 */
    public static ApiException validation(List<FieldViolation> violations, boolean definitionChanged) {
        Map<String, Object> ext = new LinkedHashMap<>();
        if (!violations.isEmpty()) {
            ext.put(
                    "fieldErrors",
                    violations.stream().map(FieldViolation::toJson).toList());
        }
        ext.put("definitionChanged", definitionChanged);
        return new ApiException(ProblemCodes.VALIDATION_FAILED, null, ext);
    }

    /** カラムを示す 409（fieldErrors は誤りがあるときだけ）。 */
    public static ApiException conflict(String code, List<FieldViolation> violations) {
        Map<String, Object> ext = new LinkedHashMap<>();
        if (!violations.isEmpty()) {
            ext.put(
                    "fieldErrors",
                    violations.stream().map(FieldViolation::toJson).toList());
        }
        return new ApiException(code, null, ext);
    }

    public static ApiException of(String code) {
        return new ApiException(code);
    }
}
