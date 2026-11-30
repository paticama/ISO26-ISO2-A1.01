package com.sescam.radiodiagnostics.common.admissions;

import java.time.LocalDateTime;
import java.util.List;

/** Current booking details and operational state exposed by the UC-AAD-04 worklist. */
public record DailyWorklistEntryDTO(
        String bookingId,
        String orderId,
        String patientId,
        String resourceId,
        String modality,
        LocalDateTime scheduledStart,
        LocalDateTime scheduledEnd,
        BookingStatus bookingStatus,
        WorklistStatus operationalStatus,
        long version,
        List<WorklistStatusChangeDTO> history
) {
    public DailyWorklistEntryDTO {
        history = history == null ? List.of() : List.copyOf(history);
    }
}
