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
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.web.util.HtmlUtils;

/**
 * メールを1通送る（USR-029・USR-030）。送信は1回だけで、失敗しても例外にせず結果を返す。分類できない例外だけを外へ出す。
 */
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final Pattern TITLE =
            Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_LANG =
            Pattern.compile("<html\\s+[^>]*lang=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Set<String> LANGUAGES = Set.of("ja", "en");
    static final String METRIC = "mastersmith.mail.send";

    private final MailSettings settings;
    private final MailTemplates templates;
    private final JavaMailSenderImpl sender;
    private final Timer timer;

    public MailService(MailSettings settings, MailTemplates templates, ObjectProvider<MeterRegistry> registry) {
        this.settings = settings;
        this.templates = templates;
        this.sender = settings.state() == MailSettings.State.CONFIGURED ? createSender(settings) : null;
        MeterRegistry r = registry.getIfAvailable();
        this.timer = r == null
                ? null
                : Timer.builder(METRIC)
                        .serviceLevelObjectives(
                                Duration.ofMillis(100),
                                Duration.ofMillis(250),
                                Duration.ofMillis(500),
                                Duration.ofMillis(1000),
                                Duration.ofMillis(2000),
                                Duration.ofMillis(5000),
                                Duration.ofMillis(10000))
                        .register(r);
    }

    private static JavaMailSenderImpl createSender(MailSettings settings) {
        JavaMailSenderImpl impl = new JavaMailSenderImpl();
        impl.setHost(settings.host());
        if (settings.port() != null) {
            impl.setPort(settings.port());
        }
        impl.setUsername(settings.username());
        impl.setPassword(settings.password());
        impl.setProtocol(settings.encryption() == MailSettings.Encryption.SMTPS ? "smtps" : "smtp");
        impl.setDefaultEncoding("UTF-8");
        impl.setJavaMailProperties(settings.javaMailProperties());
        return impl;
    }

    public MailSettings settings() {
        return settings;
    }

    /** 送る。 */
    public MailResult send(String templateId, String language, String to, Map<String, String> values) {
        long start = System.nanoTime();
        String logTemplate = MailTemplates.CATALOG.containsKey(templateId) ? templateId : "unknown";
        String logLanguage = LANGUAGES.contains(language) ? language : "unknown";
        try {
            MailResult result = doSend(templateId, language, to, values);
            if (result.sent()) {
                log.atInfo()
                        .setMessage("メールを送りました")
                        .addKeyValue("templateId", logTemplate)
                        .addKeyValue("language", logLanguage)
                        .log();
            } else {
                warn(logTemplate, logLanguage, result.failureKind(), null);
            }
            return result;
        } catch (MailException e) {
            MailFailureKind kind = classify(e);
            if (kind == null) {
                throw e;
            }
            warn(logTemplate, logLanguage, kind, e);
            return MailResult.failure(kind);
        } finally {
            if (timer != null) {
                timer.record(Duration.ofNanos(System.nanoTime() - start));
            }
        }
    }

    private MailResult doSend(String templateId, String language, String to, Map<String, String> values) {
        if (settings.state() != MailSettings.State.CONFIGURED) {
            return MailResult.failure(MailFailureKind.NOT_CONFIGURED);
        }
        if (!LANGUAGES.contains(language)) {
            return MailResult.failure(MailFailureKind.INVALID_INPUT);
        }
        Set<String> names = MailTemplates.CATALOG.get(templateId);
        if (names == null) {
            return MailResult.failure(MailFailureKind.TEMPLATE_ERROR);
        }
        if (to == null
                || hasLineBreak(to)
                || values == null
                || values.values().stream().anyMatch(v -> v != null && hasLineBreak(v))) {
            return MailResult.failure(MailFailureKind.INVALID_INPUT);
        }
        if (!to.equals(EmailAddresses.normalize(to)) || !EmailAddresses.isValidNormalized(to)) {
            return MailResult.failure(MailFailureKind.INVALID_INPUT);
        }
        if (!values.keySet().equals(names) || values.values().stream().anyMatch(v -> v == null || v.isBlank())) {
            return MailResult.failure(MailFailureKind.INVALID_INPUT);
        }
        String html;
        try {
            html = templates.render(templateId, language, values);
        } catch (RuntimeException e) {
            return MailResult.failure(MailFailureKind.TEMPLATE_ERROR);
        }
        Matcher lang = HTML_LANG.matcher(html);
        String subject = subject(html);
        if (!lang.find() || !language.equals(lang.group(1)) || subject.isEmpty()) {
            return MailResult.failure(MailFailureKind.TEMPLATE_ERROR);
        }
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(settings.from(), settings.fromName());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
        } catch (MessagingException | java.io.UnsupportedEncodingException e) {
            return MailResult.failure(MailFailureKind.INVALID_INPUT);
        }
        sender.send(message);
        return MailResult.success();
    }

    /** 描いた本文の最初の {@code <title>} から件名を作る。 */
    static String subject(String html) {
        Matcher m = TITLE.matcher(html);
        if (!m.find()) {
            return "";
        }
        return HtmlUtils.htmlUnescape(m.group(1)).replaceAll("\\s+", " ").strip();
    }

    private static boolean hasLineBreak(String value) {
        return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0;
    }

    /** 例外の原因の連なりの型だけで分類する。当たらなければ null。 */
    static MailFailureKind classify(Throwable failure) {
        boolean mail = false;
        boolean rejected = false;
        for (Throwable t = failure; t != null; t = nextCause(t)) {
            if (t instanceof SocketTimeoutException || t instanceof InterruptedIOException) {
                return MailFailureKind.TIMEOUT;
            }
            if (t instanceof MailAuthenticationException
                    || t instanceof AuthenticationFailedException
                    || t instanceof SendFailedException) {
                rejected = true;
            }
            if (t instanceof MailException || t instanceof MessagingException) {
                mail = true;
            }
        }
        if (rejected) {
            return MailFailureKind.REJECTED;
        }
        return mail ? MailFailureKind.CONNECTION_FAILED : null;
    }

    private static Throwable nextCause(Throwable t) {
        if (t instanceof org.springframework.mail.MailSendException send && send.getFailedMessages() != null) {
            for (Exception e : send.getFailedMessages().values()) {
                if (e != t) {
                    return e;
                }
            }
        }
        if (t instanceof MessagingException m && m.getNextException() != null && m.getNextException() != t) {
            return m.getNextException();
        }
        Throwable cause = t.getCause();
        return cause == t ? null : cause;
    }

    private static void warn(String templateId, String language, MailFailureKind kind, Throwable e) {
        var event = log.atWarn()
                .setMessage("メールを送れませんでした")
                .addKeyValue("templateId", templateId)
                .addKeyValue("language", language)
                .addKeyValue("failureKind", kind.name());
        if (e != null) {
            event.addKeyValue("exceptionType", e.getClass().getName());
        }
        event.log();
    }
}
