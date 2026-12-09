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

import cherry.mastersmith.dsl.DslError;
import cherry.mastersmith.dsl.DslLoadResult;
import cherry.mastersmith.dsl.DslLoader;
import java.util.LinkedHashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * 起動時の読み込み（DSL-064）。要求を受け付け始める前に、適用中の版を起動時の読み方で読む。内部DB を読めなければ起動を止める。
 */
@Component
public class DslStartupLoader implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(DslStartupLoader.class);

    private final DslRepository repository;
    private final DslLoader loader;
    private final AppliedDsl applied;

    public DslStartupLoader(DslRepository repository, DslLoader loader, AppliedDsl applied) {
        this.repository = repository;
        this.loader = loader;
        this.applied = applied;
    }

    @Override
    public void afterSingletonsInstantiated() {
        reload();
    }

    /** 適用中の版を読み直す。 */
    public void reload() {
        var current = repository.findCurrent(true);
        if (current.isEmpty()) {
            applied.replace(new AppliedDsl.State(null, null, false, 0, null));
            return;
        }
        var revision = current.get();
        DslLoadResult result = loader.loadAtStartup(revision.yaml());
        String shortHash = revision.dslHash().substring(0, 12);
        if (!result.ok()) {
            Set<String> kinds = new LinkedHashSet<>();
            for (DslError e : result.errors()) {
                kinds.add(e.kind().name());
            }
            log.atError()
                    .setMessage("適用中の DSL を読めないため、適用中の DSL が無い状態で起動します")
                    .addKeyValue("dsl.hash", shortHash)
                    .addKeyValue("dsl.revisionId", revision.revisionId().toString())
                    .addKeyValue("dsl.errorKinds", String.join(",", kinds))
                    .log();
            applied.replace(new AppliedDsl.State(
                    null, revision.dslHash(), true, 0, revision.revisionId().toString()));
            return;
        }
        if (result.prunedMenuItems() > 0) {
            log.atWarn()
                    .setMessage("適用中の DSL のメニューの深すぎる枝を落として起動します")
                    .addKeyValue("dsl.hash", shortHash)
                    .addKeyValue("dsl.prunedMenuItems", result.prunedMenuItems())
                    .addKeyValue("dsl.menuDepthLimit", 5)
                    .log();
        }
        applied.replace(new AppliedDsl.State(
                result.model(),
                revision.dslHash(),
                false,
                result.prunedMenuItems(),
                revision.revisionId().toString()));
    }
}
