package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;

/** Read-only worklist entry snapshot from C5 (sescam-admissions) for operational workload reporting. */
public record WorklistSnapshotEntryDTO(
        String bookingId,
        String modality,
        String resourceId,
        LocalDate date,
        String status
) {
}
