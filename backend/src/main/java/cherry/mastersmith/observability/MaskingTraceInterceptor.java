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
package cherry.mastersmith.observability;

import cherry.mastersmith.common.persistence.DbFailures;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import org.aopalliance.intercept.MethodInvocation;
import org.apache.commons.logging.Log;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.interceptor.CustomizableTraceInterceptor;

/**
 * メソッドの呼び出しの追跡（PLT-064）。そのクラスの名前のロガーが TRACE のときだけ出す。
 *
 * <p>引数と戻り値は、数・真偽・列挙と、このアプリの型で文字列を伏せる形にしたものだけを値で出し、ほか（文字列・JSON の木など）は型の名前と
 * {@code ***} にする。行の排他の失敗の例外は、クラスの名前だけにしてスタックトレースを出さない。
 */
public class MaskingTraceInterceptor extends CustomizableTraceInterceptor {

    private static final long serialVersionUID = 1L;

    static String render(@Nullable Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Enum<?>) {
            return value.toString();
        }
        if (value instanceof Collection<?> c) {
            return value.getClass().getSimpleName() + "[size=" + c.size() + "]";
        }
        if (value instanceof Map<?, ?> m) {
            return value.getClass().getSimpleName() + "[size=" + m.size() + "]";
        }
        if (ownsToString(value.getClass())) {
            return value.toString();
        }
        return value.getClass().getSimpleName() + "[***]";
    }

    /** このアプリの型で、toString を自分で決めているか（値を伏せる形にしてある）。 */
    static boolean ownsToString(Class<?> type) {
        if (!type.getName().startsWith("cherry.mastersmith.")) {
            return false;
        }
        // record の toString は自動で作られるため、自分で書いたものかを見分けられない。record は型の名前と *** にする
        if (type.isRecord()) {
            return false;
        }
        try {
            return type.getMethod("toString").getDeclaringClass() == type;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    @Override
    protected String replacePlaceholders(
            String message,
            MethodInvocation methodInvocation,
            @Nullable Object returnValue,
            @Nullable Throwable throwable,
            long invocationTime) {
        Object[] masked = methodInvocation.getArguments().clone();
        for (int i = 0; i < masked.length; i++) {
            masked[i] = new Rendered(render(masked[i]));
        }
        MethodInvocation view = new MaskedInvocation(methodInvocation, masked);
        Throwable shown =
                throwable != null && DbFailures.isLockFailure(throwable) ? new LockFailure(throwable) : throwable;
        return super.replacePlaceholders(
                message, view, returnValue == null ? null : new Rendered(render(returnValue)), shown, invocationTime);
    }

    @Override
    protected void writeToLog(Log logger, String message, @Nullable Throwable ex) {
        if (ex != null && DbFailures.isLockFailure(ex)) {
            super.writeToLog(logger, message, null);
        } else {
            super.writeToLog(logger, message, ex);
        }
    }

    /** 文字列にした値（そのまま出す）。 */
    record Rendered(String text) {
        @Override
        public String toString() {
            return text;
        }
    }

    /** 行の排他の失敗（クラスの名前だけを出す）。 */
    static final class LockFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String className;

        LockFailure(Throwable original) {
            super(null, null, false, false);
            this.className = original.getClass().getName();
        }

        @Override
        public String toString() {
            return className;
        }
    }

    /** 引数だけを差し替えた呼び出し。 */
    private record MaskedInvocation(MethodInvocation delegate, Object[] arguments) implements MethodInvocation {
        @Override
        public Method getMethod() {
            return delegate.getMethod();
        }

        @Override
        public Object[] getArguments() {
            return arguments;
        }

        @Override
        public @Nullable Object proceed() throws Throwable {
            throw new UnsupportedOperationException();
        }

        @Override
        public @Nullable Object getThis() {
            return delegate.getThis();
        }

        @Override
        public java.lang.reflect.AccessibleObject getStaticPart() {
            return delegate.getStaticPart();
        }
    }
}
