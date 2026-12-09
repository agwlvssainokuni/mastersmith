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

package cherry.mastersmith.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 差出人の設定（USR-026）。
 *
 * @param from 差出人のメールアドレス
 * @param fromName 差出人の表示名（空なら MasterSmith）
 */
@ConfigurationProperties("mastersmith.mail")
public record AppMailProperties(String from, String fromName) {

    @Override
    public String toString() {
        return "AppMailProperties[***]";
    }
}
