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

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import io.micrometer.observation.ObservationFilter;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.context.Context;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.logs.LogRecordProcessor;
import io.opentelemetry.sdk.logs.ReadWriteLogRecord;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.Collection;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** 観測（トレース・ログ・指標）の守り（PLT-062〜PLT-065）。 */
@Configuration(proxyBeanMethods = false)
public class ObservabilityConfig {

    /** 外部へ送るログで値を伏せるキー。 */
    static final List<String> REDACTED_KEYS = List.of("email", "enteredEmail", "sourceIp", "userAgent");

    static final String REDACTED = "[REDACTED]";

    /** 観測の記録（トレースの属性・指標のタグ）から問い合わせを取り除く。 */
    @Bean
    public ObservationFilter queryStrippingObservationFilter() {
        return context -> {
            var low = Sanitizers.keyValues(context.getLowCardinalityKeyValues());
            var high = Sanitizers.keyValues(context.getHighCardinalityKeyValues());
            for (String key : Sanitizers.QUERY_KEYS) {
                context.removeLowCardinalityKeyValue(key);
                context.removeHighCardinalityKeyValue(key);
            }
            context.addLowCardinalityKeyValues(low);
            context.addHighCardinalityKeyValues(high);
            return context;
        };
    }

    /** 外部へ送るスパンを、送る直前に整える。 */
    @Bean
    public static BeanPostProcessor sanitizingSpanExporterPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof SpanExporter exporter && !(bean instanceof SanitizingSpanExporter)) {
                    return new SanitizingSpanExporter(exporter);
                }
                return bean;
            }
        };
    }

    /** 外部へ送るログの個人に関する値を伏せる（送る前の最初の処理として置く）。 */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public LogRecordProcessor redactingLogRecordProcessor() {
        return new LogRecordProcessor() {
            @Override
            public void onEmit(Context context, ReadWriteLogRecord logRecord) {
                for (String key : REDACTED_KEYS) {
                    AttributeKey<String> k = AttributeKey.stringKey(key);
                    if (logRecord.getAttributes().asMap().keySet().stream()
                            .anyMatch(a -> a.getKey().equals(key))) {
                        logRecord.setAttribute(k, REDACTED);
                    }
                }
            }
        };
    }

    /** ログの外部エクスポートが有効なときだけ、Logback の出力を OpenTelemetry へも流す。標準出力はそのまま。 */
    @Bean
    @ConditionalOnProperty(name = "management.logging.export.enabled", havingValue = "true")
    public SmartInitializingSingleton openTelemetryLogbackInstaller(ObjectProvider<OpenTelemetry> openTelemetry) {
        return () -> {
            OpenTelemetry otel = openTelemetry.getIfAvailable();
            if (otel == null || !(LoggerFactory.getILoggerFactory() instanceof LoggerContext context)) {
                return;
            }
            OpenTelemetryAppender appender = new OpenTelemetryAppender();
            appender.setContext(context);
            appender.setName("OPEN_TELEMETRY");
            appender.setCaptureKeyValuePairAttributes(true);
            appender.setCaptureExperimentalAttributes(false);
            appender.start();
            context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
            OpenTelemetryAppender.install(otel);
        };
    }

    /** 送る直前にスパンを整える送り手。 */
    static final class SanitizingSpanExporter implements SpanExporter {

        private final SpanExporter delegate;

        SanitizingSpanExporter(SpanExporter delegate) {
            this.delegate = delegate;
        }

        @Override
        public CompletableResultCode export(Collection<SpanData> spans) {
            return delegate.export(spans.stream().map(Sanitizers::span).toList());
        }

        @Override
        public CompletableResultCode flush() {
            return delegate.flush();
        }

        @Override
        public CompletableResultCode shutdown() {
            return delegate.shutdown();
        }
    }
}
