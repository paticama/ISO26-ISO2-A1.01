package com.sescam.radiodiagnostics.common.admissions;

import java.time.Instant;
import java.util.List;

/** Operational state of an appointment on the daily worklist. */
public record WorklistItemDTO(
        String worklistId,
        String bookingId,
        String orderId,
        String patientId,
        String resourceId,
        String modality,
        java.time.LocalDateTime scheduledStart,
        java.time.LocalDateTime scheduledEnd,
        BookingStatus bookingStatus,
        WorklistStatus operationalStatus,
        long version,
        List<WorklistStatusChangeDTO> history
) {
    public WorklistItemDTO {
        history = history == null ? List.of() : List.copyOf(history);
    }
}
