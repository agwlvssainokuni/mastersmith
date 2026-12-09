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

package cherry.mastersmith.common.error;

import java.io.IOException;

/** 分割の送り方で本文が上限を超えたことを、本文を読む側に知らせる例外（SEC-014）。 */
public class RequestBodyTooLargeException extends IOException {

    private static final long serialVersionUID = 1L;

    private final String code;

    public RequestBodyTooLargeException(String code) {
        super("request body too large");
        this.code = code;
    }

    /** 断るときの {@code code}。 */
    public String code() {
        return code;
    }
}
