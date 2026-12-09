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

package cherry.mastersmith.permission;

/**
 * 明示の設定（ROLE-031）。null は設定なし。
 *
 * @param main 主権限（NONE・READ・FULL）
 * @param create 作成の補助の権限
 * @param delete 削除の補助の権限
 */
public record Setting(String main, Boolean create, Boolean delete) {

    public static final Setting EMPTY = new Setting(null, null, null);

    public boolean isEmpty() {
        return main == null && create == null && delete == null;
    }
}
