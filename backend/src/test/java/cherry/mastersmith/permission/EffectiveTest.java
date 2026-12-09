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
package cherry.mastersmith.permission;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EffectiveTest {

    static final Target S = Target.schema("S");
    static final Target T = Target.table("S", "T");
    static final Target C = Target.column("S", "T", "C");

    private static Effective eff(Map<Target, Setting> settings, Target target) {
        return Effective.of(settings, target);
    }

    @Test
    void inheritanceTable() {
        Map<Target, Setting> none = Map.of();
        assertThat(eff(none, C)).isEqualTo(new Effective("NONE", false, false, "DEFAULT"));

        assertThat(eff(Map.of(S, new Setting("READ", true, null)), T))
                .isEqualTo(new Effective("READ", true, false, "SCHEMA"));

        assertThat(eff(Map.of(S, new Setting("READ", null, null), T, new Setting("FULL", null, null)), C))
                .isEqualTo(new Effective("FULL", false, false, "TABLE"));

        assertThat(eff(Map.of(S, new Setting("FULL", null, null), C, new Setting("NONE", null, null)), C))
                .isEqualTo(new Effective("NONE", false, false, "EXPLICIT"));

        assertThat(eff(Map.of(S, new Setting("FULL", null, true), T, new Setting(null, null, false)), T))
                .isEqualTo(new Effective("FULL", false, false, "SCHEMA"));

        assertThat(eff(Map.of(T, new Setting("READ", null, null)), S))
                .isEqualTo(new Effective("NONE", false, false, "DEFAULT"));

        Map<Target, Setting> m = new HashMap<>();
        m.put(S, new Setting("NONE", null, null));
        m.put(T, new Setting("READ", null, null));
        assertThat(eff(m, C)).isEqualTo(new Effective("READ", false, false, "TABLE"));
    }
}
