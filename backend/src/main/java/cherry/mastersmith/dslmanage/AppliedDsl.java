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
package cherry.mastersmith.dslmanage;

import cherry.mastersmith.dsl.model.DslModel;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * 適用中のモデル（DSL-061・DSL-062）。切り替えは読み手から見て一度に起きる。読み手は取り出したモデルを使い続ける。
 */
@Component
public class AppliedDsl {

    /** 適用中の状態。revisionId は適用の版の識別（中身が同じでも適用し直すと変わる。ROLE-095）。 */
    public record State(DslModel model, String hash, boolean unreadable, int prunedMenuItems, String revisionId) {}

    private final AtomicReference<State> state = new AtomicReference<>(new State(null, null, false, 0, null));

    /** 今の状態。 */
    public State state() {
        return state.get();
    }

    /** 適用中のモデル（無ければ空）。 */
    public Optional<DslModel> model() {
        return Optional.ofNullable(state.get().model());
    }

    void replace(State next) {
        state.set(next);
    }
}
