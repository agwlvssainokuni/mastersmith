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
package cherry.mastersmith.targetdb;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** コンテナを使うテストの見分け（PLT-090・PLT-096）。 */
class ContainerRuntimeConditionTest {

    @Test
    void detectsClassesThatUseContainers() throws Exception {
        assertThat(ContainerRuntimeCondition.usesContainers(SchemaSnapshotReaderIT.class))
                .isTrue();
        assertThat(ContainerRuntimeCondition.usesContainers(
                        Class.forName("cherry.mastersmith.internaldb.InternalDbPostgresIT")))
                .isTrue();
        assertThat(ContainerRuntimeCondition.usesContainers(Class.forName("cherry.mastersmith.audit.AuditRecorderIT")))
                .isFalse();
        assertThat(ContainerRuntimeCondition.usesContainers(String.class)).isFalse();
    }

    @Test
    void findsBytePattern() {
        byte[] data = "abc/def".getBytes(StandardCharsets.UTF_8);
        assertThat(ContainerRuntimeCondition.indexOf(data, "c/d".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(2);
        assertThat(ContainerRuntimeCondition.indexOf(data, "x".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(-1);
    }
}
