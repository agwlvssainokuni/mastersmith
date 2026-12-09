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

package cherry.mastersmith.mail;

import cherry.mustache.Mustache;
import cherry.mustache.Template;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * メールのテンプレート（USR-028）。起動のときにすべて読み込んで準備し、誤りがあれば起動を止める。
 */
public final class MailTemplates {

    /** テンプレートの一覧（規範）。templateId → 差し込む値の名前。 */
    public static final Map<String, Set<String>> CATALOG =
            Map.of("invitation", Set.of("registrationUrl", "validityHours"));

    static final List<String> LANGUAGES = List.of("ja", "en");
    static final String LOCATION = "classpath:mail/templates/";
    private static final Pattern NAME = Pattern.compile("([a-z][a-z0-9-]*)_(ja|en)\\.html");

    private final Map<String, Template> templates;

    private MailTemplates(Map<String, Template> templates) {
        this.templates = templates;
    }

    /** 置き場からすべて読み込む。 */
    public static MailTemplates load() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(LOCATION + "*.html");
            Map<String, String> sources = new HashMap<>();
            for (Resource resource : resources) {
                String filename = resource.getFilename();
                Matcher m = filename == null ? null : NAME.matcher(filename);
                if (m == null || !m.matches()) {
                    throw new IllegalStateException("mail template file name is invalid: " + filename);
                }
                if (!CATALOG.containsKey(m.group(1))) {
                    throw new IllegalStateException("mail template is not in the catalog: " + filename);
                }
                try (InputStream in = resource.getInputStream()) {
                    sources.put(filename, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            return of(sources);
        } catch (IOException e) {
            throw new IllegalStateException("failed to load mail templates");
        }
    }

    /** ファイル名 → 中身から作る（テスト用にも使う）。 */
    static MailTemplates of(Map<String, String> sources) {
        Map<String, Template> compiled = new LinkedHashMap<>();
        for (String id : new TreeSet<>(CATALOG.keySet())) {
            for (String language : LANGUAGES) {
                String filename = id + "_" + language + ".html";
                String source = sources.get(filename);
                if (source == null) {
                    throw new IllegalStateException("mail template is missing: " + filename);
                }
                try {
                    compiled.put(key(id, language), Mustache.compile(source));
                } catch (RuntimeException e) {
                    throw new IllegalStateException("mail template has a syntax error: " + filename);
                }
            }
        }
        return new MailTemplates(compiled);
    }

    private static String key(String id, String language) {
        return id + "_" + language;
    }

    /** 準備したテンプレートの名前。 */
    public List<String> names() {
        return List.copyOf(templates.keySet());
    }

    /** 描く。 */
    public String render(String templateId, String language, Map<String, String> values) {
        Template template = templates.get(key(templateId, language));
        if (template == null) {
            throw new IllegalArgumentException("unknown template");
        }
        return template.render(values);
    }
}
