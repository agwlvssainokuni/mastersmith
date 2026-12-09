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
package cherry.mastersmith.observability;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.ApiTestBase;
import cherry.mastersmith.support.AuthHttp;
import cherry.mastersmith.support.TestUsers;
import cherry.mastersmith.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

/** TRACE のときだけメソッドの呼び出しを出し、秘密を出さない（PLT-064）。 */
@WebIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "logging.level.cherry.mastersmith.auth=TRACE")
class TraceLoggingIT extends ApiTestBase {

    @Test
    void tracesWithoutSecrets(CapturedOutput output) {
        String email = TestUsers.uniqueEmail("trace");
        users.create(email, false);
        AuthHttp.loginOk(http, email, TestUsers.PASSWORD);
        assertThat(output.getOut()).contains("ENTER LoginService#").contains("EXIT  LoginService#");
        assertThat(output.getOut()).doesNotContain(TestUsers.PASSWORD).doesNotContain(email);
    }
}
