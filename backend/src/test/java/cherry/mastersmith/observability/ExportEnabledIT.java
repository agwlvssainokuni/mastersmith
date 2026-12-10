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

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.context.TestPropertySource;

/** 外部エクスポートを有効にし、受け手が止まっていても応答が変わらない（PLT-063）。 */
@WebIntegrationTest
@TestPropertySource(
        properties = {
            "management.tracing.export.enabled=true",
            "management.logging.export.enabled=true",
            "management.otlp.metrics.export.enabled=true",
            "management.opentelemetry.tracing.export.otlp.endpoint=http://127.0.0.1:1/v1/traces",
            "management.opentelemetry.logging.export.otlp.endpoint=http://127.0.0.1:1/v1/logs",
            "management.otlp.metrics.export.url=http://127.0.0.1:1/v1/metrics",
        })
class ExportEnabledIT extends ApiTestBase {

    @Test
    void appKeepsWorkingAndSendsLogsThroughOpenTelemetry() {
        // GET /api/appearance は認証を求めない公開の口（SEC-002 の 5）。ほかの /api/** はログインが要り 401（SEC-002 の 6）。
        assertThat(http.get("/api/appearance").statusCode()).isEqualTo(200);
        assertThat(http.get("/api/no-such-api?token=x").statusCode()).isEqualTo(401);
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        assertThat(context.getLogger(Logger.ROOT_LOGGER_NAME).getAppender("OPEN_TELEMETRY"))
                .isNotNull();
    }
}
