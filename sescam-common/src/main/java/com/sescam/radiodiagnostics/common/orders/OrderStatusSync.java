package com.sescam.radiodiagnostics.common.orders;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Inbound port of C4 that keeps the status of an order in step with admissions (C5) and diagnostics (C7)
 * (UC-PHY-03, sequence "status synchronization"). The server app forwards the booking, execution and report events
 * to it (ADR-014). Events about unknown orders are ignored; events that do not fit the current status are ignored
 * too, so a repeated event changes nothing.
 */
public interface OrderStatusSync {

    /** A booking was created, rescheduled or confirmed: the order is SCHEDULED at that slot. */
    void onAppointmentAssigned(String orderId, String bookingId, String slotId, LocalDateTime scheduledStart,
                               Instant occurredAt);

    /** The booking was cancelled by admissions: the order goes back to PENDING_SCHEDULING. */
    void onAppointmentReleased(String orderId, String bookingId, Instant occurredAt);

    /**
     * The procedure was executed ({@code completed}, EXECUTED_PENDING_REPORT) or aborted by an incident
     * (INCOMPLETE_INCIDENT, {@code detail} carries the reason).
     */
    void onProcedureExecuted(String orderId, boolean completed, String detail, Instant occurredAt);

    /** The report was finalized: the order is REPORTED. */
    void onReportAvailable(String orderId, Instant occurredAt);
}
