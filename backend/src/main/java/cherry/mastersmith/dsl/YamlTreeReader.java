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
package cherry.mastersmith.dsl;

import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.events.AliasEvent;
import org.yaml.snakeyaml.events.CollectionStartEvent;
import org.yaml.snakeyaml.events.DocumentStartEvent;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.events.MappingEndEvent;
import org.yaml.snakeyaml.events.MappingStartEvent;
import org.yaml.snakeyaml.events.NodeEvent;
import org.yaml.snakeyaml.events.ScalarEvent;
import org.yaml.snakeyaml.events.SequenceEndEvent;
import org.yaml.snakeyaml.nodes.NodeId;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.resolver.Resolver;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * DSL の本文を信頼できない入力として読み、位置つきの JSON の木にする（DSL-021〜029）。
 *
 * <p>YAML の部品は事象（イベント）を作るためだけに使い、任意の型を作る仕組みは使わない。
 */
public final class YamlTreeReader {

    /** 読み込みの誤り（最初の1件）。 */
    public static final class ReadFailure extends Exception {
        private static final long serialVersionUID = 1L;
        private final transient DslError error;

        ReadFailure(DslError error) {
            super(error.key(), null, false, false);
            this.error = error;
        }

        public DslError error() {
            return error;
        }
    }

    /** 読み込みの上限。 */
    public record Limits(
            int maxBytes, int maxLineCodePoints, int maxDepth, int maxCollectionAliases, int maxExpandedNodes) {

        /** DSL の上限（DSL-020）。 */
        public static final Limits DSL = new Limits(
                DslLimits.MAX_BYTES,
                DslLimits.MAX_LINE_CODE_POINTS,
                DslLimits.MAX_DEPTH,
                DslLimits.MAX_COLLECTION_ALIASES,
                DslLimits.MAX_EXPANDED_NODES);
    }

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Resolver RESOLVER = new Resolver();

    private YamlTreeReader() {}

    /** 大きさ → 文字コード → 1行の長さ → YAML の読み込み、の順に確かめて木を作る。 */
    public static YamlDocument read(byte[] bytes) throws ReadFailure {
        return read(bytes, Limits.DSL);
    }

    /** 上限を指定して読む。 */
    public static YamlDocument read(byte[] bytes, Limits limits) throws ReadFailure {
        if (bytes.length > limits.maxBytes()) {
            throw fail(DslErrorKind.SIZE_LIMIT, null, null, "dsl.limit.size", Integer.toString(limits.maxBytes()));
        }
        String text = decode(bytes);
        checkLineLength(text, limits.maxLineCodePoints());
        Parsed parsed = parse(text, limits);
        return new Builder(parsed.events(), parsed.structure(), limits.maxExpandedNodes()).build();
    }

    private static ReadFailure fail(DslErrorKind kind, Mark mark, String pointer, String key, String... args) {
        Integer line = mark == null ? null : mark.getLine() + 1;
        Integer column = mark == null ? null : mark.getColumn() + 1;
        return new ReadFailure(new DslError(kind, line, column, pointer, key, List.of(args)));
    }

    private static String decode(byte[] bytes) throws ReadFailure {
        try {
            String text = StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
            return text.startsWith("﻿") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw fail(DslErrorKind.SYNTAX, null, null, "dsl.yaml.encoding");
        }
    }

