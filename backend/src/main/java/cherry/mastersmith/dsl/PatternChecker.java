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

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code pattern} が正規表現として組み立てられるかの確かめ（DSL-051）。組み立ては 100 ミリ秒で打ち切る。受付はアプリ全体で同時 2 件・待ち 16 件。
 */
public final class PatternChecker {

    private static final Logger log = LoggerFactory.getLogger(PatternChecker.class);

    private static final ThreadPoolExecutor EXECUTOR = new ThreadPoolExecutor(
            2, 2, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16), r -> {
                Thread t = new Thread(r, "dsl-pattern-check");
                t.setDaemon(true);
                return t;
            });

    private PatternChecker() {}

    /** 組み立てられれば true。 */
    public static boolean compiles(String pattern) {
        Future<Boolean> future;
        try {
            future = EXECUTOR.submit(() -> {
                try {
                    Pattern.compile(pattern);
                    return true;
                } catch (PatternSyntaxException | StackOverflowError e) {
                    return false;
                }
            });
        } catch (RejectedExecutionException e) {
            log.atWarn()
                    .setMessage("正規表現の確かめを受け付けられませんでした")
                    .addKeyValue("reason", "rejected")
                    .addKeyValue("timeoutMillis", DslLimits.PATTERN_CHECK_TIMEOUT_MILLIS)
                    .log();
            return false;
        }
        try {
            return future.get(DslLimits.PATTERN_CHECK_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.atWarn()
                    .setMessage("正規表現の確かめを時間の上限で打ち切りました")
                    .addKeyValue("reason", "timeout")
                    .addKeyValue("timeoutMillis", DslLimits.PATTERN_CHECK_TIMEOUT_MILLIS)
                    .log();
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            return false;
        }
    }
}
