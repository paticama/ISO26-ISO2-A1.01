package com.sescam.radiodiagnostics.common.analytics;

import java.time.Instant;

/** Read-only waitlist entry snapshot from C5 (sescam-admissions) for waiting-time reporting. */
public record WaitlistSnapshotEntryDTO(
        String entryId,
        String modality,
        String priority,
        Instant orderedAt,
        String status
) {
}
