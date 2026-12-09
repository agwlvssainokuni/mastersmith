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
import org.springframework.transaction.support.TransactionSynchronizationManager;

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

    /** PostgreSQL の接続ごとの待ちの上限（接続のたびに流す文と同じ値。IDB-033）。 */
    static final String PG_CONNECTION_LOCK_TIMEOUT = "2s";

    private final JdbcTemplate jdbc;
    private final InternalDbKind kind;

    public RowLocks(JdbcTemplate jdbc, InternalDbKind kind) {
        this.jdbc = jdbc;
        this.kind = kind;
    }

    /**
     * 待ちの上限を上書きして読み取りを行う。
     *
     * <p>PostgreSQL では、トランザクションの中なら {@code SET LOCAL} で上書きする（確定・取り消しで接続の 2 秒へ自然に戻る）。
     * 待ちの上限切れ（SQLState {@code 55P03}）の後はトランザクションが中断の状態（{@code 25P02}）になり、戻す文も失敗するため、
     * 元に戻す文の失敗は元の例外に添えるだけにし、元の例外（排他の失敗）を握りつぶさない（IDB-034・IDB-035）。
     */
    public <T> T withLockTimeout(Supplier<T> action) {
        if (kind == InternalDbKind.POSTGRESQL) {
            String scope = TransactionSynchronizationManager.isActualTransactionActive() ? "SET LOCAL" : "SET";
            return run(
                    scope + " lock_timeout = '" + LOCK_TIMEOUT_MILLIS + "ms'",
                    action,
                    scope + " lock_timeout = '" + PG_CONNECTION_LOCK_TIMEOUT + "'");
        }
        // H2 の既定の待ちの上限（約 2 秒）へ戻す
        return run(
                "SET LOCK_TIMEOUT " + LOCK_TIMEOUT_MILLIS,
                action,
                "SET LOCK_TIMEOUT " + H2_DEFAULT_LOCK_TIMEOUT_MILLIS);
    }

    private <T> T run(String override, Supplier<T> action, String restore) {
        jdbc.execute(override);
        T result;
        try {
            result = action.get();
        } catch (RuntimeException | Error e) {
            try {
                jdbc.execute(restore);
            } catch (RuntimeException restoreFailure) {
                // 中断したトランザクションでは戻す文も失敗する。元の例外を優先する
                e.addSuppressed(restoreFailure);
            }
            throw e;
        }
        jdbc.execute(restore);
        return result;
    }
}
