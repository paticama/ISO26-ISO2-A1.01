package com.sescam.radiodiagnostics.common.admissions;

import java.time.LocalDateTime;
import java.util.List;

/** Operational appointment entry with booking state and independently versioned worklist state. */
public record WorklistItemDTO(
        String worklistId,
        String bookingId,
        String orderId,
        String patientId,
        String resourceId,
        String modality,
        LocalDateTime scheduledStart,
        LocalDateTime scheduledEnd,
        BookingStatus status,
        WorklistStatus operationalStatus,
        long version,
        List<WorklistStatusChangeDTO> history
) {
    public WorklistItemDTO {
        history = history == null ? List.of() : List.copyOf(history);
    }

    /** Backward-compatible constructor for the existing booking API and client. */
    public WorklistItemDTO(String worklistId, String bookingId, String orderId, String patientId,
                           String resourceId, String modality, LocalDateTime scheduledStart,
                           LocalDateTime scheduledEnd, BookingStatus status) {
        this(worklistId, bookingId, orderId, patientId, resourceId, modality, scheduledStart, scheduledEnd,
                status, status == BookingStatus.EXECUTED ? WorklistStatus.COMPLETED : WorklistStatus.SCHEDULED,
                1L, List.of());
    }

    public BookingStatus bookingStatus() { return status; }
}
