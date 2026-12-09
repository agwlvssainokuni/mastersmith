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

import cherry.mastersmith.support.WebIntegrationTest;
import io.opentelemetry.context.propagation.TextMapPropagator;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

/** トレースの伝え方は W3C Trace Context だけで、バゲージ・B3 を使わない（PLT-062）。 */
@WebIntegrationTest
@TestPropertySource(
        properties = {
            // 伝え方の部品は、トレースの外部エクスポートが有効なときだけ作られる
            "management.tracing.export.enabled=true",
            "management.opentelemetry.tracing.export.otlp.endpoint=http://127.0.0.1:1/v1/traces",
        })
class TracePropagationIT {

    @Autowired
    ApplicationContext context;

    @Test
    void usesW3cTraceContextWithoutBaggage() {
        TextMapPropagator propagator = context.getBean(TextMapPropagator.class);
        assertThat(propagator.fields())
                .contains("traceparent")
                .doesNotContain("baggage")
                .noneMatch(field -> field.toLowerCase(Locale.ROOT).startsWith("b3")
                        || field.toLowerCase(Locale.ROOT).startsWith("x-b3"));
    }
}
