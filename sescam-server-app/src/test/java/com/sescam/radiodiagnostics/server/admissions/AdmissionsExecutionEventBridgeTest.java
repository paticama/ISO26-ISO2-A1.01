package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.ExecutionOutcomeListener;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureExecutionEvent;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class AdmissionsExecutionEventBridgeTest {

    private static final Instant AT = Instant.parse("2026-12-03T11:00:00Z");

    private ExecutionOutcomeListener listener;
    private AuditService auditService;
    private AdmissionsExecutionEventBridge bridge;

    @BeforeEach
    void setUp() {
        listener = mock(ExecutionOutcomeListener.class);
        auditService = mock(AuditService.class);
        bridge = new AdmissionsExecutionEventBridge(listener, auditService);
    }

    @Test
    void forwardsCompletedExecutionToListener() {
        bridge.onExecutionRecorded(new ProcedureExecutionEvent(
                "EXE-1", "ORD-1", "PAT-1", ExecutionStatus.EXECUTED_PENDING_REPORT, null, AT));

        verify(listener).bookingExecuted("ORD-1", "EXE-1", AT);
        verifyNoInteractions(auditService);
    }

    @Test
    void forwardsAbortedExecutionToListener() {
        bridge.onExecutionRecorded(new ProcedureExecutionEvent(
                "EXE-2", "ORD-2", "PAT-1", ExecutionStatus.INCOMPLETE_INCIDENT, "Contrast allergy", AT));

        verify(listener).bookingAborted("ORD-2", "EXE-2", "Contrast allergy", AT);
        verifyNoInteractions(auditService);
    }

    @Test
    void ignoresNullOrBlankEvents() {
        bridge.onExecutionRecorded(null);
        bridge.onExecutionRecorded(new ProcedureExecutionEvent(
                "EXE-3", "   ", "PAT-1", ExecutionStatus.EXECUTED_PENDING_REPORT, null, AT));

        verifyNoInteractions(listener, auditService);
    }

    @Test
    void recordsBestEffortAuditEntryWhenAdmissionsSyncFails() {
        doThrow(new IllegalStateException("Admissions store down"))
                .when(listener).bookingExecuted("ORD-FAIL", "EXE-FAIL", AT);

        bridge.onExecutionRecorded(new ProcedureExecutionEvent(
                "EXE-FAIL", "ORD-FAIL", "PAT-1", ExecutionStatus.EXECUTED_PENDING_REPORT, null, AT));

        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService).recordEvent(captor.capture());
        AuditEventDTO audit = captor.getValue();
        assertThat(audit.action()).isEqualTo("BOOKING_EXECUTION_SYNC_FAILED");
        assertThat(audit.actorId()).isEqualTo("diagnostics-system");
        assertThat(audit.resourceKey()).isEqualTo("ORD-FAIL");
        assertThat(audit.details()).contains("EXE-FAIL").contains("ORD-FAIL");
        assertThat(audit.timestamp()).isEqualTo(AT);
    }

    @Test
    void doesNotPropagateIfBestEffortAuditAlsoFails() {
        doThrow(new IllegalStateException("C5 failure")).when(listener).bookingAborted(any(), any(), any(), any());
        doThrow(new RuntimeException("Audit offline")).when(auditService).recordEvent(any());

        bridge.onExecutionRecorded(new ProcedureExecutionEvent(
                "EXE-4", "ORD-4", "PAT-1", ExecutionStatus.INCOMPLETE_INCIDENT, "Equipment fault", AT));

        verify(auditService).recordEvent(any());
    }
}
