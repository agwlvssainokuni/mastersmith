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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.aopalliance.intercept.MethodInvocation;
import org.apache.commons.logging.Log;
import org.junit.jupiter.api.Test;

class MaskingTraceInterceptorTest {

    enum Color {
        RED
    }

    /** 自分で toString を決めているこのアプリの型。 */
    static final class Masked {
        @Override
        public String toString() {
            return "Masked[***]";
        }
    }

    record Plain(String secret) {}

    @Test
    void rendersOnlySafeValues() {
        assertThat(MaskingTraceInterceptor.render(null)).isEqualTo("null");
        assertThat(MaskingTraceInterceptor.render(42)).isEqualTo("42");
        assertThat(MaskingTraceInterceptor.render(true)).isEqualTo("true");
        assertThat(MaskingTraceInterceptor.render(Color.RED)).isEqualTo("RED");
        assertThat(MaskingTraceInterceptor.render(List.of(1, 2))).endsWith("[size=2]");
        assertThat(MaskingTraceInterceptor.render(Map.of("k", "v"))).endsWith("[size=1]");
        assertThat(MaskingTraceInterceptor.render(new Masked())).isEqualTo("Masked[***]");
        assertThat(MaskingTraceInterceptor.render(new Plain("pw"))).isEqualTo("Plain[***]");
        assertThat(MaskingTraceInterceptor.render("secret@example.com")).isEqualTo("String[***]");
    }

    /** 守られた呼び出しの入口を開けた試しの包み。 */
    static final class Probe extends MaskingTraceInterceptor {
        private static final long serialVersionUID = 1L;

        Object run(MethodInvocation invocation, Log log) throws Throwable {
            return invokeUnderTrace(invocation, log);
        }
    }

    private static Probe interceptor() {
        Probe interceptor = new Probe();
        interceptor.setEnterMessage("ENTER $[methodName]($[arguments])");
        interceptor.setExitMessage("EXIT $[methodName](): $[returnValue]");
        interceptor.setExceptionMessage("EXCEPTION $[methodName](): $[exception]");
        return interceptor;
    }

    private static MethodInvocation invocation(Object... args) throws Exception {
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getMethod()).thenReturn(String.class.getMethod("length"));
        when(invocation.getArguments()).thenReturn(args);
        when(invocation.getThis()).thenReturn("target");
        return invocation;
    }

    @Test
    void masksArgumentsAndReturnValue() throws Throwable {
        Log log = mock(Log.class);
        when(log.isTraceEnabled()).thenReturn(true);
        MethodInvocation invocation = invocation("password", 7);
        when(invocation.proceed()).thenReturn("token-value");

        assertThat(interceptor().run(invocation, log)).isEqualTo("token-value");

        verify(log).trace("ENTER length(String[***],7)");
        verify(log).trace("EXIT length(): String[***]");
    }

    @Test
    void lockFailureIsLoggedByClassNameWithoutStackTrace() throws Throwable {
        Log log = mock(Log.class);
        when(log.isTraceEnabled()).thenReturn(true);
        MethodInvocation invocation = invocation();
        SQLException lock = new SQLException("canceling statement due to lock timeout", "55P03");
        when(invocation.proceed()).thenThrow(lock);

        assertThatThrownBy(() -> interceptor().run(invocation, log)).isSameAs(lock);

        verify(log).trace("EXCEPTION length(): java.sql.SQLException");
        verify(log, never()).trace(anyString(), any(SQLException.class));
    }

    @Test
    void otherFailureKeepsStackTrace() throws Throwable {
        Log log = mock(Log.class);
        when(log.isTraceEnabled()).thenReturn(true);
        MethodInvocation invocation = invocation();
        IllegalStateException failure = new IllegalStateException("x");
        when(invocation.proceed()).thenThrow(failure);

        assertThatThrownBy(() -> interceptor().run(invocation, log)).isSameAs(failure);

        verify(log).trace(anyString(), org.mockito.ArgumentMatchers.eq(failure));
    }
}
