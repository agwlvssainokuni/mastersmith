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

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.common.InstrumentationScopeInfo;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.testing.trace.TestSpanData;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.data.StatusData;
import java.util.List;
import org.junit.jupiter.api.Test;

class SanitizersTest {

    @Test
    void stripsQueriesFromKeyValues() {
        KeyValues result = Sanitizers.keyValues(KeyValues.of(
                KeyValue.of("http.url", "/api/no-such-api?token=x"),
                KeyValue.of("url.query", "token=x"),
                KeyValue.of("method", "GET")));
        assertThat(result.stream().map(KeyValue::getKey)).containsExactlyInAnyOrder("http.url", "method");
        assertThat(result.stream()
                        .filter(kv -> kv.getKey().equals("http.url"))
                        .findFirst()
                        .orElseThrow()
                        .getValue())
                .isEqualTo("/api/no-such-api");
    }

    @Test
    void removesExceptionDetailsFromSpans() {
        SpanData span = TestSpanData.builder()
                .setName("GET /api/x?token=x")
                .setKind(SpanKind.SERVER)
                .setSpanContext(SpanContext.getInvalid())
                .setResource(Resource.empty())
                .setInstrumentationScopeInfo(InstrumentationScopeInfo.create("t"))
                .setStartEpochNanos(1)
                .setEndEpochNanos(2)
                .setHasEnded(true)
                .setTotalRecordedEvents(1)
                .setAttributes(Attributes.of(
                        AttributeKey.stringKey("url.full"),
                        "http://h/api/x?token=x",
                        AttributeKey.stringKey("url.query"),
                        "token=x"))
                .setEvents(List.of(EventData.create(
                        1,
                        "exception",
                        Attributes.of(
                                AttributeKey.stringKey("exception.type"), "java.lang.IllegalStateException",
                                AttributeKey.stringKey("exception.message"), "secret value",
                                AttributeKey.stringKey("exception.stacktrace"), "at ..."))))
                .setStatus(StatusData.create(StatusCode.ERROR, "secret value"))
                .build();
        SpanData clean = Sanitizers.span(span);
        // 全体の文字列の表現に出ないこと（まとめての確認）に加えて、項目ごとにも確かめる（PLT-062）。
        assertThat(clean.toString()).doesNotContain("token=x").doesNotContain("secret value");
        // スパンの名前の問い合わせも取り除く（本体の作り。仕様は属性について決めている）
        assertThat(clean.getName()).isEqualTo("GET /api/x");
        assertThat(clean.getAttributes().get(AttributeKey.stringKey("url.full")))
                .isEqualTo("http://h/api/x");
        assertThat(clean.getAttributes().get(AttributeKey.stringKey("url.query")))
                .isNull();
        Attributes exception = clean.getEvents().get(0).getAttributes();
        assertThat(exception.get(AttributeKey.stringKey("exception.type")))
                .isEqualTo("java.lang.IllegalStateException");
        assertThat(exception.get(AttributeKey.stringKey("exception.message"))).isNull();
        assertThat(exception.get(AttributeKey.stringKey("exception.stacktrace")))
                .isNull();
        assertThat(exception.size()).isEqualTo(1);
        assertThat(clean.getStatus().getStatusCode()).isEqualTo(StatusCode.ERROR);
        assertThat(clean.getStatus().getDescription()).isEmpty();
    }

    @Test
    void rendersOnlySafeValues() {
        assertThat(MaskingTraceInterceptor.render("password-123")).isEqualTo("String[***]");
        assertThat(MaskingTraceInterceptor.render(42L)).isEqualTo("42");
        assertThat(MaskingTraceInterceptor.render(List.of("a", "b"))).endsWith("[size=2]");
        assertThat(MaskingTraceInterceptor.render(null)).isEqualTo("null");
    }
}