    private static void checkLineLength(String text, int max) throws ReadFailure {
        int line = 1;
        int count = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                line++;
                count = 0;
                i++;
                continue;
            }
            int cp = text.codePointAt(i);
            count++;
            if (count > max) {
                throw new ReadFailure(new DslError(
                        DslErrorKind.SIZE_LIMIT,
                        line,
                        max + 1,
                        null,
                        "dsl.limit.line",
                        List.of(Integer.toString(max))));
            }
            i += Character.charCount(cp);
        }
    }

    /**
     * 事象を1つずつ作りながら、その場で形・深さ・別名の数・タグ・キーの形・複数の文書を確かめる（DSL-020・DSL-025〜028）。
     *
     * <p>文書の順で最初に見つかった誤りで止める（後ろの構文の誤りより、前の深さ・タグの誤りが先）。
     */
    private static Parsed parse(String text, Limits limits) throws ReadFailure {
        LoaderOptions options = new LoaderOptions();
        options.setCodePointLimit(limits.maxBytes() + 1);
        options.setMaxAliasesForCollections(Math.max(limits.maxCollectionAliases(), 1));
        options.setNestingDepthLimit(limits.maxDepth());
        options.setAllowDuplicateKeys(false);
        options.setAllowRecursiveKeys(false);
        options.setProcessComments(false);
        Yaml yaml = new Yaml(options);
        List<Event> events = new ArrayList<>();
        Analyzer analyzer = new Analyzer(limits);
        try {
            for (Event event : yaml.parse(new StringReader(text))) {
                events.add(event);
                analyzer.accept(event, events.size() - 1);
            }
        } catch (MarkedYAMLException e) {
            Mark mark = e.getProblemMark() != null ? e.getProblemMark() : e.getContextMark();
            throw fail(DslErrorKind.SYNTAX, mark, null, "dsl.yaml.malformed");
        } catch (YAMLException | IllegalArgumentException e) {
            throw fail(DslErrorKind.SYNTAX, null, null, "dsl.yaml.malformed");
        }
        return new Parsed(events, analyzer.s);
    }

    /** 読んだ事象と、1回目のたどりの記録。 */
    private record Parsed(List<Event> events, Structure structure) {}

    /** 1回目のたどりの記録: 範囲と別名の先。 */
    private static final class Structure {
        final Map<Integer, Integer> endOf = new HashMap<>();
        final Map<Integer, Integer> aliasTarget = new HashMap<>();
        final Set<Integer> recursiveAliases = new HashSet<>();
        final Map<Integer, String> scalarAnchorText = new HashMap<>();
    }

    private static final class Frame {
        final boolean mapping;
        final int start;
        final String pointer;
        boolean expectKey = true;
        String key;
        int index;

        Frame(boolean mapping, int start, String pointer) {
            this.mapping = mapping;
            this.start = start;
            this.pointer = pointer;
        }

        String childPointer() {
            return mapping ? DslPointers.child(pointer, key == null ? "" : key) : DslPointers.child(pointer, index);
        }
    }

    /** 1回目のたどり（事象ごと）: 形・深さ・別名の数・タグ・キーの形・複数の文書を確かめ、範囲と別名の先を記録する。 */
    private static final class Analyzer {
        final Structure s = new Structure();
        private final Limits limits;
        private final Map<String, Integer> anchors = new HashMap<>();
        private final Map<Integer, Boolean> isCollection = new HashMap<>();
        private final Set<Integer> open = new HashSet<>();
        private final Deque<Frame> stack = new ArrayDeque<>();
        private int documents;
        private int collectionAliases;

        Analyzer(Limits limits) {
            this.limits = limits;
        }

        void accept(Event event, int i) throws ReadFailure {
            if (event instanceof DocumentStartEvent) {
                documents++;
                if (documents > 1) {
                    throw fail(DslErrorKind.SYNTAX, event.getStartMark(), null, "dsl.yaml.malformed");
                }
                return;
            }
            if (event instanceof MappingEndEvent || event instanceof SequenceEndEvent) {
                Frame frame = stack.pop();
                s.endOf.put(frame.start, i);
                open.remove(frame.start);
                advance(stack);
                return;
            }
            if (!(event instanceof NodeEvent)) {
                return;
            }
            Frame parent = stack.peek();
            boolean isKey = parent != null && parent.mapping && parent.expectKey;
            String tag = event instanceof ScalarEvent se
                    ? se.getTag()
                    : event instanceof CollectionStartEvent ce ? ce.getTag() : null;
            if (tag != null) {
                throw fail(
                        DslErrorKind.FORBIDDEN_TAG,
                        event.getStartMark(),
                        null,
                        "dsl.tag.forbidden",
                        DslLimits.arg(tag));
            }
            if (event instanceof AliasEvent alias) {
                Integer target = anchors.get(alias.getAnchor());
                if (target == null) {
                    throw fail(DslErrorKind.SYNTAX, event.getStartMark(), null, "dsl.yaml.malformed");
                }
                if (open.contains(target)) {
                    s.recursiveAliases.add(i);
                }
                s.aliasTarget.put(i, target);
                boolean collection = Boolean.TRUE.equals(isCollection.get(target));
                if (collection) {
                    collectionAliases++;
                    if (collectionAliases > limits.maxCollectionAliases()) {
                        throw fail(
                                DslErrorKind.ALIAS_LIMIT,
                                event.getStartMark(),
                                null,
                                "dsl.limit.alias",
                                Integer.toString(limits.maxCollectionAliases()));
                    }
                }
                if (isKey) {
                    if (collection) {
                        throw fail(
                                DslErrorKind.SYNTAX,
                                event.getStartMark(),
                                pointerOrNull(parent.pointer),
                                "dsl.yaml.keyNotScalar");
                    }
                    parent.key = s.scalarAnchorText.get(target);
                }
                advance(stack);
                return;
            }
            String anchor = ((NodeEvent) event).getAnchor();
            if (event instanceof ScalarEvent scalar) {
                if (anchor != null) {
                    anchors.put(anchor, i);
                    isCollection.put(i, false);
                    s.scalarAnchorText.put(i, scalar.getValue());
                }
                s.endOf.put(i, i);
                if (isKey) {
                    parent.key = scalar.getValue();
                }
                advance(stack);
                return;
            }
            // 対応表・並びの開始
            if (isKey) {
                throw fail(
                        DslErrorKind.SYNTAX,
                        event.getStartMark(),
                        pointerOrNull(parent.pointer),
                        "dsl.yaml.keyNotScalar");
            }
            if (stack.size() + 1 > limits.maxDepth()) {
                throw fail(
                        DslErrorKind.DEPTH_LIMIT,
                        event.getStartMark(),
                        null,
                        "dsl.limit.depth",
                        Integer.toString(limits.maxDepth()));
            }
            if (anchor != null) {
                anchors.put(anchor, i);
                isCollection.put(i, true);
            }
            open.add(i);
            String pointer = parent == null ? "" : parent.childPointer();
            stack.push(new Frame(event instanceof MappingStartEvent, i, pointer));
        }
    }

    private static String pointerOrNull(String pointer) {
        return pointer == null || pointer.isEmpty() ? null : pointer;
    }

    /** 対応表ではキーと値を交互に、並びでは番号を進める（子の値を1つ読み終えたとき）。 */
    private static void advance(Deque<Frame> stack) {
        Frame frame = stack.peek();
        if (frame == null) {
            return;
        }
        if (frame.mapping) {
            frame.expectKey = !frame.expectKey;
        } else {
            frame.index++;
        }
    }

    /** 2回目のたどり: 展開後の節の数と重複キーを確かめてから、木を組む。 */
    private static final class Builder {
        private final List<Event> events;
        private final Structure s;
        private final Map<Integer, Long> sizes = new HashMap<>();
        private final Map<String, int[]> positions = new HashMap<>();
        private final int maxNodes;
        private long count;

        Builder(List<Event> events, Structure s, int maxNodes) {
            this.events = events;
            this.s = s;
            this.maxNodes = maxNodes;
        }

        YamlDocument build() throws ReadFailure {
            int rootIndex = firstNode();
            if (rootIndex < 0) {
                return new YamlDocument(null, Map.of());
            }
            check(rootIndex, "", null);
            // 根の位置（根の対応表の無い項目・根の型の誤りの位置。ROLE-092・DSL-031）
            Mark rootMark = events.get(rootIndex).getStartMark();
            positions.put("", new int[] {rootMark.getLine() + 1, rootMark.getColumn() + 1});
            JsonNode root = materialize(rootIndex, "", null);
            return new YamlDocument(root, positions);
        }

        private int firstNode() {
            for (int i = 0; i < events.size(); i++) {
                if (events.get(i) instanceof NodeEvent) {
                    return i;
                }
            }
            return -1;
        }

        private Mark markAt(int index, Mark override) {
            return override != null ? override : events.get(index).getStartMark();
        }

        private void add(long n, int index, Mark override) throws ReadFailure {
            count += n;
            if (count > maxNodes) {
                throw fail(
                        DslErrorKind.ALIAS_LIMIT,
                        markAt(index, override),
                        null,
                        "dsl.limit.expandedNodes",
                        Integer.toString(maxNodes));
            }
        }

        /** 展開した節の数（別名の先は覚えて使い回す）。 */
        private long size(int index) throws ReadFailure {
            Event event = events.get(index);
            if (event instanceof AliasEvent) {
                if (s.recursiveAliases.contains(index)) {
                    throw fail(DslErrorKind.ALIAS_LIMIT, event.getStartMark(), null, "dsl.limit.recursiveAlias");
                }
                return size(s.aliasTarget.get(index));
            }
            if (event instanceof ScalarEvent) {
                return 1;
            }
            Long cached = sizes.get(index);
            if (cached != null) {
                return cached;
            }
            long total = 1;
            int end = s.endOf.get(index);
            boolean mapping = event instanceof MappingStartEvent;
            int i = index + 1;
            boolean key = true;
            while (i < end) {
                Event child = events.get(i);
                if (mapping && key) {
                    total += 1;
                } else {
                    total += size(i);
                }
                key = !key || !mapping;
                i = next(i);
                if (total > maxNodes) {
                    break;
                }
            }
            sizes.put(index, total);
            return total;
        }

        private int next(int index) {
            Event event = events.get(index);
            if (event instanceof ScalarEvent || event instanceof AliasEvent) {
                return index + 1;
            }
            return s.endOf.get(index) + 1;
        }

        /** 文書の順にたどり、重複キーと節の数を確かめる（別名は大きさだけを足す）。 */
        private void check(int index, String pointer, Mark override) throws ReadFailure {
            Event event = events.get(index);
            if (event instanceof AliasEvent) {
                if (s.recursiveAliases.contains(index)) {
                    throw fail(DslErrorKind.ALIAS_LIMIT, event.getStartMark(), null, "dsl.limit.recursiveAlias");
                }
                add(size(s.aliasTarget.get(index)), index, override == null ? event.getStartMark() : override);
                return;
            }
            add(1, index, override);
            if (event instanceof ScalarEvent) {
                return;
            }
            int end = s.endOf.get(index);
            boolean mapping = event instanceof MappingStartEvent;
            int i = index + 1;
            int element = 0;
            Set<String> keys = new HashSet<>();
            while (i < end) {
                if (mapping) {
                    String key = keyText(i);
                    String child = DslPointers.child(pointer, key);
                    if (!keys.add(key)) {
                        throw fail(
                                DslErrorKind.DUPLICATE_KEY,
                                markAt(i, override),
                                child,
                                "dsl.key.duplicate",
                                DslLimits.arg(key));
                    }
                    add(1, i, override);
                    i = next(i);
                    check(i, child, override);
                } else {
                    check(i, DslPointers.child(pointer, element++), override);
                }
                i = next(i);
            }
        }

        private String keyText(int index) {
            Event event = events.get(index);
            if (event instanceof AliasEvent) {
                return s.scalarAnchorText.get(s.aliasTarget.get(index));
            }
            return ((ScalarEvent) event).getValue();
        }

        private JsonNode materialize(int index, String pointer, Mark override) {
            Event event = events.get(index);
            if (event instanceof AliasEvent alias) {
                return materialize(
                        s.aliasTarget.get(index), pointer, override == null ? alias.getStartMark() : override);
            }
            if (event instanceof ScalarEvent scalar) {
                return scalarValue(scalar);
            }
            int end = s.endOf.get(index);
            int i = index + 1;
            if (event instanceof MappingStartEvent) {
                ObjectNode object = NODES.objectNode();
                while (i < end) {
                    String key = keyText(i);
                    String child = DslPointers.child(pointer, key);
                    Mark mark = markAt(i, override);
                    positions.putIfAbsent(child, new int[] {mark.getLine() + 1, mark.getColumn() + 1});
                    i = next(i);
                    object.set(key, materialize(i, child, override));
                    i = next(i);
                }
                return object;
            }
            ArrayNode array = NODES.arrayNode();
            int element = 0;
            while (i < end) {
                String child = DslPointers.child(pointer, element++);
                Mark mark = markAt(i, override);
                positions.putIfAbsent(child, new int[] {mark.getLine() + 1, mark.getColumn() + 1});
                array.add(materialize(i, child, override));
                i = next(i);
            }
            return array;
        }
    }

    /** 単独の値を YAML 1.1 の暗黙の型で読む（DSL-015）。引用符つきは文字列。 */
    static JsonNode scalarValue(ScalarEvent scalar) {
        String value = scalar.getValue();
        if (scalar.getScalarStyle() != DumperOptions.ScalarStyle.PLAIN) {
            return NODES.stringNode(value);
        }
        Tag tag = RESOLVER.resolve(NodeId.scalar, value, true);
        if (Tag.NULL.equals(tag)) {
            return NODES.nullNode();
        }
        if (Tag.BOOL.equals(tag)) {
            String lower = value.toLowerCase(java.util.Locale.ROOT);
            return NODES.booleanNode(lower.equals("true") || lower.equals("yes") || lower.equals("on"));
        }
        if (Tag.INT.equals(tag) && value.indexOf(':') < 0) {
            BigInteger parsed = parseInt(value);
            if (parsed != null) {
                return parsed.bitLength() < 32
                        ? NODES.numberNode(parsed.intValue())
                        : parsed.bitLength() < 64 ? NODES.numberNode(parsed.longValue()) : NODES.numberNode(parsed);
            }
        }
        if (Tag.FLOAT.equals(tag) && value.indexOf(':') < 0) {
            try {
                return NODES.numberNode(new BigDecimal(value.replace("_", "")));
            } catch (NumberFormatException e) {
                return NODES.stringNode(value);
            }
        }
        return NODES.stringNode(value);
    }

    private static BigInteger parseInt(String raw) {
        String value = raw.replace("_", "");
        int sign = 1;
        if (value.startsWith("-")) {
            sign = -1;
            value = value.substring(1);
        } else if (value.startsWith("+")) {
            value = value.substring(1);
        }
        try {
            BigInteger result;
            if (value.startsWith("0b")) {
                result = new BigInteger(value.substring(2), 2);
            } else if (value.startsWith("0x")) {
                result = new BigInteger(value.substring(2), 16);
            } else if (value.length() > 1 && value.startsWith("0")) {
                result = new BigInteger(value.substring(1), 8);
            } else {
                result = new BigInteger(value);
            }
            return sign < 0 ? result.negate() : result;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
