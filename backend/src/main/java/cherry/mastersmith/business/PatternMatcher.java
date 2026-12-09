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

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** 正規表現の照合の上限（BIZ-045）。値1つ 100 ミリ秒、1要求の合計 300 ミリ秒の早い方で締め切る。 */
public final class PatternMatcher {

    static final long PER_VALUE_NANOS = 100_000_000L;
    static final long TOTAL_NANOS = 300_000_000L;

    /** 照合の結果。 */
    public enum Result {
        MATCH,
        MISMATCH,
        TIMEOUT
    }

    private static final class Timeout extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Timeout() {
            super(null, null, false, false);
        }
    }

    /** 締め切りを過ぎたら読むのをやめる文字列。 */
    private static final class DeadlineChars implements CharSequence {
        private final CharSequence inner;
        private final long deadline;
        private int calls;

        DeadlineChars(CharSequence inner, long deadline) {
            this.inner = inner;
            this.deadline = deadline;
        }

        @Override
        public char charAt(int index) {
            if ((++calls & 0x3ff) == 0 && System.nanoTime() > deadline) {
                throw new Timeout();
            }
            return inner.charAt(index);
        }

        @Override
        public int length() {
            return inner.length();
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new DeadlineChars(inner.subSequence(start, end), deadline);
        }

        @Override
        public String toString() {
            return inner.toString();
        }
    }

    private long remaining = TOTAL_NANOS;

    /** 値の全体が式に合うか。式を組み立てられなければ合わないものとして扱う。 */
    public Result match(String regex, String value) {
        if (remaining <= 0) {
            return Result.TIMEOUT;
        }
        Pattern pattern;
        try {
            pattern = Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            return Result.MISMATCH;
        }
        long start = System.nanoTime();
        long deadline = start + Math.min(PER_VALUE_NANOS, remaining);
        try {
            boolean ok = pattern.matcher(new DeadlineChars(value, deadline)).matches();
            if (System.nanoTime() > deadline) {
                return Result.TIMEOUT;
            }
            return ok ? Result.MATCH : Result.MISMATCH;
        } catch (Timeout | StackOverflowError e) {
            return Result.TIMEOUT;
        } finally {
            remaining -= System.nanoTime() - start;
        }
    }
}
