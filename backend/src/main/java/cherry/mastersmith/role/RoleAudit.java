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
package cherry.mastersmith.role;

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** ロール・グループの監査（ROLE-100・ROLE-101）。detail は決めたキーだけの JSON。 */
@Component
public class RoleAudit {

    /** 監査の行の対象と detail。 */
    public record Entry(
            AuditEventType type,
            AuditFailureReason reason,
            Long roleId,
            Long groupId,
            Long userId,
            Map<String, Object> detail) {}

    private final AuditRecorder recorder;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public RoleAudit(AuditRecorder recorder) {
        this.recorder = recorder;
    }

    /** detail の対応表を作る（null の値も載せる）。 */
    public static Map<String, Object> detail(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    public String json(Map<String, Object> detail) {
        return detail == null ? null : mapper.writeValueAsString(detail);
    }

    public void record(long actorId, Entry entry) {
        recorder.record(
                AuditEvent.builder(entry.type(), entry.reason() == null ? AuditResult.SUCCESS : AuditResult.FAILURE)
                        .actorUserId(actorId)
                        .failureReason(entry.reason())
                        .targetRoleId(entry.roleId())
                        .targetGroupId(entry.groupId())
                        .targetUserId(entry.userId())
                        .detail(json(entry.detail())));
    }
}
