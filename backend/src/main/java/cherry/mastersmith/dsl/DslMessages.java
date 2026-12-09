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

import cherry.mastersmith.common.i18n.DisplayLanguage;
import java.util.List;
import java.util.Map;

/** 文言の鍵の一覧と、文言の組み立て（DSL-037・DSL-038）。 */
public final class DslMessages {

    private record Text(String ja, String en) {}

    private static final Map<String, Text> TEXTS = Map.ofEntries(
            Map.entry(
                    "dsl.limit.size",
                    new Text("本文が大きさの上限（{0} バイト）を超えています。", "The DSL exceeds the size limit ({0} bytes).")),
            Map.entry(
                    "dsl.limit.line",
                    new Text(
                            "{0} 行目が1行の長さの上限（{1} 文字）を超えています。",
                            "Line {0} exceeds the line length limit ({1} characters).")),
            Map.entry(
                    "dsl.limit.depth",
                    new Text("入れ子の深さが上限（{0}）を超えています。", "The nesting depth exceeds the limit ({0}).")),
            Map.entry(
                    "dsl.limit.alias",
                    new Text("別名（アンカー）の数が上限（{0}）を超えています。", "The number of aliases exceeds the limit ({0}).")),
            Map.entry(
                    "dsl.limit.expandedNodes",
                    new Text(
                            "別名を展開した後の要素の数が上限（{0}）を超えています。",
                            "The number of nodes after expanding aliases exceeds the limit ({0}).")),
            Map.entry("dsl.limit.recursiveAlias", new Text("別名が自分自身を含んでいます。", "An alias refers to itself.")),
            Map.entry("dsl.tag.forbidden", new Text("タグ（{0}）は使えません。", "Tags ({0}) are not allowed.")),
            Map.entry("dsl.key.duplicate", new Text("キー「{0}」が重なっています。", "The key \"{0}\" is duplicated.")),
            Map.entry(
                    "dsl.version.missing",
                    new Text(
                            "書式の版（version）がありません。書式の版 {0}（スキーマの階層あり）で書いてください。既定の DSL を生成し直すと版 {0} で得られます。",
                            "The format version (version) is missing. Write the DSL in format version {0} (with the schema level). Generating the default DSL again gives version {0}.")),
            Map.entry(
                    "dsl.version.unsupported",
                    new Text(
                            "書式の版 {0} には対応していません。書式の版 {1}（スキーマの階層あり）で書いてください。既定の DSL を生成し直すと版 {1} で得られます。",
                            "The format version {0} is not supported. Write the DSL in format version {1} (with the schema level). Generating the default DSL again gives version {1}.")),
            Map.entry("dsl.yaml.encoding", new Text("本文を UTF-8 として読めません。", "The DSL cannot be read as UTF-8.")),
            Map.entry(
                    "dsl.yaml.malformed",
                    new Text(
                            "YAML として読めません（字下げ・引用符・文書の区切りを確かめてください）。",
                            "The DSL cannot be read as YAML (check the indentation, quotes and document separators).")),
            Map.entry(
                    "dsl.yaml.keyNotScalar",
                    new Text(
                            "対応表のキーには、文字や数などの単独の値を使ってください。",
                            "Use a single value such as a string or a number as a mapping key.")),
            Map.entry("dsl.syntax.required", new Text("必須の項目「{0}」がありません。", "The required item \"{0}\" is missing.")),
            Map.entry(
                    "dsl.syntax.unknownProperty",
                    new Text("書式に無い項目「{0}」があります。", "The item \"{0}\" is not part of the format.")),
            Map.entry(
                    "dsl.syntax.type",
                    new Text("値「{1}」の型が違います（求める型: {0}）。", "The value \"{1}\" has the wrong type (expected: {0}).")),
            Map.entry(
                    "dsl.syntax.enum",
                    new Text("値「{0}」は使えません（使える値: {1}）。", "The value \"{0}\" is not allowed (allowed values: {1}).")),
            Map.entry(
                    "dsl.syntax.minimum",
                    new Text("値「{1}」が下限（{0}）より小さいです。", "The value \"{1}\" is less than the minimum ({0}).")),
            Map.entry(
                    "dsl.syntax.maximum",
                    new Text("値「{1}」が上限（{0}）より大きいです。", "The value \"{1}\" is greater than the maximum ({0}).")),
            Map.entry("dsl.syntax.minLength", new Text("{0} 文字以上にしてください。", "Use at least {0} characters.")),
            Map.entry("dsl.syntax.minItems", new Text("{0} 件以上にしてください。", "Use at least {0} items.")),
            Map.entry(
                    "dsl.syntax.invalid",
                    new Text("書式の決まり（{0}）に合っていません。", "The DSL does not meet the format rule ({0}).")),
            Map.entry(
                    "dsl.semantic.menu.unknownTable",
                    new Text(
                            "メニューが DSL に無いテーブル「{0}」を指しています。",
                            "The menu refers to the table \"{0}\", which is not in the DSL.")),
            Map.entry(
                    "dsl.semantic.menu.empty",
                    new Text("メニューの項目に、テーブルも子の項目もありません。", "The menu item has neither a table nor child items.")),
            Map.entry(
                    "dsl.semantic.menu.depth",
                    new Text("メニューの深さが上限（{0} 段）を超えています。", "The menu depth exceeds the limit ({0} levels).")),
            Map.entry(
                    "dsl.semantic.schema.count",
                    new Text(
                            "スキーマはちょうど1つにしてください（書かれたスキーマの数: {0}）。",
                            "Write exactly one schema (number of schemas written: {0}).")),
            Map.entry(
                    "dsl.semantic.reference.unknownTable",
                    new Text("参照の先のテーブル「{0}」が DSL にありません。", "The referenced table \"{0}\" is not in the DSL.")),
            Map.entry(
                    "dsl.semantic.reference.unknownColumn",
                    new Text("テーブル「{0}」にカラム「{1}」がありません。", "The table \"{0}\" has no column \"{1}\".")),
            Map.entry(
                    "dsl.semantic.list.duplicateOrder",
                    new Text("一覧の並び順 {0} がテーブルの中で重なっています。", "The list order {0} is used more than once in the table.")),
            Map.entry(
                    "dsl.semantic.options.mismatch",
                    new Text(
                            "フォーム部品「{0}」と選択肢の出どころ「{1}」が合いません。",
                            "The form part \"{0}\" does not match the option source \"{1}\".")),
            Map.entry(
                    "dsl.semantic.options.duplicateValue",
                    new Text("選択肢の値「{0}」が重なっています。", "The option value \"{0}\" is duplicated.")),
            Map.entry(
                    "dsl.semantic.validation.minGreaterThanMax",
                    new Text("min（{0}）が max（{1}）より大きいです。", "min ({0}) is greater than max ({1}).")),
            Map.entry(
                    "dsl.semantic.validation.minLengthGreaterThanMaxLength",
                    new Text(
                            "minLength（{0}）が maxLength（{1}）より大きいです。",
                            "minLength ({0}) is greater than maxLength ({1}).")),
            Map.entry(
                    "dsl.semantic.validation.invalidPattern",
                    new Text("pattern が正規表現として正しくありません。", "The pattern is not a valid regular expression.")),
            Map.entry(
                    "dsl.semantic.validation.patternTooLong",
                    new Text(
                            "pattern が長さの上限（{0} 文字）を超えています。",
                            "The pattern exceeds the length limit ({0} characters).")));

