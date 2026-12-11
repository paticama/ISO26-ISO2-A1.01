package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;

import java.time.LocalDateTime;

/** Summary of a booked appointment linked to a follow-up so the portal can link to UC-PAT-01 (A2). */
public record LinkedAppointmentDTO(
        String bookingId,
        LocalDateTime scheduledStart,
        String locationId,
        String resourceId,
        BookingStatus bookingStatus
) {
}
