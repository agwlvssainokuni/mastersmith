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

package cherry.mastersmith.business.value;

/** 受け渡しの型（BIZ-057）。 */
public enum ValueType {
    STRING,
    INTEGER,
    BIG_INTEGER,
    DECIMAL,
    BOOLEAN,
    DATE,
    DATETIME,
    DATETIME_TZ,
    TIME,
    TIME_TZ,
    BINARY,
    OTHER;

    /** 数の型か。 */
    public boolean numeric() {
        return this == INTEGER || this == BIG_INTEGER || this == DECIMAL;
    }

    /** 日時・時刻の型か。 */
    public boolean temporal() {
        return this == DATE || this == DATETIME || this == DATETIME_TZ || this == TIME || this == TIME_TZ;
    }
}