    private static final Text VERSION_ONE = new Text(
            "書式の版 1 は使えません。書式の版 2（スキーマの階層あり）で書いてください。既定の DSL を生成し直すと版 2 で得られます。",
            "Format version 1 can no longer be used. Write the DSL in format version 2 (with the schema level). Generating the default DSL again gives version 2.");
    private static final Text UNKNOWN = new Text("DSL に誤りがあります。", "The DSL contains an error.");

    private DslMessages() {}

    /** 鍵の一覧（テストで抜けを止める）。 */
    public static java.util.Set<String> keys() {
        return TEXTS.keySet();
    }

    /** 文言を組み立てる。 */
    public static String message(DslError error, DisplayLanguage language) {
        List<String> args = error.args();
        if ("dsl.version.unsupported".equals(error.key()) && !args.isEmpty() && "1".equals(args.getFirst())) {
            return pick(VERSION_ONE, language);
        }
        Text text = TEXTS.get(error.key());
        if (text == null) {
            return pick(UNKNOWN, language);
        }
        String template = pick(text, language);
        if ("dsl.limit.line".equals(error.key())) {
            args = List.of(error.line() == null ? "" : error.line().toString(), args.isEmpty() ? "" : args.getFirst());
        }
        for (int i = 0; i < args.size(); i++) {
            template = template.replace("{" + i + "}", args.get(i));
        }
        return template;
    }

    private static String pick(Text text, DisplayLanguage language) {
        return language == DisplayLanguage.EN ? text.en() : text.ja();
    }
}
