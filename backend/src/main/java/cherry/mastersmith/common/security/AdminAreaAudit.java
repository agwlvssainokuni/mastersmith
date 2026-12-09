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

package cherry.mastersmith.common.security;

import cherry.mastersmith.audit.AuditEvent;
import cherry.mastersmith.audit.AuditEventType;
import cherry.mastersmith.audit.AuditFailureReason;
import cherry.mastersmith.audit.AuditRecorder;
import cherry.mastersmith.audit.AuditResult;
import cherry.mastersmith.common.web.AppPaths;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** 管理者の領域の拒否の監査（SEC-025）。判定と同じ領域の判定を使う。 */
@Component
public class AdminAreaAudit {

    private final AuditRecorder recorder;

    public AdminAreaAudit(AuditRecorder recorder) {
        this.recorder = recorder;
    }

    /** 管理者の領域への要求なら記録する。 */
    public void recordIfAdminArea(HttpServletRequest request, AuditFailureReason reason, String email) {
        String path = AppPaths.pathWithinApplication(request);
        if (reason == null || !AppPaths.isAdminArea(path)) {
            return;
        }
        try {
            recorder.recordNow(AuditEvent.builder(AuditEventType.ACCESS_DENIED, AuditResult.FAILURE)
                    .failureReason(reason)
                    .enteredEmail(email)
                    .requestPath(path));
        } catch (RuntimeException e) {
            // 記録の失敗は応答を変えない（AuditRecorder が ERROR を出す）
        }
    }
}
