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

import java.util.List;

/** DSL の管理の応答の形（DSL-071）。 */
public final class DslViews {

    private DslViews() {}

    public record UserRef(String userId, String email) {
        @Override
        public String toString() {
            return "UserRef[userId=" + userId + "]";
        }
    }

    public record AppliedRef(String revisionId, String dslHash, String source, UserRef by, String at) {}

    public record PreviewRef(String previewId, String dslHash, String source, UserRef by, String at) {}

    public record DslStatus(AppliedRef applied, PreviewRef preview, boolean appliedUnreadable, int prunedMenuItems) {}

    public record Preview(
            String previewId,
            String dslHash,
            String source,
            UserRef by,
            String at,
            DslSummary summary,
            DslDiff diff,
            List<DslWarnings.Warning> warnings) {}

    public record HistoryEntry(
            String revisionId, String dslHash, String source, UserRef by, String at, boolean current) {}
}
