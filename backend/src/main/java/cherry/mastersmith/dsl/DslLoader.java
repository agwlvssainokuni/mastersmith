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

import cherry.mastersmith.dsl.model.DslModel;
import cherry.mastersmith.dsl.model.DslModel.MenuItem;
import cherry.mastersmith.dsl.model.DslModelBuilder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * DSL を信頼できない入力として段の順（DSL-020）に読む。投入・戻し・表示・適用・生成・起動のどれも同じ検証を通す（DSL-032）。
 */
public class DslLoader {

    private final DslSchemaValidator schemaValidator;

    public DslLoader(DslSchemaValidator schemaValidator) {
        this.schemaValidator = schemaValidator;
    }

    /** 識別（DSL-060）。 */
    public static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 投入・戻し・表示・適用の前の読み直し（メニューの深さも確かめる）。 */
    public DslLoadResult load(byte[] bytes) {
        return load(bytes, false);
    }

    /** 起動時の読み込み（メニューの深さだけ外し、深すぎる枝を落とす。DSL-053）。 */
    public DslLoadResult loadAtStartup(byte[] bytes) {
        return load(bytes, true);
    }

    private DslLoadResult load(byte[] bytes, boolean startup) {
        String hash = hash(bytes);
        YamlDocument document;
        try {
            document = YamlTreeReader.read(bytes);
        } catch (YamlTreeReader.ReadFailure e) {
            return new DslLoadResult(hash, null, List.of(e.error()), 0);
        }
        DslError versionError = checkVersion(document);
        if (versionError != null) {
            return new DslLoadResult(hash, null, List.of(versionError), 0);
        }
        List<DslError> syntax = positioned(schemaValidator.validate(document.root()), document, true);
        if (!syntax.isEmpty()) {
            return new DslLoadResult(hash, null, syntax, 0);
        }
        List<DslError> semantic = positioned(DslSemanticValidator.validate(document.root(), !startup), document, false);
        if (!semantic.isEmpty()) {
            return new DslLoadResult(hash, null, semantic, 0);
        }
        DslModel model = DslModelBuilder.build(document.root());
        int pruned = 0;
        if (startup) {
            int[] counter = {0};
            List<MenuItem> menus = prune(model.menus(), 1, counter);
            pruned = counter[0];
            if (pruned > 0) {
                model = new DslModel(model.version(), menus, model.schemas());
            }
        }
        return new DslLoadResult(hash, model, List.of(), pruned);
    }

    private static DslError checkVersion(YamlDocument document) {
        JsonNode root = document.root();
        JsonNode version = root != null && root.isObject() ? root.get("version") : null;
        int[] pos = document.position("/version");
        Integer line = pos == null ? null : pos[0];
        Integer column = pos == null ? null : pos[1];
        String supported = Integer.toString(DslLimits.SUPPORTED_VERSION);
        if (version == null || version.isNull()) {
            return new DslError(
                    DslErrorKind.UNSUPPORTED_VERSION,
                    line,
                    column,
                    "/version",
                    "dsl.version.missing",
                    List.of(supported));
        }
        if (version.isIntegralNumber()
                && version.bigIntegerValue().bitLength() < 32
                && version.bigIntegerValue().intValue() == DslLimits.SUPPORTED_VERSION) {
            return null;
        }
        return new DslError(
                DslErrorKind.UNSUPPORTED_VERSION,
                line,
                column,
                "/version",
                "dsl.version.unsupported",
                List.of(DslSchemaValidator.written(version), supported));
    }

    /** 位置を付ける。書式の確かめの誤りで場所が根（pointer が無い）のときは、根の位置にする（元のアプリと同じ）。 */
    private static List<DslError> positioned(List<DslError> errors, YamlDocument document, boolean rootWhenAbsent) {
        List<DslError> result = new ArrayList<>(errors.size());
        for (DslError e : errors) {
            String pointer = e.pointer() == null && rootWhenAbsent ? "" : e.pointer();
            int[] pos = document.position(pointer);
            result.add(pos == null ? e.at(null, null) : e.at(pos[0], pos[1]));
        }
        return result;
    }

    /** 6 段目以降を子孫ごと落とし、空になったまとまりをさかのぼって落とす。 */
    static List<MenuItem> prune(List<MenuItem> items, int depth, int[] counter) {
        List<MenuItem> kept = new ArrayList<>();
        for (MenuItem item : items) {
            if (depth > DslLimits.MAX_MENU_DEPTH) {
                counter[0] += 1 + countDescendants(item);
                continue;
            }
            List<MenuItem> children = prune(item.items(), depth + 1, counter);
            if (item.table() == null && children.isEmpty()) {
                counter[0]++;
                continue;
            }
            kept.add(new MenuItem(item.label(), item.icon(), item.table(), children));
        }
        return kept;
    }

    private static int countDescendants(MenuItem item) {
        int n = 0;
        for (MenuItem child : item.items()) {
            n += 1 + countDescendants(child);
        }
        return n;
    }

    /** テスト・診断の補助: 文字列を UTF-8 で読む。 */
    public DslLoadResult load(String text) {
        return load(text.getBytes(StandardCharsets.UTF_8));
    }
}
