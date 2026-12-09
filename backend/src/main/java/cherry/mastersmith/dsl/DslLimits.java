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

/** 読み込みの上限（DSL-020）。 */
public final class DslLimits {

    public static final int MAX_BYTES = 10_485_760;
    public static final int MAX_LINE_CODE_POINTS = 65_536;
    public static final int MAX_DEPTH = 50;
    public static final int MAX_COLLECTION_ALIASES = 100;
    public static final int MAX_EXPANDED_NODES = 1_000_000;
    public static final int MAX_PATTERN_CODE_POINTS = 1_000;
    public static final long PATTERN_CHECK_TIMEOUT_MILLIS = 100;
    public static final int MAX_ARG_CODE_POINTS = 100;
    public static final int MAX_MENU_DEPTH = 5;
    public static final int SUPPORTED_VERSION = 2;

    private DslLimits() {}

    /** 埋める値の先頭 100 文字。 */
    public static String arg(String value) {
        if (value == null) {
            return "null";
        }
        if (value.codePointCount(0, value.length()) <= MAX_ARG_CODE_POINTS) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, MAX_ARG_CODE_POINTS));
    }
}
