package com.sescam.radiodiagnostics.common.orders;

import java.time.Instant;

/**
 * One step of the tracking history of an order (step 3 of UC-PHY-03).
 *
 * @param event      what happened, e.g. CREATED, APPOINTMENT_ASSIGNED, MODIFIED, CANCELLED, EXECUTED, REPORTED
 * @param fromStatus status before the event; {@code null} for the creation
 * @param toStatus   status after the event
 * @param actorId    who caused it; {@code null} when it came from another module's event
 * @param detail     free text (reason, appointment, changed fields)
 */
public record OrderHistoryEntryDTO(
        Instant at,
        String event,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        String actorId,
        String detail
) {
}
