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

import java.time.Duration;

/** 参照先を読む全体の締め切り（BIZ-068・BIZ-075）。最初の文の前に決める。 */
final class ReadBudget {

    /** 締め切りを過ぎた。 */
    static final class Exceeded extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Exceeded() {
            super(null, null, false, false);
        }
    }

    private final long deadline;
    private final Duration perStatement;

    ReadBudget(Duration total, Duration perStatement) {
        this.deadline = System.nanoTime() + total.toNanos();
        this.perStatement = perStatement;
    }

    /** 次の文の上限（秒）。文ごとの上限と、残り（秒に切り上げ）の短い方。残りが 1 秒未満なら流さない。 */
    int nextTimeoutSeconds() {
        long remaining = deadline - System.nanoTime();
        if (remaining < 1_000_000_000L) {
            throw new Exceeded();
        }
        long remainingSeconds = (remaining + 999_999_999L) / 1_000_000_000L;
        return (int) Math.max(1, Math.min(perStatement.getSeconds(), remainingSeconds));
    }
}
