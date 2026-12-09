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

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.Value;
import io.opentelemetry.api.logs.Severity;
import io.opentelemetry.sdk.common.InstrumentationScopeInfo;
import io.opentelemetry.sdk.logs.data.LogRecordData;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.testing.exporter.InMemoryLogRecordExporter;
import io.opentelemetry.sdk.testing.logs.TestLogRecordData;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 外部へ送るログの4つのキーを、型によらず伏せる（PLT-063・SEC-018）。 */
class RedactingLogRecordExporterTest {

    private static LogRecordData record(Attributes attributes) {
        return TestLogRecordData.builder()
                .setResource(Resource.empty())
                .setInstrumentationScopeInfo(InstrumentationScopeInfo.create("t"))
                .setSeverity(Severity.ERROR)
                .setBodyValue(Value.of("監査イベントの記録に失敗しました"))
                .setAttributes(attributes)
                .setTotalAttributeCount(attributes.size())
                .build();
    }

    @Test
    void removesSameNamedAttributesOfAnyTypeAndSetsString() {
        InMemoryLogRecordExporter sink = InMemoryLogRecordExporter.create();
        BeanWrap wrap = new BeanWrap(sink);
        Attributes attributes = Attributes.builder()
                .put(AttributeKey.stringKey("email"), "a@example.com")
                .put(AttributeKey.longKey("email"), 42L)
                .put(AttributeKey.booleanKey("sourceIp"), true)
                .put(AttributeKey.doubleKey("userAgent"), 1.5)
                .put(AttributeKey.stringArrayKey("enteredEmail"), List.of("b@example.com"))
                .put(AttributeKey.stringKey("other"), "keep")
                .build();
        wrap.exporter().export(List.of(record(attributes)));

        LogRecordData sent = sink.getFinishedLogRecordItems().getFirst();
        Attributes out = sent.getAttributes();
        assertThat(out.size()).isEqualTo(5);
        for (String key : ObservabilityConfig.REDACTED_KEYS) {
            assertThat(out.get(AttributeKey.stringKey(key))).as(key).isEqualTo("[REDACTED]");
        }
        assertThat(out.get(AttributeKey.longKey("email"))).isNull();
        assertThat(out.get(AttributeKey.booleanKey("sourceIp"))).isNull();
        assertThat(out.get(AttributeKey.doubleKey("userAgent"))).isNull();
        assertThat(out.get(AttributeKey.stringArrayKey("enteredEmail"))).isNull();
        assertThat(out.get(AttributeKey.stringKey("other"))).isEqualTo("keep");
        assertThat(out.toString()).doesNotContain("a@example.com", "b@example.com", "42");
        assertThat(sent.getBodyValue().asString()).isEqualTo("監査イベントの記録に失敗しました");
        assertThat(sent.getSeverity()).isEqualTo(Severity.ERROR);
    }

    @Test
    void keepsRecordsWithoutRedactedKeys() {
        InMemoryLogRecordExporter sink = InMemoryLogRecordExporter.create();
        LogRecordData original = record(Attributes.of(AttributeKey.longKey("elapsedMs"), 300L));
        new BeanWrap(sink).exporter().export(List.of(original));
        assertThat(sink.getFinishedLogRecordItems()).containsExactly(original);
    }

    @Test
    void wrapsExporterBeansOnce() {
        var processor = ObservabilityConfig.redactingLogRecordExporterPostProcessor();
        Object wrapped = processor.postProcessAfterInitialization(InMemoryLogRecordExporter.create(), "x");
        assertThat(wrapped).isInstanceOf(ObservabilityConfig.RedactingLogRecordExporter.class);
        assertThat(processor.postProcessAfterInitialization(wrapped, "x")).isSameAs(wrapped);
        Object other = new Object();
        assertThat(processor.postProcessAfterInitialization(other, "y")).isSameAs(other);
    }

    private record BeanWrap(LogRecordExporter sink) {
        LogRecordExporter exporter() {
            return (LogRecordExporter) ObservabilityConfig.redactingLogRecordExporterPostProcessor()
                    .postProcessAfterInitialization(sink, "exporter");
        }
    }
}
