package com.sescam.radiodiagnostics.common.admissions;

import java.time.Instant;

/**
 * Inbound port of C5 (sescam-admissions) for procedure execution outcomes published by C7 (sescam-diagnostics,
 * UC-PHY-05, ADR-014). Keeps booking state changes and their NFR-11 audit entries inside C5.
 */
public interface ExecutionOutcomeListener {

    /** Marks the active booking of {@code orderId} as executed and removes it from the active worklist. */
    void bookingExecuted(String orderId, String executionId, Instant occurredAt);

    /**
     * Cancels the active booking of {@code orderId} after an aborted procedure, returns the order to Admissions
     * pending orders for rescheduling, and audits the reschedule request.
     */
    void bookingAborted(String orderId, String executionId, String reason, Instant occurredAt);
}
