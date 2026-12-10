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
package cherry.mastersmith.audit;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.mastersmith.support.WebIntegrationTest;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@WebIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class AuditRecorderIT {

    @Autowired
    AuditRecorder recorder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM audit_events");
    }

    private int count() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_events", Integer.class);
        return n == null ? 0 : n;
    }

    @Test
    void recordsSystemEventWithSystemSourceIp() {
        recorder.record(AuditEvent.builder(AuditEventType.INITIAL_ADMIN_CREATED, AuditResult.SUCCESS)
                .targetUserId(1L)
                .system());
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM audit_events");
        assertThat(row.get("EVENT_TYPE")).isEqualTo("INITIAL_ADMIN_CREATED");
        assertThat(row.get("RESULT")).isEqualTo("SUCCESS");
        assertThat(row.get("SOURCE_IP")).isEqualTo("system");
        assertThat(row.get("ACTOR_USER_ID")).isNull();
        assertThat(row.get("USER_AGENT")).isNull();
        assertThat(row.get("TRACE_ID")).isNull();
        assertThat(row.get("TARGET_USER_ID")).isEqualTo(1L);
    }

    @Test
    void recordsAfterCommitOnly() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            recorder.record(AuditEvent.builder(AuditEventType.LOGIN_SUCCEEDED, AuditResult.SUCCESS));
            assertThat(count()).isZero();
        });
        assertThat(count()).isEqualTo(1);

        tx.executeWithoutResult(status -> {
            recorder.record(AuditEvent.builder(AuditEventType.LOGIN_SUCCEEDED, AuditResult.SUCCESS));
            status.setRollbackOnly();
        });
        assertThat(count()).isEqualTo(1);
    }

    @Test
    void truncatesAttackerControlledValuesByCodePoints() {
        String email = "😀".repeat(300);
        recorder.record(AuditEvent.builder(AuditEventType.LOGIN_FAILED, AuditResult.FAILURE)
                .enteredEmail(email)
                .requestPath("/" + "p".repeat(600))
                .failureReason(AuditFailureReason.USER_NOT_FOUND));
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM audit_events");
        String stored = (String) row.get("ENTERED_EMAIL");
        assertThat(stored.codePointCount(0, stored.length())).isEqualTo(254);
        assertThat((String) row.get("REQUEST_PATH")).hasSize(512);
        assertThat(row.get("FAILURE_REASON")).isEqualTo("USER_NOT_FOUND");
    }

    @Test
    void detailAcceptsUpTo16384Characters() {
        // detail の上限は 16,384 文字（UTF-16 の単位。SEC-020・IDB-012）。ちょうどは記録し、1つ超えると記録できない。
        // C05・C07 の書き込みの失敗は、この上限を超えることで起こしている。
        recorder.record(AuditEvent.builder(AuditEventType.ROLE_CREATED, AuditResult.SUCCESS)
                .detail("z".repeat(16_384)));
        assertThat(count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_events", String.class))
                .hasSize(16_384);
        recorder.record(AuditEvent.builder(AuditEventType.ROLE_CREATED, AuditResult.SUCCESS)
                .detail("z".repeat(16_385)));
        assertThat(count()).isEqualTo(1);
    }

    @Test
    void failureDoesNotPropagateAndLogsOneError(CapturedOutput output) {
        // 列の長さ（32）を超える種類の値の代わりに、detail の上限を超えて書き込みを失敗させる
        recorder.record(AuditEvent.builder(AuditEventType.ROLE_CREATED, AuditResult.SUCCESS)
                .detail("x".repeat(20_000)));
        assertThat(count()).isZero();
        // ERROR の行は、監査の記録の失敗の1件だけ
        assertThat(output.getOut().lines().filter(l -> l.contains("\"level\":\"ERROR\"")))
                .singleElement(InstanceOfAssertFactories.STRING)
                .contains("監査イベントの記録に失敗しました")
                .contains("\"auditEventType\":\"ROLE_CREATED\"")
                .contains("\"exceptionType\"");
    }

    @Test
    void businessRowFailureLogsKeySummaryWithoutValuesOrCause(CapturedOutput output) {
        // detail の上限（16,384）を超えて書き込みを失敗させる
        String detail = "{\"key\":{\"id\":\"ID-SECRET-123" + "x".repeat(20_000) + "\"},\"keyTruncated\":true}";
        recorder.record(AuditEvent.builder(AuditEventType.BUSINESS_ROW_UPDATED, AuditResult.SUCCESS)
                .businessTarget("s", "t", null)
                .detail(detail)
                .businessKeySummary(2, true));
        assertThat(count()).isZero();
        String line = java.util.Arrays.stream(output.getOut().split("\n"))
                .filter(l -> l.contains("監査イベントの記録に失敗しました"))
                .findFirst()
                .orElseThrow();
        assertThat(line)
                .contains("\"auditEventType\":\"BUSINESS_ROW_UPDATED\"")
                .contains("\"primaryKeyColumnCount\":2")
                .contains("\"keyTruncated\":true")
                .contains("\"exceptionType\"")
                .doesNotContain("ID-SECRET-123")
                .doesNotContain("\"detail\"")
                .doesNotContain("\"exception\"");
    }

    @Test
    void nonBusinessFailureDoesNotLogKeySummary(CapturedOutput output) {
        recorder.record(AuditEvent.builder(AuditEventType.ROLE_CREATED, AuditResult.SUCCESS)
                .detail("y".repeat(20_000)));
        assertThat(count()).isZero();
        assertThat(output.getOut()).contains("監査イベントの記録に失敗しました");
        assertThat(output.getOut()).doesNotContain("primaryKeyColumnCount").doesNotContain("keyTruncated");
    }
}
