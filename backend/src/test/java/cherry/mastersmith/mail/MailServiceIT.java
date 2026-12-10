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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.StaticApplicationContext;

@ExtendWith(OutputCaptureExtension.class)
class MailServiceIT {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP);

    private static MailService service(String host, int port, String connectTimeout) {
        MailProperties props = new MailProperties();
        props.setHost(host);
        props.setPort(port);
        if (connectTimeout != null) {
            props.getProperties().put("mail.smtp.connectiontimeout", connectTimeout);
            props.getProperties().put("mail.smtp.timeout", connectTimeout);
        }
        MailSettings settings = MailSettings.evaluate(props, new AppMailProperties("noreply@example.com", null));
        ObjectProvider<io.micrometer.core.instrument.MeterRegistry> none =
                new StaticApplicationContext().getBeanProvider(io.micrometer.core.instrument.MeterRegistry.class);
        return new MailService(settings, MailTemplates.load(), none);
    }

    private static Map<String, String> values() {
        return Map.of("registrationUrl", "https://app.example.com/register#token=abc", "validityHours", "24");
    }

    @Test
    void sendsHtmlMail() throws Exception {
        MailService service = service("127.0.0.1", ServerSetupTest.SMTP.getPort(), null);
        MailResult result = service.send("invitation", "en", "new@example.com", values());
        assertThat(result.sent()).isTrue();
        MimeMessage[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getSubject()).isEqualTo("Invitation to MasterSmith");
        assertThat(received[0].getContentType()).startsWith("text/html");
        assertThat(received[0].getFrom()[0].toString()).contains("MasterSmith").contains("noreply@example.com");
    }

    @Test
    void rejectsLineBreaksWithoutConnecting() throws IOException {
        // 待ち受けるだけで受け付けない口を SMTP の宛先にし、送る前の確かめで返す（接続しない）ことを見る
        try (ServerSocket server = new ServerSocket(0)) {
            MailService service = service("127.0.0.1", server.getLocalPort(), "500");
            assertThat(service.send("invitation", "ja", "a@example.com\r\nBcc: x@example.com", values())
                            .failureKind())
                    .isEqualTo(MailFailureKind.INVALID_INPUT);
            assertThat(service.send("invitation", "fr", "a@example.com", values())
                            .failureKind())
                    .isEqualTo(MailFailureKind.INVALID_INPUT);
            assertThat(service.send("unknown", "ja", "a@example.com", values()).failureKind())
                    .isEqualTo(MailFailureKind.TEMPLATE_ERROR);
            assertThat(service.send("invitation", "ja", "a@example.com", Map.of("registrationUrl", "x"))
                            .failureKind())
                    .isEqualTo(MailFailureKind.INVALID_INPUT);
            // 接続が来ていれば accept が返る。来ていないので時間切れになる
            server.setSoTimeout(300);
            assertThatThrownBy(server::accept).isInstanceOf(SocketTimeoutException.class);
        }
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    @Test
    void connectionRefusedIsConnectionFailed(CapturedOutput output) throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        MailResult result =
                service("127.0.0.1", port, null).send("invitation", "ja", "secret-to@example.com", values());
        assertThat(result.failureKind()).isEqualTo(MailFailureKind.CONNECTION_FAILED);
        assertThat(output.getAll()).contains("CONNECTION_FAILED").doesNotContain("secret-to@example.com");
    }

    @Test
    void silentServerIsTimeout() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            Thread acceptor = new Thread(() -> {
                try (Socket socket = server.accept()) {
                    // 接続を受けたまま何も返さない
                    socket.setSoTimeout(5000);
                    Thread.sleep(5000);
                } catch (Exception e) {
                    // テストの終わりで閉じる
                }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            MailResult result = service("127.0.0.1", server.getLocalPort(), "500")
                    .send("invitation", "ja", "a@example.com", values());
            assertThat(result.failureKind()).isEqualTo(MailFailureKind.TIMEOUT);
        }
    }

    @Test
    void notConfiguredDoesNotSend() {
        MailSettings settings = MailSettings.evaluate(new MailProperties(), new AppMailProperties(null, null));
        MailService service = new MailService(
                settings,
                MailTemplates.load(),
                new StaticApplicationContext().getBeanProvider(io.micrometer.core.instrument.MeterRegistry.class));
        assertThat(service.send("invitation", "ja", "a@example.com", values()).failureKind())
                .isEqualTo(MailFailureKind.NOT_CONFIGURED);
    }
}
