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

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.common.Value;
import io.opentelemetry.api.logs.Severity;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.common.InstrumentationScopeInfo;
import io.opentelemetry.sdk.logs.data.LogRecordData;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.data.DelegatingSpanData;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.data.StatusData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 観測の記録から問い合わせの文字・例外の文を取り除く（PLT-062）。 */
public final class Sanitizers {

    /** URL を値に持つ属性（? の前までにする）。 */
    static final Set<String> URL_KEYS = Set.of("http.url", "url.full", "url.path", "http.target", "uri");

    /** 問い合わせだけを表す属性（消す）。 */
    static final Set<String> QUERY_KEYS = Set.of("url.query", "http.query");

    /** 例外の出来事から消す属性。 */
    static final Set<String> EXCEPTION_DETAIL_KEYS = Set.of("exception.message", "exception.stacktrace");

    private Sanitizers() {}

    static String stripQuery(String value) {
        if (value == null) {
            return null;
        }
        int q = value.indexOf('?');
        return q < 0 ? value : value.substring(0, q);
    }

    /** 観測のキーと値（指標のタグ・トレースの属性の元）。 */
    public static KeyValues keyValues(KeyValues values) {
        List<KeyValue> kept = new ArrayList<>();
        for (KeyValue kv : values) {
            if (QUERY_KEYS.contains(kv.getKey())) {
                continue;
            }
            kept.add(URL_KEYS.contains(kv.getKey()) ? KeyValue.of(kv.getKey(), stripQuery(kv.getValue())) : kv);
        }
        return KeyValues.of(kept);
    }

    /** スパンの属性。 */
    public static Attributes attributes(Attributes attributes) {
        AttributesBuilder b = Attributes.builder();
        attributes.forEach((key, value) -> {
            String name = key.getKey();
            if (QUERY_KEYS.contains(name)) {
                return;
            }
            if (URL_KEYS.contains(name) && value instanceof String s) {
                b.put(AttributeKey.stringKey(name), stripQuery(s));
            } else {
                @SuppressWarnings("unchecked")
                AttributeKey<Object> k = (AttributeKey<Object>) key;
                b.put(k, value);
            }
        });
        return b.build();
    }

    /** 外部へ送るスパン（問い合わせ・例外の文・状態の説明を取り除く）。 */
    public static SpanData span(SpanData span) {
        Attributes attributes = attributes(span.getAttributes());
        List<EventData> events = new ArrayList<>();
        for (EventData e : span.getEvents()) {
            AttributesBuilder b = Attributes.builder();
            e.getAttributes().forEach((key, value) -> {
                if (!EXCEPTION_DETAIL_KEYS.contains(key.getKey())) {
                    @SuppressWarnings("unchecked")
                    AttributeKey<Object> k = (AttributeKey<Object>) key;
                    b.put(k, value);
                }
            });
            Attributes ea = b.build();
            events.add(EventData.create(e.getEpochNanos(), e.getName(), ea, ea.size()));
        }
        StatusData status = span.getStatus().getStatusCode() == StatusCode.ERROR
                ? StatusData.create(StatusCode.ERROR, "")
                : span.getStatus();
        String name = stripQuery(span.getName());
        return new DelegatingSpanData(span) {
            @Override
            public String getName() {
                return name;
            }

            @Override
            public Attributes getAttributes() {
                return attributes;
            }

            @Override
            public List<EventData> getEvents() {
                return events;
            }

            @Override
            public int getTotalRecordedEvents() {
                return events.size();
            }

            @Override
            public StatusData getStatus() {
                return status;
            }
        };
    }

    /**
     * 外部へ送るログの属性で、伏せるキーと同じ名前の属性を型によらずすべて消し、文字列の伏せ字を1つだけ置く（PLT-063・SEC-018）。
     * 伏せるキーが無ければ元の属性のまま返す。
     */
    public static Attributes redactLogAttributes(Attributes attributes, Collection<String> redactedKeys, String mask) {
        Set<String> present = new LinkedHashSet<>();
        attributes.forEach((key, value) -> {
            if (redactedKeys.contains(key.getKey())) {
                present.add(key.getKey());
            }
        });
        if (present.isEmpty()) {
            return attributes;
        }
        AttributesBuilder builder = attributes.toBuilder();
        builder.removeIf(key -> present.contains(key.getKey()));
        for (String name : present) {
            builder.put(AttributeKey.stringKey(name), mask);
        }
        return builder.build();
    }

    /** ログの記録の属性を伏せたもの（ほかの項目は元のまま）。 */
    public static LogRecordData logRecord(LogRecordData data, Collection<String> redactedKeys, String mask) {
        Attributes original = data.getAttributes();
        Attributes redacted = redactLogAttributes(original, redactedKeys, mask);
        if (redacted == original) {
            return data;
        }
        return new RedactedLogRecordData(data, redacted);
    }

    /** 属性だけを差し替えたログの記録。 */
    private record RedactedLogRecordData(LogRecordData delegate, Attributes attributes) implements LogRecordData {

        @Override
        public Resource getResource() {
            return delegate.getResource();
        }

        @Override
        public InstrumentationScopeInfo getInstrumentationScopeInfo() {
            return delegate.getInstrumentationScopeInfo();
        }

        @Override
        public long getTimestampEpochNanos() {
            return delegate.getTimestampEpochNanos();
        }

        @Override
        public long getObservedTimestampEpochNanos() {
            return delegate.getObservedTimestampEpochNanos();
        }

        @Override
        public SpanContext getSpanContext() {
            return delegate.getSpanContext();
        }

        @Override
        public Severity getSeverity() {
            return delegate.getSeverity();
        }

        @Override
        public String getSeverityText() {
            return delegate.getSeverityText();
        }

        @Override
        @SuppressWarnings("deprecation")
        public io.opentelemetry.sdk.logs.data.Body getBody() {
            return delegate.getBody();
        }

        @Override
        public Value<?> getBodyValue() {
            return delegate.getBodyValue();
        }

        @Override
        public Attributes getAttributes() {
            return attributes;
        }

        @Override
        public int getTotalAttributeCount() {
            return delegate.getTotalAttributeCount() - delegate.getAttributes().size() + attributes.size();
        }

        @Override
        public String getEventName() {
            return delegate.getEventName();
        }
    }
}
