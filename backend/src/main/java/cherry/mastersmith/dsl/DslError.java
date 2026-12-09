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

import java.util.List;

/**
 * DSL の誤り（DSL-035）。
 *
 * @param kind 種類
 * @param line 行（1 から。無ければ null）
 * @param column 列（1 から。無ければ null）
 * @param pointer 場所（JSON Pointer。根は null）
 * @param key 文言の鍵
 * @param args 埋める値
 */
public record DslError(DslErrorKind kind, Integer line, Integer column, String pointer, String key, List<String> args) {

    public DslError {
        args = List.copyOf(args);
    }

    /** 応答の場所（`/` を `.` に替え、`~1`・`~0` を元の文字に戻す）。 */
    public String path() {
        return DslPointers.toPath(pointer);
    }

    /** 位置を付け替える。 */
    public DslError at(Integer newLine, Integer newColumn) {
        return new DslError(kind, newLine, newColumn, pointer, key, args);
    }

    @Override
    public String toString() {
        return "DslError[kind=" + kind + ", line=" + line + ", column=" + column + ", key=" + key + ", args="
                + args.size() + "]";
    }
}
