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

package cherry.mastersmith.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

/** 組み込みの H2（メモリ）と実際の HTTP の待ち受けで動かす結合テストの印。 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.datasource.url=jdbc:h2:mem:it-${random.uuid};DB_CLOSE_DELAY=-1",
            // 同じ JVM で複数の文脈を動かすため、接続プールの JMX の登録を切る
            "spring.datasource.hikari.register-mbeans=false",
            "mastersmith.auth.signing-key=" + WebIntegrationTest.SIGNING_KEY,
            "mastersmith.auth.password-bcrypt-cost=4",
        })
@Import(TestClockConfig.class)
public @interface WebIntegrationTest {

    /** テストの署名鍵（32 バイトの値を Base64 にしたもの）。 */
    String SIGNING_KEY = "dGVzdC1zaWduaW5nLWtleS1mb3ItbWFzdGVyc21pdGgtMzI=";
}
