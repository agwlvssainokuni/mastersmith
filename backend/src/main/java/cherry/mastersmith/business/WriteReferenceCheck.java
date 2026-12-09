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

import cherry.mastersmith.business.TableContext.Column;
import java.util.Map;

/** 保存前の参照の確かめ（BIZ-075。作成・更新の ⑩）。拒否は業務の例外で返す。 */
public interface WriteReferenceCheck {

    /** 参照先に無い値があれば 409 BUSINESS_REFERENCE_NOT_FOUND などを投げる。 */
    void check(TableContext ctx, Map<Column, Object> values, boolean create);
}
