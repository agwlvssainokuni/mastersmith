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

    // 流す文は決まった文字だけ（値を外から受け取らない）。戻す値は、PostgreSQL は接続ごとの 2 秒（IDB-033）、H2 は既定の約 2 秒
    private static final String PG_SET_LOCAL = "SET LOCAL lock_timeout = '3000ms'";
    private static final String PG_RESTORE_LOCAL = "SET LOCAL lock_timeout = '2s'";
    private static final String PG_SET = "SET lock_timeout = '3000ms'";
    private static final String PG_RESTORE = "SET lock_timeout = '2s'";
    private static final String H2_SET = "SET LOCK_TIMEOUT 3000";
    private static final String H2_RESTORE = "SET LOCK_TIMEOUT 2000";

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
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                jdbc.execute(PG_SET_LOCAL);
                return finish(action, Restore.PG_LOCAL);
            }
            jdbc.execute(PG_SET);
            return finish(action, Restore.PG);
        }
        // H2 の既定の待ちの上限（約 2 秒）へ戻す
        jdbc.execute(H2_SET);
        return finish(action, Restore.H2);
    }

    private enum Restore {
        PG_LOCAL,
        PG,
        H2
    }

    private void restore(Restore restore) {
        switch (restore) {
            case PG_LOCAL -> jdbc.execute(PG_RESTORE_LOCAL);
            case PG -> jdbc.execute(PG_RESTORE);
            case H2 -> jdbc.execute(H2_RESTORE);
        }
    }

    private <T> T finish(Supplier<T> action, Restore restore) {
        T result;
        try {
            result = action.get();
        } catch (RuntimeException | Error e) {
            try {
                restore(restore);
            } catch (RuntimeException restoreFailure) {
                // 中断したトランザクションでは戻す文も失敗する。元の例外を優先する
                e.addSuppressed(restoreFailure);
            }
            throw e;
        }
        restore(restore);
        return result;
    }
}
