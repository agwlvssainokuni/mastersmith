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

package cherry.mastersmith.dslmanage;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** DSL の操作の指標とログ（DSL-122・DSL-123）。 */
@Component
public class DslMetrics {

    private static final Logger log = LoggerFactory.getLogger(DslMetrics.class);
    static final String METRIC = "mastersmith.dsl.operation";

    private final ObjectProvider<MeterRegistry> registry;

    public DslMetrics(ObjectProvider<MeterRegistry> registry) {
        this.registry = registry;
    }

    /** 1つの操作を記録する。 */
    public void record(String operation, String outcome, long startNanos, String hash, DslSource source) {
        long nanos = System.nanoTime() - startNanos;
        MeterRegistry r = registry.getIfAvailable();
        if (r != null) {
            Timer.builder(METRIC)
                    .tag("operation", operation)
                    .tag("outcome", outcome)
                    .register(r)
                    .record(Duration.ofNanos(nanos));
        }
        var event = log.atInfo()
                .setMessage("DSL の操作を終えました")
                .addKeyValue("dsl.operation", operation)
                .addKeyValue("dsl.outcome", outcome)
                .addKeyValue("dsl.durationMs", nanos / 1_000_000L);
        if (hash != null) {
            event.addKeyValue("dsl.hash", hash.substring(0, Math.min(12, hash.length())));
        }
        if (source != null) {
            event.addKeyValue("dsl.source", source.name());
        }
        event.log();
    }
}
