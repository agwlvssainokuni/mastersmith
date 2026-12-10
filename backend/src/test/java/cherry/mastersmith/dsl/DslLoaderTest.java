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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.common.i18n.DisplayLanguage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class DslLoaderTest {

    static final DslLoader LOADER = new DslLoader(DslSchemaValidator.bundled());

    static String sample() {
        try (InputStream in = DslLoaderTest.class.getResourceAsStream("valid-sample.yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static DslLoadResult load(String text) {
        return LOADER.load(text);
    }

    static DslError only(DslLoadResult result) {
        assertThat(result.errors()).hasSize(1);
        return result.errors().getFirst();
    }

    @Test
    void acceptsValidSample() {
        DslLoadResult result = load(sample());
        assertThat(result.errors()).isEmpty();
        assertThat(result.model().schema().tables()).containsOnlyKeys("dept_mst", "emp_mst", "emp_view");
        assertThat(result.hash()).hasSize(64).matches("[0-9a-f]+");
    }

    /** 根の対応表に無い必須の項目の誤りは、根の位置（1 行 1 列）を指す（元のアプリと同じ）。 */
    @Test
    void rootSchemaErrorsPointToRoot() {
        var errors = load("version: 1\n").errors();
        assertThat(errors).isNotEmpty();
        assertThat(errors).allSatisfy(e -> {
            assertThat(e.line()).isEqualTo(1);
            assertThat(e.column()).isEqualTo(1);
        });
    }

    @Test
    void sizeLimit() {
        byte[] big = new byte[DslLimits.MAX_BYTES + 1];
        java.util.Arrays.fill(big, (byte) ' ');
        DslError e = only(LOADER.load(big));
        assertThat(e.kind()).isEqualTo(DslErrorKind.SIZE_LIMIT);
        assertThat(e.key()).isEqualTo("dsl.limit.size");
        assertThat(e.args()).containsExactly("10485760");
        assertThat(e.line()).isNull();
    }

    @Test
    void lineLength() {
        String ok = "version: 2\nx: 1\n#" + "a".repeat(65_535) + "\n";
        assertThat(load(ok).errors()).noneMatch(e -> e.key().equals("dsl.limit.line"));
        String emoji = "version: 2\n#" + "\uD83D\uDE00".repeat(65_535) + "\n";
        assertThat(load(emoji).errors()).noneMatch(e -> e.key().equals("dsl.limit.line"));
        DslError e = only(load("version: 2\nx: 1\n#" + "a".repeat(65_536) + "\n#" + "b".repeat(70_000)));
        assertThat(e.key()).isEqualTo("dsl.limit.line");
        assertThat(e.line()).isEqualTo(3);
        assertThat(e.column()).isEqualTo(65_537);
        assertThat(DslMessages.message(e, DisplayLanguage.JA)).isEqualTo("3 行目が1行の長さの上限（65536 文字）を超えています。");
    }

    @Test
    void encodingAndBom() {
        byte[] bad = {'v', ':', ' ', (byte) 0xC3, 0x28};
        assertThat(only(LOADER.load(bad)).key()).isEqualTo("dsl.yaml.encoding");
        byte[] bom = ("\uFEFF" + sample()).getBytes(StandardCharsets.UTF_8);
        assertThat(LOADER.load(bom).errors()).isEmpty();
    }

    @Test
    void malformedAndKeys() {
        assertThat(only(load("version: 2\n---\nversion: 2\n")).key()).isEqualTo("dsl.yaml.malformed");
        assertThat(only(load("? [a, b]\n: 1\n")).key()).isEqualTo("dsl.yaml.keyNotScalar");
        assertThat(only(load("a: 'unterminated\n")).key()).isEqualTo("dsl.yaml.malformed");
    }

    @Test
    void depthLimit() {
        String ok = "a: " + "[".repeat(49) + "]".repeat(49) + "\n";
        assertThat(load(ok).errors()).noneMatch(e -> e.kind() == DslErrorKind.DEPTH_LIMIT);
        DslError e = only(load("a: " + "[".repeat(50) + "]".repeat(50) + "\n"));
        assertThat(e.kind()).isEqualTo(DslErrorKind.DEPTH_LIMIT);
        assertThat(e.args()).containsExactly("50");
        assertThat(e.line()).isNotNull();
    }

    @Test
    void depthLimitWinsOverLaterSyntaxError() {
        // 閉じていない入れ子: 後ろの構文の誤りより、先に見つかる深さの誤りを返す（DSL-020・DSL-025）
        DslError e = only(load("a: " + "[".repeat(60)));
        assertThat(e.kind()).isEqualTo(DslErrorKind.DEPTH_LIMIT);
        assertThat(e.key()).isEqualTo("dsl.limit.depth");
        assertThat(e.line()).isEqualTo(1);
        // 51 段目の開始の位置（根の対応表が 1 段目、"a: " の後の 50 個目の "["）
        assertThat(e.column()).isEqualTo(3 + 50);
    }

    @Test
    void tagWinsOverLaterSyntaxError() {
        DslError e = only(load("version: !!int 2\nfoo: 'unterminated\n  : ]\n"));
        assertThat(e.kind()).isEqualTo(DslErrorKind.FORBIDDEN_TAG);
        assertThat(e.args()).containsExactly("tag:yaml.org,2002:int");
        assertThat(e.line()).isEqualTo(1);
    }

    @Test
    void syntaxErrorBeforeTagWins() {
        assertThat(only(load("a: 'unterminated\nb: !!int 2\n")).key()).isEqualTo("dsl.yaml.malformed");
    }

    @Test
    void aliasLimits() {
        StringBuilder ok = new StringBuilder("a: &x [1]\nb:\n");
        for (int i = 0; i < 100; i++) {
            ok.append("  - *x\n");
        }
        assertThat(load(ok.toString()).errors()).noneMatch(e -> e.kind() == DslErrorKind.ALIAS_LIMIT);
        DslError e = only(load(ok + "  - *x\n"));
        assertThat(e.key()).isEqualTo("dsl.limit.alias");
        assertThat(e.line()).isEqualTo(103);
        StringBuilder scalars = new StringBuilder("a: &x 1\nb:\n");
        for (int i = 0; i < 1000; i++) {
            scalars.append("  - *x\n");
        }
        assertThat(load(scalars.toString()).errors()).noneMatch(x -> x.kind() == DslErrorKind.ALIAS_LIMIT);
        StringBuilder laughs = new StringBuilder("a0: &a0 [x,x,x,x,x,x,x,x,x,x]\n");
        for (int i = 1; i < 9; i++) {
            laughs.append("a").append(i).append(": &a").append(i).append(" [");
            laughs.append(String.join(",", java.util.Collections.nCopies(10, "*a" + (i - 1))));
            laughs.append("]\n");
        }
        DslError bomb = only(load(laughs.toString()));
        assertThat(bomb.kind()).isEqualTo(DslErrorKind.ALIAS_LIMIT);
        assertThat(only(load("a: &x [*x]\n")).key()).isEqualTo("dsl.limit.recursiveAlias");
    }

    @Test
    void tagsAreForbidden() {
        DslError e = only(load("version: !!int 2\n"));
        assertThat(e.kind()).isEqualTo(DslErrorKind.FORBIDDEN_TAG);
        assertThat(e.args()).containsExactly("tag:yaml.org,2002:int");
        assertThat(only(load("x: !!javax.script.ScriptEngineManager [a]\n")).kind())
                .isEqualTo(DslErrorKind.FORBIDDEN_TAG);
        assertThat(only(load("label: !custom {ja: a, en: b}\n")).kind()).isEqualTo(DslErrorKind.FORBIDDEN_TAG);
    }

    @Test
    void duplicateKeys() {
        DslError e = only(load("version: 2\nversion: 2\n"));
        assertThat(e.kind()).isEqualTo(DslErrorKind.DUPLICATE_KEY);
        assertThat(e.path()).isEqualTo("version");
        assertThat(e.line()).isEqualTo(2);
        assertThat(e.column()).isEqualTo(1);
    }

    @Test
    void versionChecks() {
        assertThat(only(load("version: 1\n")).args()).containsExactly("1", "2");
        assertThat(DslMessages.message(only(load("version: 1\n")), DisplayLanguage.JA))
                .startsWith("書式の版 1 は使えません");
        assertThat(only(load("version: 2.0\n")).args()).containsExactly("2.0", "2");
        assertThat(only(load("version: \"2\"\n")).args()).containsExactly("2", "2");
        DslError missing = only(load("menus: []\n"));
        assertThat(missing.key()).isEqualTo("dsl.version.missing");
        assertThat(missing.path()).isEqualTo("version");
        assertThat(missing.line()).isNull();
        assertThat(only(load("")).key()).isEqualTo("dsl.version.missing");
        assertThat(load("version: 0x2\n").errors()).extracting(DslError::kind).containsOnly(DslErrorKind.SYNTAX);
    }

    @Test
    void syntaxErrorsWithPositions() {
        String text = sample().replace(
                        "        label: { ja: 部署, en: dept_mst }\n        view: false\n", "        view: \"no\"\n");
        DslLoadResult r = load(text);
        assertThat(r.errors()).extracting(DslError::key).containsExactly("dsl.syntax.required", "dsl.syntax.type");
        assertThat(r.errors()).allSatisfy(e -> {
            assertThat(e.line()).isNotNull();
            assertThat(e.path()).startsWith("schemas.sales.tables.dept_mst");
        });
        String secrets = sample().replace(
                        "    label: { ja: 販売, en: Sales }\n",
                        "    label: { ja: 販売, en: Sales }\n    url: jdbc:mysql://db.example.com/x\n    password: dummy-value\n");
        List<DslError> errors = load(secrets).errors();
        assertThat(errors)
                .extracting(DslError::key)
                .containsExactly("dsl.syntax.unknownProperty", "dsl.syntax.unknownProperty");
        assertThat(errors.toString()
                        + errors.stream().map(e -> String.join(",", e.args())).toList())
                .doesNotContain("db.example.com")
                .doesNotContain("dummy-value");
    }

    @Test
    void searchListAndValidationSyntax() {
        String base = sample();
        String noOperator = base.replace(
                "search: { enabled: true, operator: EQUALS, default: null, collapsed: false }",
                "search: { enabled: true, collapsed: false }");
        DslError e = only(load(noOperator));
        assertThat(e.key()).isEqualTo("dsl.syntax.required");
        assertThat(e.args()).containsExactly("operator");
        String nullOperator = base.replace(
                "search: { enabled: true, operator: EQUALS, default: null, collapsed: false }",
                "search: { enabled: true, operator: null, collapsed: false }");
        assertThat(only(load(nullOperator)).key()).isEqualTo("dsl.syntax.enum");
        String orderZero = base.replace(
                "list: { visible: true, order: 1, width: null, sortable: true, defaultSort: ASC, format: null }",
                "list: { visible: true, order: 0, sortable: true }");
        DslError z = only(load(orderZero));
        assertThat(z.key()).isEqualTo("dsl.syntax.minimum");
        assertThat(z.args()).containsExactly("1", "0");
        String requiredValue = base.replace(
                "- { type: required, origin: DB }\n              - { type: maxLength",
                "- { type: required, value: 1, origin: DB }\n              - { type: maxLength");
        DslError not = only(load(requiredValue));
        assertThat(not.key()).isEqualTo("dsl.syntax.invalid");
        assertThat(not.args()).containsExactly("not");
        String minString =
                base.replace("{ type: min, value: 1, origin: MANUAL }", "{ type: min, value: \"a\", origin: MANUAL }");
        DslError type = only(load(minString));
        assertThat(type.key()).isEqualTo("dsl.syntax.type");
        assertThat(type.args()).containsExactly("number", "a");
        String formOn = base.replace(
                "formPart: number\n            search: { enabled: true, operator: EQUALS, collapsed: false }\n            list: { visible: true, order: 1, sortable: true, defaultSort",
                "formPart: on\n            search: { enabled: true, operator: EQUALS, collapsed: false }\n            list: { visible: true, order: 1, sortable: true, defaultSort");
        DslError on = only(load(formOn));
        assertThat(on.key()).isEqualTo("dsl.syntax.enum");
        assertThat(on.args().getFirst()).isEqualTo("true");
    }

    @Test
    void semanticErrors() {
        String base = sample();
        String unknownMenu =
                base.replace("table: { schema: sales, name: emp_view }", "table: { schema: sales, name: nothing }");
        DslError m = only(load(unknownMenu));
        assertThat(m.key()).isEqualTo("dsl.semantic.menu.unknownTable");
        assertThat(m.args()).containsExactly("sales.nothing");
        assertThat(m.path()).isEqualTo("menus.1.table");
        assertThat(m.kind()).isEqualTo(DslErrorKind.SEMANTIC);
        String pk = base.replace("primaryKey: [dept_code]", "primaryKey: [DEPT_CODE]");
        DslError p = only(load(pk));
        assertThat(p.key()).isEqualTo("dsl.semantic.reference.unknownColumn");
        assertThat(p.path()).isEqualTo("schemas.sales.tables.dept_mst.primaryKey.0");
        String order = base.replace(
                "list: { visible: true, order: 2, sortable: true }\n            detail: { visible: true }\n            validations:\n              - { type: required, origin: DB }\n          kind:",
                "list: { visible: true, order: 1, sortable: true }\n            detail: { visible: true }\n            validations:\n              - { type: required, origin: DB }\n          kind:");
        DslError o = only(load(order));
        assertThat(o.key()).isEqualTo("dsl.semantic.list.duplicateOrder");
        assertThat(o.path()).isEqualTo("schemas.sales.tables.dept_mst.columns.dept_name.list.order");
        String minMax =
                base.replace("{ type: min, value: 1, origin: MANUAL }", "{ type: min, value: 100000, origin: MANUAL }");
        DslError mm = only(load(minMax));
        assertThat(mm.key()).isEqualTo("dsl.semantic.validation.minGreaterThanMax");
        assertThat(mm.args()).containsExactly("100000", "99999");
        assertThat(mm.path()).endsWith("validations.2");
        String pattern = base.replace("\"^[A-Z0-9]+$\"", "\"[a-\"");
        assertThat(only(load(pattern)).key()).isEqualTo("dsl.semantic.validation.invalidPattern");
        String mismatch = base.replace(
                "formPart: select\n            search: { enabled: true, operator: CHOICE, collapsed: true }",
                "formPart: text\n            search: { enabled: true, operator: CHOICE, collapsed: true }");
        DslError mi = only(load(mismatch));
        assertThat(mi.key()).isEqualTo("dsl.semantic.options.mismatch");
        assertThat(mi.args()).containsExactly("text", "FIXED");
        assertThat(mi.path()).endsWith("kind.options");
    }

    @Test
    void menuDepthAndPruning() {
        String deep = "version: 2\nmenus:\n  - label: {ja: a, en: a}\n    items:\n      - label: {ja: b, en: b}\n"
                + "        items:\n          - label: {ja: c, en: c}\n            items:\n"
                + "              - label: {ja: d, en: d}\n                items:\n"
                + "                  - label: {ja: e, en: e}\n                    items:\n"
                + "                      - label: {ja: f, en: f}\n                        table: {schema: s, name: t}\n"
                + "                      - label: {ja: g, en: g}\n                        table: {schema: s, name: t}\n"
                + "schemas:\n  s:\n    label: {ja: s, en: s}\n    tables:\n      t:\n        label: {ja: t, en: t}\n"
                + "        view: false\n        primaryKey: []\n        foreignKeys: []\n        columns:\n"
                + "          c:\n            label: {ja: c, en: c}\n            dbType: {name: int, nullable: true}\n"
                + "            formPart: number\n            search: {enabled: false, collapsed: false}\n"
                + "            list: {visible: false, sortable: false}\n            detail: {visible: true}\n"
                + "            validations: []\n";
        List<DslError> errors = load(deep).errors();
        assertThat(errors)
                .extracting(DslError::path)
                .containsExactly(
                        "menus.0.items.0.items.0.items.0.items.0.items.0",
                        "menus.0.items.0.items.0.items.0.items.0.items.1");
        DslLoadResult startup = LOADER.loadAtStartup(deep.getBytes(StandardCharsets.UTF_8));
        assertThat(startup.ok()).isTrue();
        assertThat(startup.model().menus()).isEmpty();
        assertThat(startup.prunedMenuItems()).isEqualTo(7);
    }

    @Test
    void messagesExistForAllKeys() {
        assertThat(DslMessages.keys()).hasSize(35);
        DslError unknownKey = new DslError(DslErrorKind.SEMANTIC, null, null, null, "dsl.no.such.key", List.of());
        String unknownJa = DslMessages.message(unknownKey, DisplayLanguage.JA);
        String unknownEn = DslMessages.message(unknownKey, DisplayLanguage.EN);
        for (String key : DslMessages.keys()) {
            DslError error = new DslError(DslErrorKind.SEMANTIC, null, null, null, key, List.of());
            String ja = DslMessages.message(error, DisplayLanguage.JA);
            String en = DslMessages.message(error, DisplayLanguage.EN);
            // 鍵ごとに日本語・英語の文言があり、鍵の無いときの汎用の文言に落ちない
            assertThat(ja).as(key + " (ja)").isNotBlank().isNotEqualTo(unknownJa);
            assertThat(en).as(key + " (en)").isNotBlank().isNotEqualTo(unknownEn);
            assertThat(ja).as(key + " (ja は日本語)").containsPattern("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsHan}]");
            assertThat(en).as(key + " (en は英語)").doesNotContainPattern("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsHan}]");
        }
    }
}
