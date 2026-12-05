package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;

/** Read-only booking outcome snapshot from C5 (sescam-admissions) for operational reporting. */
public record BookingOutcomeSnapshotDTO(
        String bookingId,
        String orderId,
        String modality,
        String resourceId,
        String locationId,
        LocalDate date,
        String status
) {
}
