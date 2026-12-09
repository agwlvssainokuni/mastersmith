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

package cherry.mastersmith.appearance;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** インスタンスの見た目（ブランドカラー・フォント。UI-070・UI-071）。許されない値は既定にして WARN を出す。 */
@Configuration(proxyBeanMethods = false)
public class AppearanceConfig {

    private static final Logger log = LoggerFactory.getLogger(AppearanceConfig.class);

    static final Set<String> BRAND_COLORS = Set.of("blue", "green", "purple", "orange");
    static final Set<String> FONT_FAMILIES = Set.of("sans", "serif");

    /** 点検した見た目。 */
    public record Appearance(String brandColor, String fontFamily) {}

    static String pick(String name, String value, Set<String> allowed, String fallback) {
        if (value == null || value.isEmpty()) {
            return fallback;
        }
        if (allowed.contains(value)) {
            return value;
        }
        log.atWarn()
                .setMessage("見た目の設定に許されない値があるため、既定を使います")
                .addKeyValue("setting", name)
                .addKeyValue("fallback", fallback)
                .log();
        return fallback;
    }

    @Bean
    public Appearance appearance(
            @Value("${mastersmith.appearance.brand-color:blue}") String brandColor,
            @Value("${mastersmith.appearance.font-family:sans}") String fontFamily) {
        return new Appearance(
                pick("mastersmith.appearance.brand-color", brandColor, BRAND_COLORS, "blue"),
                pick("mastersmith.appearance.font-family", fontFamily, FONT_FAMILIES, "sans"));
    }

    /** GET /api/appearance（認証を求めない）。 */
    @RestController
    static class AppearanceController {

        private final Appearance appearance;

        AppearanceController(Appearance appearance) {
            this.appearance = appearance;
        }

        @GetMapping("/api/appearance")
        Map<String, String> get() {
            Map<String, String> map = new LinkedHashMap<>();
            map.put("brandColor", appearance.brandColor());
            map.put("fontFamily", appearance.fontFamily());
            return map;
        }
    }
}
