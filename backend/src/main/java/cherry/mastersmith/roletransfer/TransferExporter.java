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

import cherry.mastersmith.permission.Setting;
import cherry.mastersmith.permission.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 受け渡しの YAML の書き出し（ROLE-091 の書き出しの形）。 */
public final class TransferExporter {

    /** ロールと、その明示の設定。 */
    public record RoleSettings(String name, Map<Target, Setting> settings) {}

    private static final Set<String> RESERVED =
            Set.of("true", "false", "yes", "no", "on", "off", "y", "n", "null", "~");
    private static final String FIRST_SPECIAL = "-?[]{},<=~.+";
    private static final String ANY_SPECIAL = ":#&*!|>'\"%@`\\";

    private TransferExporter() {}

    /** ロールの ID の順に渡されたロールを書く。 */
    public static String export(List<RoleSettings> roles) {
        StringBuilder sb = new StringBuilder("version: 1\n");
        if (roles.isEmpty()) {
            sb.append("roles: {}\n");
            return sb.toString();
        }
        sb.append("roles:\n");
        for (RoleSettings role : roles) {
            sb.append("  ").append(quote(role.name())).append(':');
            if (role.settings().isEmpty()) {
                sb.append(" {}\n");
                continue;
            }
            sb.append('\n').append("    schemas:\n");
            TreeMap<String, Map<Target, Setting>> bySchema = new TreeMap<>(TransferExporter::compare);
            role.settings()
                    .forEach((t, s) -> bySchema.computeIfAbsent(t.schemaName(), k -> new java.util.HashMap<>())
                            .put(t, s));
            for (var schema : bySchema.entrySet()) {
                sb.append("      ").append(quote(schema.getKey())).append(":\n");
                Setting schemaSetting = schema.getValue().get(Target.schema(schema.getKey()));
                values(sb, "        ", schemaSetting);
                TreeMap<String, Map<Target, Setting>> byTable = new TreeMap<>(TransferExporter::compare);
                schema.getValue().forEach((t, s) -> {
                    if (t.tableName() != null) {
                        byTable.computeIfAbsent(t.tableName(), k -> new java.util.HashMap<>())
                                .put(t, s);
                    }
                });
                if (!byTable.isEmpty()) {
                    sb.append("        tables:\n");
                    for (var table : byTable.entrySet()) {
                        sb.append("          ").append(quote(table.getKey())).append(":\n");
                        values(sb, "            ", table.getValue().get(Target.table(schema.getKey(), table.getKey())));
                        TreeMap<String, Setting> columns = new TreeMap<>(TransferExporter::compare);
                        table.getValue().forEach((t, s) -> {
                            if (t.columnName() != null) {
                                columns.put(t.columnName(), s);
                            }
                        });
                        if (!columns.isEmpty()) {
                            sb.append("            columns:\n");
                            columns.forEach((c, s) -> sb.append("              ")
                                    .append(quote(c))
                                    .append(": ")
                                    .append(s.main())
                                    .append('\n'));
                        }
                    }
                }
            }
        }
        return sb.toString();
    }

    private static void values(StringBuilder sb, String indent, Setting s) {
        if (s == null) {
            return;
        }
        if (s.main() != null) {
            sb.append(indent).append("main: ").append(s.main()).append('\n');
        }
        if (s.create() != null) {
            sb.append(indent).append("create: ").append(s.create()).append('\n');
        }
        if (s.delete() != null) {
            sb.append(indent).append("delete: ").append(s.delete()).append('\n');
        }
    }

    static int compare(String a, String b) {
        return Target.compare(Target.schema(a), Target.schema(b));
    }

    /** 名前の書き方（必要なら二重引用符で囲みエスケープする）。 */
    static String quote(String name) {
        if (!needsQuote(name)) {
            return name;
        }
        StringBuilder sb = new StringBuilder("\"");
        name.codePoints().forEach(cp -> {
            if (cp == '"' || cp == '\\') {
                sb.append('\\').appendCodePoint(cp);
            } else if (needsEscape(cp)) {
                sb.append(String.format("\\u%04X", cp));
            } else {
                sb.appendCodePoint(cp);
            }
        });
        return sb.append('"').toString();
    }

    private static boolean needsEscape(int cp) {
        return Character.getType(cp) == Character.CONTROL || cp == 0x2028 || cp == 0x2029 || cp == 0xFEFF;
    }

    static boolean needsQuote(String name) {
        if (name.isEmpty() || RESERVED.contains(name.toLowerCase(Locale.ROOT))) {
            return true;
        }
        int first = name.codePointAt(0);
        int last = name.codePointBefore(name.length());
        if (Character.isWhitespace(first)
                || Character.isWhitespace(last)
                || Character.isSpaceChar(first)
                || Character.isSpaceChar(last)) {
            return true;
        }
        if (Character.isDigit(first) || FIRST_SPECIAL.indexOf(first) >= 0) {
            return true;
        }
        return name.codePoints()
                .anyMatch(cp -> ANY_SPECIAL.indexOf(cp) >= 0
                        || needsEscape(cp)
                        || (cp != ' ' && (Character.isWhitespace(cp) || Character.isSpaceChar(cp))));
    }

    /** ファイルの中の名前を並べ替えて使う補助。 */
    static List<String> sorted(java.util.Collection<String> names) {
        List<String> list = new ArrayList<>(names);
        list.sort(TransferExporter::compare);
        return list;
    }
}
