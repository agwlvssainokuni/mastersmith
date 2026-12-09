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
 * 内部DB の起動の失敗で起動を止める例外。
 *
 * <p>文は {@code Internal DB startup failed: <failureKind>} だけで、接続先などが入りうる原因の例外を連ねない（PLT-031）。
 */
public class InternalDbStartupException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final InternalDbFailureKind failureKind;

    public InternalDbStartupException(InternalDbFailureKind failureKind) {
        super("Internal DB startup failed: " + failureKind.name(), null, false, false);
        this.failureKind = failureKind;
    }

    public InternalDbFailureKind failureKind() {
        return failureKind;
    }
}
