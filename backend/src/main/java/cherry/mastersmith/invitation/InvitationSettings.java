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
package cherry.mastersmith.invitation;

import cherry.mastersmith.config.WebProperties;
import cherry.mastersmith.mail.MailSettings;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 検証済みの招待の設定と、招待を使える設定かの判定（USR-016・USR-020）。起動のときに1回だけ判定する。
 */
public final class InvitationSettings {

    private static final Logger log = LoggerFactory.getLogger(InvitationSettings.class);

    public static final String BASE_URL_NOT_CONFIGURED = "BASE_URL_NOT_CONFIGURED";
    public static final String SMTP_NOT_CONFIGURED = "SMTP_NOT_CONFIGURED";

    private final Duration validity;
    private final Duration retention;
    private final String baseUrl;
    private final List<String> unavailableReasons;

    public InvitationSettings(InvitationProperties properties, WebProperties web, MailSettings mail) {
        this.validity = properties.validity() == null ? Duration.ofHours(24) : properties.validity();
        if (validity.compareTo(Duration.ofHours(1)) < 0
                || validity.toSeconds() % 3600 != 0
                || validity.toNanosPart() != 0) {
            throw new IllegalStateException(
                    "MASTERSMITH_INVITATION_VALIDITY must be at least 1 hour and a whole number of hours");
        }
        this.retention = properties.retention() == null ? Duration.ofDays(90) : properties.retention();
        if (retention.compareTo(Duration.ofDays(1)) < 0
                || retention.toSeconds() % 86400 != 0
                || retention.toNanosPart() != 0) {
            throw new IllegalStateException(
                    "MASTERSMITH_INVITATION_RETENTION must be at least 1 day and a whole number of days");
        }
        this.baseUrl = usableBaseUrl(web.baseUrl());
        List<String> reasons = new ArrayList<>();
        if (baseUrl == null) {
            reasons.add(BASE_URL_NOT_CONFIGURED);
        }
        if (mail.state() != MailSettings.State.CONFIGURED) {
            reasons.add(SMTP_NOT_CONFIGURED);
        }
        this.unavailableReasons = List.copyOf(reasons);
        log.atInfo()
                .setMessage("招待を使える設定かを判定しました")
                .addKeyValue("enabled", unavailableReasons.isEmpty())
                .addKeyValue("unavailableReasons", String.join(",", unavailableReasons))
                .log();
    }

    /** ベース URL の「使える値」（USR-016）。使えなければ null。 */
    static String usableBaseUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        boolean ok;
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            ok = !trimmed.contains("?")
                    && !trimmed.contains("#")
                    && scheme != null
                    && (scheme.toLowerCase(Locale.ROOT).equals("http")
                            || scheme.toLowerCase(Locale.ROOT).equals("https"))
                    && uri.getHost() != null
                    && uri.getRawUserInfo() == null;
        } catch (URISyntaxException e) {
            ok = false;
        }
        if (!ok) {
            log.atWarn()
                    .setMessage("ベース URL が使える値でないため、招待を使いません")
                    .addKeyValue("setting", "mastersmith.web.base-url")
                    .log();
            return null;
        }
        int end = trimmed.length();
        while (end > 0 && trimmed.charAt(end - 1) == '/') {
            end--;
        }
        return trimmed.substring(0, end);
    }

    public Duration validity() {
        return validity;
    }

    public Duration retention() {
        return retention;
    }

    /** 招待を使えるか。 */
    public boolean enabled() {
        return unavailableReasons.isEmpty();
    }

    public List<String> unavailableReasons() {
        return unavailableReasons;
    }

    /** 招待の URL（USR-018）。 */
    public String registrationUrl(String token) {
        return baseUrl + "/register#token=" + token;
    }
}
