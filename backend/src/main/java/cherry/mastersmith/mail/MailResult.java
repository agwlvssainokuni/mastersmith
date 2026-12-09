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

/**
 * 送信の結果。
 *
 * @param sent 送れたか
 * @param failureKind 送れなかったときの種類（送れたら null）
 */
public record MailResult(boolean sent, MailFailureKind failureKind) {

    public static MailResult success() {
        return new MailResult(true, null);
    }

    public static MailResult failure(MailFailureKind kind) {
        return new MailResult(false, kind);
    }
}
