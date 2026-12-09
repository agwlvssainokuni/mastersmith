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

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** メールの部品（USR-026〜031）。設定の状態とテンプレートを起動のときに1回だけ判定・準備する。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({MailProperties.class, AppMailProperties.class})
public class MailConfig {

    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

    @Bean
    public MailSettings mailSettings(MailProperties mail, AppMailProperties app) {
        MailSettings settings = MailSettings.evaluate(mail, app);
        if (settings.state() == MailSettings.State.INVALID) {
            log.atWarn()
                    .setMessage("メールの送信の設定に誤りがあるため、メールを送りません")
                    .addKeyValue("invalidSettings", String.join(",", settings.invalidSettings()))
                    .log();
        }
        log.atInfo()
                .setMessage("メールの送信の設定を判定しました")
                .addKeyValue("state", settings.state().name())
                .addKeyValue("encryption", settings.encryption().name())
                .log();
        return settings;
    }

    @Bean
    public MailTemplates mailTemplates() {
        MailTemplates templates = MailTemplates.load();
        log.atInfo()
                .setMessage("メールのテンプレートを準備しました")
                .addKeyValue("count", templates.names().size())
                .addKeyValue("templates", String.join(",", templates.names()))
                .log();
        return templates;
    }

    @Bean
    public MailService mailService(
            MailSettings settings, MailTemplates templates, ObjectProvider<MeterRegistry> registry) {
        return new MailService(settings, templates, registry);
    }
}
