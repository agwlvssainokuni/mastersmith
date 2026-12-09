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
import java.util.List;
import org.junit.jupiter.api.Test;

class TransferParserTest {

    private static TransferParser.Result parse(String text) {
        return TransferParser.parse(text.getBytes(StandardCharsets.UTF_8), 5_242_880);
    }

    private static List<TransferFile.Error> errors(String text) {
        TransferParser.Result r = parse(text);
        assertThat(r).isInstanceOf(TransferParser.Invalid.class);
        return ((TransferParser.Invalid) r).errors();
    }

    @Test
    void validatesStructure() {
        assertThat(errors("version: 2\nroles: {}\n"))
                .extracting(TransferFile.Error::reason)
                .containsExactly("UNSUPPORTED_VERSION");
        assertThat(errors("version: 2\nroles: {}\n").getFirst().path()).isEqualTo("version");
        List<TransferFile.Error> missing = errors("version: 1\n");
        assertThat(missing).extracting(TransferFile.Error::reason).containsExactly("MISSING_KEY");
        assertThat(missing.getFirst().path()).isEqualTo("roles");
        List<TransferFile.Error> main =
                errors("version: 1\nroles:\n  営業:\n    schemas:\n      S:\n        main: read\n");
        assertThat(main.getFirst().reason()).isEqualTo("INVALID_VALUE");
        assertThat(main.getFirst().path()).isEqualTo("roles.営業.schemas.S.main");
        assertThat(main.toString()).doesNotContain("read\"");
        assertThat(errors("version: 1\nroles:\n  R:\n    schemas:\n      S:\n        tables:\n          T:\n"
                        + "            columns:\n              C: {create: true}\n"))
                .extracting(TransferFile.Error::reason)
                .containsExactly("COLUMN_AUX_NOT_ALLOWED");
        assertThat(errors("version: 1\nroles:\n  Sales: {}\n  sales: {}\n"))
                .extracting(TransferFile.Error::reason)
                .containsExactly("DUPLICATE_ROLE");
        assertThat(errors("version: 1\nroles: !!binary aGVsbG8=\n"))
                .extracting(TransferFile.Error::reason)
                .containsExactly("TAG_NOT_ALLOWED");
        assertThat(errors("version: 1\nroles:\n  R:\n    schemas:\n      S: &a {main: READ}\n      T: *a\n"))
                .extracting(TransferFile.Error::reason)
                .containsExactly("TOO_MANY_ALIASES");
        assertThat(errors("version: 1\nroles:\n  R:\n    schemas:\n      S:\n        create: 'true'\n"))
                .extracting(TransferFile.Error::reason)
                .containsExactly("INVALID_VALUE");
        assertThat(parse("version: 1\nroles:\n  R:\n    schemas:\n      S:\n        create: yes\n"))
                .isInstanceOf(TransferParser.Parsed.class);
    }

    @Test
    void limitsErrorsToOneHundred() {
        StringBuilder sb = new StringBuilder("version: 1\nroles:\n  R:\n    schemas:\n");
        for (int i = 0; i < 150; i++) {
            sb.append("      S").append(i).append(":\n        main: bad\n");
        }
        assertThat(errors(sb.toString())).hasSize(100);
    }

    @Test
    void depthLimit() {
        String deep10 = "version: 1\nroles: {a: {b: {c: {d: {e: {f: {g: {h: {}}}}}}}}}\n";
        assertThat(parse(deep10)).isNotInstanceOf(TransferParser.TooLarge.class);
        if (parse(deep10) instanceof TransferParser.Invalid inv) {
            assertThat(inv.errors()).extracting(TransferFile.Error::reason).doesNotContain("TOO_DEEP");
        }
        String deep11 = "version: 1\nroles: {a: {b: {c: {d: {e: {f: {g: {h: {i: {}}}}}}}}}}\n";
        assertThat(errors(deep11)).extracting(TransferFile.Error::reason).containsExactly("TOO_DEEP");
        assertThat(parse("version: 1\n#" + "a".repeat(65_537) + "\nroles: {}\n"))
                .isInstanceOf(TransferParser.TooLarge.class);
    }

    @Test
    void quotesNames() {
        assertThat(TransferExporter.quote("営業")).isEqualTo("営業");
        assertThat(TransferExporter.quote("true")).isEqualTo("\"true\"");
        assertThat(TransferExporter.quote("")).isEqualTo("\"\"");
        assertThat(TransferExporter.quote(" a")).isEqualTo("\" a\"");
        assertThat(TransferExporter.quote("1st")).isEqualTo("\"1st\"");
        assertThat(TransferExporter.quote("a:b")).isEqualTo("\"a:b\"");
        assertThat(TransferExporter.quote("a\"b")).isEqualTo("\"a\\\"b\"");
        assertThat(TransferExporter.quote("a b")).isEqualTo("a b");
        assertThat(TransferExporter.quote("a\u3000b")).isEqualTo("\"a\u3000b\"");
    }
}
