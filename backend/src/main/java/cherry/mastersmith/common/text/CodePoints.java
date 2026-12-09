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

package cherry.mastersmith.common.text;

/** コードポイントで数える文字列の道具。 */
public final class CodePoints {

    private CodePoints() {}

    /** コードポイントの数。 */
    public static int count(String value) {
        return value == null ? 0 : value.codePointCount(0, value.length());
    }

    /** 先頭の {@code max} コードポイントだけを残す（サロゲートペアを分けない）。ほかの加工はしない。 */
    public static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        if (value.length() <= max) {
            return value;
        }
        int count = value.codePointCount(0, value.length());
        if (count <= max) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, max));
    }
}
