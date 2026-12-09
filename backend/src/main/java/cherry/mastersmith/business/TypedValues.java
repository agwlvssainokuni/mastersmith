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

import cherry.mastersmith.business.value.ColumnType;
import cherry.mastersmith.business.value.ValueCodec;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;

/** 型つきの値として厳密に比べるための鍵（BIZ-069・BIZ-075）。 */
public final class TypedValues {

    private TypedValues() {}

    /** 応答の文字を型として読み、比べる鍵にする。読めなければ文字のまま（別物として扱う）。 */
    public static Object key(ColumnType type, String text) {
        if (text == null) {
            return null;
        }
        ValueCodec.Parsed parsed = ValueCodec.parse(type, text);
        return parsed.ok() ? normalize(parsed.value()) : "raw:" + text;
    }

    public static Object normalize(Object value) {
        return switch (value) {
            case null -> null;
            case BigInteger i -> new BigDecimal(i).stripTrailingZeros();
            case BigDecimal d -> d.stripTrailingZeros();
            case OffsetDateTime odt -> odt.toInstant();
            case OffsetTime ot -> ot.withOffsetSameInstant(ZoneOffset.UTC);
            default -> value;
        };
    }
}
