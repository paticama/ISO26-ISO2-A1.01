package com.sescam.radiodiagnostics.common.orders;

import java.time.LocalDateTime;

/**
 * Appointment slot assigned by admissions (C5) to an order, as last reported by its booking events.
 */
public record AssignedAppointmentDTO(
        String bookingId,
        String slotId,
        LocalDateTime scheduledStart
) {
}
