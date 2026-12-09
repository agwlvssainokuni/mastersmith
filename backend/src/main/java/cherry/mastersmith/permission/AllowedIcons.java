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
package cherry.mastersmith.permission;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 業務のメニューで使ってよいアイコンの名前（ROLE-083）。起動時に1回読み、誤りがあれば起動を止める。 */
@Component
public class AllowedIcons {

    private static final Logger log = LoggerFactory.getLogger(AllowedIcons.class);
    static final String LOCATION = "navigation/allowed-icons.txt";
    public static final String DEFAULT = "list";

    private final Set<String> names;

    public AllowedIcons() {
        this(LOCATION);
    }

    AllowedIcons(String location) {
        this.names = load(location);
    }

    static Set<String> load(String location) {
        Set<String> names = new LinkedHashSet<>();
        ClassPathResource resource = new ClassPathResource(location);
        if (!resource.exists()) {
            throw fail("MISSING");
        }
        try (InputStream in = resource.getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String name = line.strip();
                if (name.isEmpty() || name.startsWith("#")) {
                    continue;
                }
                if (!names.add(name)) {
                    throw fail("DUPLICATE");
                }
            }
        } catch (IOException e) {
            throw fail("UNREADABLE");
        }
        if (names.isEmpty()) {
            throw fail("EMPTY");
        }
        if (!names.contains(DEFAULT)) {
            throw fail("DEFAULT_MISSING");
        }
        return names;
    }

    private static IllegalStateException fail(String reason) {
        log.atError()
                .setMessage("業務のメニューのアイコンの一覧を読めません")
                .addKeyValue("reason", reason)
                .log();
        return new IllegalStateException("invalid allowed icon list: " + reason);
    }

    /** 応答の icon（一覧に無ければ list）。 */
    public String resolve(String icon) {
        return icon != null && names.contains(icon) ? icon : DEFAULT;
    }
}
