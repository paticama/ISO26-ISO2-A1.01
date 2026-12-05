package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;

/** Read-only schedule capacity snapshot from C3 (sescam-schedules) for operational reporting. */
public record ScheduleCapacitySnapshotDTO(
        String scheduleId,
        String resourceId,
        String locationId,
        String modality,
        LocalDate date,
        int totalSlots,
        int bookedSlots,
        int blockedSlots,
        int availableSlots
) {
}
