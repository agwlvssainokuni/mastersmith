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
package cherry.mastersmith.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class JsonLineLogFormatterTest {

    private final JsonLineLogFormatter formatter = new JsonLineLogFormatter();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Logger logger = new LoggerContext().getLogger("cherry.mastersmith.Test");

    private LoggingEvent event(String message, Throwable t) {
        return event(message, t, Map.of());
    }

    private LoggingEvent event(String message, Throwable t, Map<String, String> mdc) {
        LoggingEvent event = new LoggingEvent("fqcn", logger, Level.WARN, message, t, null);
        event.setThreadName("main");
        event.setTimeStamp(0L);
        event.setMDCPropertyMap(mdc);
        return event;
    }

    @Test
    void writesOneJsonObjectPerLineWithFieldsInOrder() {
        LoggingEvent event = event(
                "hello",
                null,
                Map.of("traceId", "0af7651916cd43dd8448eb211c80319c", "spanId", "b7ad6b7169203331", "other", "x"));
        event.setKeyValuePairs(List.of(new KeyValuePair("code", "NOT_FOUND"), new KeyValuePair("status", 404)));

        String line = formatter.format(event);

        assertThat(line).endsWith("\n");
        assertThat(line.strip()).doesNotContain("\n");
        JsonNode node = mapper.readTree(line);
        assertThat(node.propertyNames())
                .containsExactly(
                        "timestamp", "level", "logger", "thread", "message", "traceId", "spanId", "code", "status");
        assertThat(node.get("timestamp").asString()).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}.+");
        assertThat(node.get("level").asString()).isEqualTo("WARN");
        assertThat(node.get("status").asInt()).isEqualTo(404);
        assertThat(node.has("other")).isFalse();
    }

    @Test
    void replacesNewlinesInMessage() {
        String line = formatter.format(event("a\r\nb\rc\nd", null));
        JsonNode node = mapper.readTree(line);
        assertThat(node.get("message").asString()).isEqualTo("a ⏎ b ⏎ c ⏎ d");
    }

    @Test
    void writesExceptionStackTrace() {
        String line = formatter.format(event("failed", new IllegalStateException("boom")));
        JsonNode node = mapper.readTree(line);
        String exception = node.get("exception").asString();
        assertThat(exception).contains("IllegalStateException").contains("boom");
        // スタックの各行（at ...）が、投げた所（このメソッド）を含めて入る
        assertThat(exception.lines())
                .hasSizeGreaterThan(1)
                .anySatisfy(l -> assertThat(l)
                        .matches("\\s+at "
                                + JsonLineLogFormatterTest.class.getName().replace(".", "\\.")
                                + "\\.writesExceptionStackTrace\\(.*"));
        assertThat(line.strip()).doesNotContain("\n");
    }

    @Test
    void escapesControlCharacters() {
        StringBuilder sb = new StringBuilder();
        JsonLineLogFormatter.appendString(sb, "\"\\\u0001\t");
        assertThat(sb).hasToString("\"\\\"\\\\\\u0001\\t\"");
    }
}
