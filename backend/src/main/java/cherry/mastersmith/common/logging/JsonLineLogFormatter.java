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

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.logging.structured.StructuredLogFormatter;

/**
 * ログを1行1件の JSON にする（PLT-060）。
 *
 * <p>項目は {@code timestamp}・{@code level}・{@code logger}・{@code thread}・{@code message}・{@code traceId}・{@code
 * spanId}・呼び出し側のキーと値・{@code exception} の順。文の中の改行は {@code " ⏎ "} に置き換える。
 */
public class JsonLineLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");
    private static final Pattern NEWLINE = Pattern.compile("\r\n|\r|\n");
    private static final String NEWLINE_MARK = " ⏎ ";
    private static final List<String> MDC_KEYS = List.of("traceId", "spanId");

    private final ZoneId zone = ZoneId.systemDefault();

    @Override
    public String format(ILoggingEvent event) {
        StringBuilder sb = new StringBuilder(256);
        sb.append('{');
        appendField(
                sb,
                "timestamp",
                TIMESTAMP.format(Instant.ofEpochMilli(event.getTimeStamp()).atZone(zone)),
                true);
        appendField(sb, "level", event.getLevel().toString(), false);
        appendField(sb, "logger", event.getLoggerName(), false);
        appendField(sb, "thread", event.getThreadName(), false);
        String message = event.getFormattedMessage();
        appendField(
                sb, "message", message == null ? "" : NEWLINE.matcher(message).replaceAll(NEWLINE_MARK), false);
        Map<String, String> mdc = event.getMDCPropertyMap();
        if (mdc != null) {
            for (String key : MDC_KEYS) {
                String value = mdc.get(key);
                if (value != null && !value.isEmpty()) {
                    appendField(sb, key, value, false);
                }
            }
        }
        List<KeyValuePair> pairs = event.getKeyValuePairs();
        if (pairs != null) {
            for (KeyValuePair pair : pairs) {
                if (pair == null || pair.key == null) {
                    continue;
                }
                sb.append(',');
                appendString(sb, pair.key);
                sb.append(':');
                appendValue(sb, pair.value);
            }
        }
        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable != null) {
            appendField(sb, "exception", ThrowableProxyUtil.asString(throwable), false);
        }
        sb.append('}').append('\n');
        return sb.toString();
    }

    private static void appendField(StringBuilder sb, String key, String value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        appendString(sb, key);
        sb.append(':');
        appendString(sb, value);
    }

    private static void appendValue(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof Boolean
                || value instanceof Integer
                || value instanceof Long
                || value instanceof Short
                || value instanceof Byte) {
            sb.append(value);
        } else if (value instanceof Number n && Double.isFinite(n.doubleValue())) {
            sb.append(n);
        } else {
            appendString(sb, String.valueOf(value));
        }
    }

    /** JSON の文字列として書く（制御文字・引用符・逆斜線をエスケープする）。 */
    static void appendString(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20 || c == ' ' || c == ' ') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }
}
