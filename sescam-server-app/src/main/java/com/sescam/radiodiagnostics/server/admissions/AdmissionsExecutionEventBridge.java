package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.ExecutionOutcomeListener;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureExecutionEvent;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

/**
 * Subscribes C5 (sescam-admissions) to execution events published by C7 (sescam-diagnostics, UC-PHY-05, ADR-014).
 *
 * <p>Delegates booking state transitions and their NFR-11 audit entries to C5's {@link ExecutionOutcomeListener}.
 * Best effort: if C5 fails to synchronize, the failure is both logged and recorded via a best-effort
 * {@code BOOKING_EXECUTION_SYNC_FAILED} audit entry so Admissions can detect and resolve the mismatch,
 * without breaking execution recording in C7.
 */
@Component
public class AdmissionsExecutionEventBridge {

    static final String SYSTEM_ACTOR = "diagnostics-system";
    private static final Logger LOG = LoggerFactory.getLogger(AdmissionsExecutionEventBridge.class);

    private final ExecutionOutcomeListener executionOutcomeListener;
    private final AuditService auditService;

    public AdmissionsExecutionEventBridge(ExecutionOutcomeListener executionOutcomeListener,
                                          AuditService auditService) {
        this.executionOutcomeListener = Objects.requireNonNull(
                executionOutcomeListener, "executionOutcomeListener must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    public void onExecutionRecorded(ProcedureExecutionEvent event) {
        if (event == null || event.orderId() == null || event.orderId().isBlank()) {
            return;
        }
        String orderId = event.orderId().trim();
        Instant at = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        try {
            if (event.requiresRescheduling()) {
                executionOutcomeListener.bookingAborted(orderId, event.executionId(), event.abortReason(), at);
            } else {
                executionOutcomeListener.bookingExecuted(orderId, event.executionId(), at);
            }
        } catch (RuntimeException ex) {
            LOG.warn("Admissions booking for order {} (execution {}) not updated after execution event: {}",
                    orderId, event.executionId(), ex.toString());
            recordSyncFailureAudit(orderId, event.executionId(), ex, at);
        }
    }

    private void recordSyncFailureAudit(String orderId, String executionId, RuntimeException ex, Instant at) {
        try {
            auditService.recordEvent(new AuditEventDTO(
                    "BOOKING_EXECUTION_SYNC_FAILED",
                    SYSTEM_ACTOR,
                    orderId,
                    null,
                    null,
                    "Failed to synchronize execution " + executionId + " for order " + orderId
                            + " with Admissions: " + ex.getClass().getSimpleName(),
                    at
            ));
        } catch (RuntimeException auditEx) {
            LOG.warn("Could not audit BOOKING_EXECUTION_SYNC_FAILED for order {}: {}", orderId, auditEx.toString());
        }
    }
}
