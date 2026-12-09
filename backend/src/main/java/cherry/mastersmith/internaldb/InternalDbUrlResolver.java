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

package cherry.mastersmith.internaldb;

/**
 * 接続先の URL の先頭だけで内部DB の種類を決める（PLT-040・IDB-001）。
 *
 * <p>前方一致・大文字と小文字を区別・前後の空白を取らない。
 */
public final class InternalDbUrlResolver {

    private InternalDbUrlResolver() {}

    /** 種類を決める。決められないときは失敗の区分を持つ例外を投げる（ログは出さない）。 */
    public static InternalDbKind resolve(String url) {
        if (url == null || url.isBlank()) {
            throw new InternalDbStartupException(InternalDbFailureKind.EMPTY_URL);
        }
        for (InternalDbKind kind : InternalDbKind.values()) {
            if (url.startsWith(kind.urlPrefix())) {
                return kind;
            }
        }
        throw new InternalDbStartupException(InternalDbFailureKind.UNSUPPORTED_KIND);
    }
}
