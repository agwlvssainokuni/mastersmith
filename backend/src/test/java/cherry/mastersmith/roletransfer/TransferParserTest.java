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
package cherry.mastersmith.roletransfer;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TransferParserTest {

    static TransferParser.Result parse(String yaml) {
        return TransferParser.parse(yaml.getBytes(StandardCharsets.UTF_8), 5_242_880);
    }

    static String reasons(String yaml) {
        var r = parse(yaml);
        assertThat(r).isInstanceOf(TransferParser.Invalid.class);
        return ((TransferParser.Invalid) r)
                .errors().stream().map(TransferFile.Error::reason).toList().toString();
    }

    @Test
    void acceptsValidFile() {
        var r = parse(
                "version: 1\nroles:\n  営業:\n    schemas:\n      sales:\n        main: FULL\n        create: true\n"
                        + "        tables:\n          emp:\n            main: READ\n            delete: false\n"
                        + "            columns:\n              salary:\n                main: NONE\n  空: {}\n");
        assertThat(r).isInstanceOf(TransferParser.Parsed.class);
    }

    @Test
    void reportsErrors() {
        assertThat(reasons("version: 1\nroles:\n  a: [")).contains("SYNTAX");
        assertThat(reasons("version: 2\nroles: {}\n")).contains("UNSUPPORTED_VERSION");
        assertThat(reasons("roles: {}\n")).contains("MISSING_KEY");
        assertThat(reasons("version: 1\nroles: {}\nextra: 1\n")).contains("UNKNOWN_KEY");
        assertThat(reasons("version: 1\nroles:\n  a: {}\n  a: {}\n")).contains("DUPLICATE_KEY");
        assertThat(reasons("version: 1\nroles:\n  a:\n    schemas:\n      s:\n        main: ALL\n"))
                .contains("INVALID_VALUE");
        assertThat(reasons("version: 1\nroles:\n  a:\n    schemas:\n      s:\n        create: maybe\n"))
                .contains("INVALID_VALUE");
        assertThat(reasons("version: 1\nroles:\n  \" \": {}\n")).contains("INVALID_ROLE_NAME");
        assertThat(reasons("version: 1\nroles:\n  a:\n    schemas:\n      \"\": {}\n"))
                .contains("INVALID_TARGET_NAME");
        assertThat(reasons("version: 1\nroles:\n  a:\n    schemas:\n      s:\n        tables:\n          t:\n"
                        + "            columns:\n              c:\n                create: true\n"))
                .contains("COLUMN_AUX_NOT_ALLOWED");
        assertThat(reasons("version: 1\nroles:\n  a:\n    unknown: 1\n")).contains("UNKNOWN_KEY");
        // 全角の Ａ と ａ は名前の鍵（正規化して小文字にしたもの）が同じなので、ロールの重なり
        assertThat(reasons("version: 1\nroles:\n  Ａ: {}\n  ａ: {}\n")).isEqualTo("[DUPLICATE_ROLE]");
        assertThat(reasons("version: 1\nroles: [1]\n")).isEqualTo("[INVALID_VALUE]");
        assertThat(reasons("version: 1\nroles:\n  a: !!str x\n")).isEqualTo("[TAG_NOT_ALLOWED]");
        assertThat(reasons("version: 1\nroles:\n  a: &x {}\n  b: *x\n")).isEqualTo("[TOO_MANY_ALIASES]");
        assertThat(reasons("")).isEqualTo("[INVALID_VALUE]");
    }

    @Test
    void nullColumnIsOneError() {
        for (String value : new String[] {"", " null", " ~"}) {
            assertThat(reasons("version: 1\nroles:\n  a:\n    schemas:\n      s:\n        tables:\n          t:\n"
                            + "            columns:\n              PRICE:" + value + "\n"))
                    .isEqualTo("[INVALID_VALUE]");
        }
    }

    /** 根の対応表の無い項目・根の型の誤りは、根の位置（1 行 1 列）を指す（ROLE-092）。 */
    @Test
    void rootErrorsPointToRoot() {
        for (String yaml : new String[] {"version: 1\n", "xxx\n"}) {
            var r = (TransferParser.Invalid) parse(yaml);
            var e = r.errors().get(0);
            assertThat(e.line()).isEqualTo(1);
            assertThat(e.column()).isEqualTo(1);
        }
    }

    @Test
    void rejectsTooLarge() {
        assertThat(TransferParser.parse("version: 1\nroles: {}\n".getBytes(StandardCharsets.UTF_8), 5))
                .isInstanceOf(TransferParser.TooLarge.class);
    }

    @Test
    void quotesNamesThatNeedIt() {
        for (String name :
                new String[] {"true", "null", "1", "a: b", "-x", " x", "#x", "x ", "", "~", "@a", "'a", "a\"b"}) {
            assertThat(TransferExporter.needsQuote(name)).as(name).isTrue();
        }
        assertThat(TransferExporter.needsQuote("営業")).isFalse();
        assertThat(TransferExporter.quote("a\"b"))
                .startsWith("\"")
                .endsWith("\"")
                .contains("\\");
        assertThat(TransferExporter.sorted(java.util.List.of("b", "a", "営"))).containsExactly("a", "b", "営");
    }
}
