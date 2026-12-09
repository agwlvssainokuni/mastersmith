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

package cherry.mastersmith.internaldb;

import org.springframework.boot.SpringBootExceptionReporter;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * 内部DB の起動の失敗は記録済みのため、Spring Boot の既定の「Application run failed」の ERROR を重ねて出さない（PLT-031 の「ERROR を1件だけ」）。
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InternalDbStartupFailureReporter implements SpringBootExceptionReporter {

    public InternalDbStartupFailureReporter(ConfigurableApplicationContext context) {
        // 文脈は使わない（Spring Boot の決まりの形の構築子）
    }

    @Override
    public boolean reportException(Throwable failure) {
        int depth = 0;
        for (Throwable t = failure; t != null && depth < 32; t = t.getCause(), depth++) {
            if (t instanceof InternalDbStartupException) {
                return true;
            }
        }
        return false;
    }
}
