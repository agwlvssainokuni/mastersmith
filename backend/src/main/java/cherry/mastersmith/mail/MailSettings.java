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

import cherry.mastersmith.user.EmailAddresses;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.springframework.boot.mail.autoconfigure.MailProperties;

/**
 * メールの送信の設定の状態（USR-027）。起動のときに1回だけ判定する。
 */
public final class MailSettings {

    /** 設定の状態。 */
    public enum State {
        NOT_CONFIGURED,
        INVALID,
        CONFIGURED
    }

    /** 暗号化の方式。 */
    public enum Encryption {
        NONE,
        STARTTLS,
        SMTPS
    }

    static final String DEFAULT_FROM_NAME = "MasterSmith";
    static final int DEFAULT_TIMEOUT_MILLIS = 3000;
    static final List<String> TIMEOUT_KEYS = List.of("connectiontimeout", "timeout", "writetimeout");

    private final State state;
    private final Encryption encryption;
    private final List<String> invalidSettings;
    private final String host;
    private final Integer port;
    private final String username;
    private final String password;
    private final String from;
    private final String fromName;
    private final Properties javaMailProperties;

    private MailSettings(
            State state,
            Encryption encryption,
            List<String> invalidSettings,
            String host,
            Integer port,
            String username,
            String password,
            String from,
            String fromName,
            Properties javaMailProperties) {
        this.state = state;
        this.encryption = encryption;
        this.invalidSettings = List.copyOf(invalidSettings);
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
        this.from = from;
        this.fromName = fromName;
        this.javaMailProperties = javaMailProperties;
    }

    /** 設定を判定する。 */
    public static MailSettings evaluate(MailProperties mail, AppMailProperties app) {
        String host = mail.getHost();
        String from = app.from();
        boolean hostAbsent = host == null || host.isEmpty();
        boolean fromAbsent = from == null || from.isEmpty();
        Map<String, String> props = mail.getProperties();
        Encryption encryption = encryption(mail, props);
        if (hostAbsent && fromAbsent) {
            return new MailSettings(
                    State.NOT_CONFIGURED, encryption, List.of(), null, null, null, null, null, null, new Properties());
        }
        Set<String> invalid = new LinkedHashSet<>();
        if (host == null || host.isBlank()) {
            invalid.add("spring.mail.host");
        }
        if (from == null
                || from.indexOf('\r') >= 0
                || from.indexOf('\n') >= 0
                || !from.equals(EmailAddresses.normalize(from))
                || !EmailAddresses.isValidNormalized(from)) {
            invalid.add("mastersmith.mail.from");
        }
        String fromName = app.fromName();
        if (fromName != null && (fromName.indexOf('\r') >= 0 || fromName.indexOf('\n') >= 0)) {
            invalid.add("mastersmith.mail.from-name");
        }
        boolean hasUser = mail.getUsername() != null && !mail.getUsername().isEmpty();
        boolean hasPassword = mail.getPassword() != null && !mail.getPassword().isEmpty();
        if (hasUser && !hasPassword) {
            invalid.add("spring.mail.password");
        } else if (!hasUser && hasPassword) {
            invalid.add("spring.mail.username");
        }
        Integer port = mail.getPort();
        if (port != null && (port < 1 || port > 65535)) {
            invalid.add("spring.mail.port");
        }
        String protocol = mail.getProtocol();
        if (!"smtp".equals(protocol) && !"smtps".equals(protocol)) {
            invalid.add("spring.mail.protocol");
        }
        String scheme = encryption == Encryption.SMTPS ? "smtps" : "smtp";
        for (String key : TIMEOUT_KEYS) {
            String name = "mail." + scheme + "." + key;
            String value = props.get(name);
            if (value != null && !isPositiveInt(value)) {
                invalid.add("spring.mail.properties." + name);
            }
        }
        if (hasUser && hasPassword && encryption == Encryption.NONE) {
            invalid.add("spring.mail.username");
        }
        if (!invalid.isEmpty()) {
            return new MailSettings(
                    State.INVALID,
                    encryption,
                    new ArrayList<>(invalid),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    new Properties());
        }
        Properties javaMail = new Properties();
        props.forEach(javaMail::setProperty);
        for (String key : TIMEOUT_KEYS) {
            javaMail.putIfAbsent("mail." + scheme + "." + key, Integer.toString(DEFAULT_TIMEOUT_MILLIS));
        }
        javaMail.setProperty("mail.debug", "false");
        if (encryption != Encryption.NONE) {
            javaMail.setProperty("mail." + scheme + ".ssl.checkserveridentity", "true");
            javaMail.setProperty("mail." + scheme + ".ssl.protocols", "TLSv1.3 TLSv1.2");
        }
        if (encryption == Encryption.SMTPS) {
            javaMail.setProperty("mail.smtps.ssl.enable", "true");
        }
        String effectiveName = fromName == null || fromName.isEmpty() ? DEFAULT_FROM_NAME : fromName;
        return new MailSettings(
                State.CONFIGURED,
                encryption,
                List.of(),
                host,
                port,
                hasUser ? mail.getUsername() : null,
                hasPassword ? mail.getPassword() : null,
                from,
                effectiveName,
                javaMail);
    }

    private static Encryption encryption(MailProperties mail, Map<String, String> props) {
        String protocol = mail.getProtocol();
        String scheme = "smtps".equals(protocol) ? "smtps" : "smtp";
        if ("smtps".equals(protocol)
                || mail.getSsl().isEnabled()
                || "true".equalsIgnoreCase(props.get("mail." + scheme + ".ssl.enable"))) {
            return Encryption.SMTPS;
        }
        if ("true".equalsIgnoreCase(props.get("mail.smtp.starttls.enable"))
                && "true".equalsIgnoreCase(props.get("mail.smtp.starttls.required"))) {
            return Encryption.STARTTLS;
        }
        return Encryption.NONE;
    }

    private static boolean isPositiveInt(String value) {
        try {
            return Integer.parseInt(value.strip()) >= 1;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public State state() {
        return state;
    }

    public Encryption encryption() {
        return encryption;
    }

    public List<String> invalidSettings() {
        return invalidSettings;
    }

    String host() {
        return host;
    }

    Integer port() {
        return port;
    }

    String username() {
        return username;
    }

    String password() {
        return password;
    }

    String from() {
        return from;
    }

    String fromName() {
        return fromName;
    }

    Properties javaMailProperties() {
        Properties copy = new Properties();
        copy.putAll(javaMailProperties);
        return copy;
    }

    @Override
    public String toString() {
        return "MailSettings[state=" + state + ", encryption=" + encryption + "]";
    }
}
