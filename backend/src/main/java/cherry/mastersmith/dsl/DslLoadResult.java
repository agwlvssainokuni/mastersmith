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

import cherry.mastersmith.dsl.model.DslModel;
import java.util.List;

/**
 * DSL の読み込みの結果。
 *
 * @param hash 本文の識別（SHA-256 の 16 進の小文字 64 文字）
 * @param model 通ったときのモデル（通らなければ null）
 * @param errors 誤り（通ったら空）
 * @param prunedMenuItems 起動時の読み込みで落としたメニューの項目の数
 */
public record DslLoadResult(String hash, DslModel model, List<DslError> errors, int prunedMenuItems) {

    public DslLoadResult {
        errors = List.copyOf(errors);
    }

    public boolean ok() {
        return model != null;
    }

    /** 最初の誤りの種類。 */
    public DslErrorKind firstErrorKind() {
        return errors.isEmpty() ? null : errors.getFirst().kind();
    }
}
