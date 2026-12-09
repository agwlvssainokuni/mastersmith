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

package cherry.mastersmith.common.web;

import cherry.mastersmith.common.error.ApiException;
import cherry.mastersmith.common.error.ProblemCodes;
import java.util.Map;
import java.util.regex.Pattern;

/** 一覧のページ送り（USR-010）。1ページは 20 件。 */
public final class PageParam {

    public static final int SIZE = 20;
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1,9}");

    private PageParam() {}

    /** {@code page} を読む。無ければ 1。誤りは 400 VALIDATION_FAILED（fieldErrors なし）。 */
    public static int parse(String page) {
        if (page == null) {
            return 1;
        }
        if (!DIGITS.matcher(page).matches()) {
            throw invalid();
        }
        int value = Integer.parseInt(page);
        if (value < 1) {
            throw invalid();
        }
        return value;
    }

    /** そのページの先頭の位置（0 始まり）。 */
    public static long offset(int page) {
        return (long) (page - 1) * SIZE;
    }

    /** 位置（1 始まり）が載るページ。 */
    public static long pageOf(long position) {
        return (position + SIZE - 1) / SIZE;
    }

    private static ApiException invalid() {
        return new ApiException(ProblemCodes.VALIDATION_FAILED, null, Map.of());
    }
}
