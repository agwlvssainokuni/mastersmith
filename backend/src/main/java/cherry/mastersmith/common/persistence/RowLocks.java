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

package cherry.mastersmith.common.persistence;

import cherry.mastersmith.internaldb.InternalDbKind;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 行の排他の読み取り（{@code SELECT … FOR UPDATE}）の待ちの上限（IDB-034）。
 *
 * <p>問い合わせの間だけ待ちの上限を 3,000 ミリ秒にし、終わったら接続の既定へ戻す。トランザクションの中で使う。
 */
@Component
public class RowLocks {

    /** 行の排他の読み取りの待ちの上限（ミリ秒）。 */
    public static final int LOCK_TIMEOUT_MILLIS = 3000;

    static final int H2_DEFAULT_LOCK_TIMEOUT_MILLIS = 2000;

    private final JdbcTemplate jdbc;
    private final InternalDbKind kind;

    public RowLocks(JdbcTemplate jdbc, InternalDbKind kind) {
        this.jdbc = jdbc;
        this.kind = kind;
    }

    /** 待ちの上限を上書きして読み取りを行う。 */
    public <T> T withLockTimeout(Supplier<T> action) {
        if (kind == InternalDbKind.POSTGRESQL) {
            jdbc.execute("SET lock_timeout = '" + LOCK_TIMEOUT_MILLIS + "ms'");
            try {
                return action.get();
            } finally {
                jdbc.execute("SET lock_timeout = '2s'");
            }
        }
        jdbc.execute("SET LOCK_TIMEOUT " + LOCK_TIMEOUT_MILLIS);
        try {
            return action.get();
        } finally {
            // H2 の既定の待ちの上限（約 2 秒）へ戻す
            jdbc.execute("SET LOCK_TIMEOUT " + H2_DEFAULT_LOCK_TIMEOUT_MILLIS);
        }
    }
}
