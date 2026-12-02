package com.sescam.radiodiagnostics.common.orders;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Step 5 of UC-PHY-03: availability of one room or equipment schedule (C3), read only.
 *
 * @param status       OPEN or CLOSED, as in C3
 * @param freeCapacity places still free (total capacity - booked)
 */
public record ExecutionScheduleDTO(
        LocalDate date,
        String scheduleId,
        String resourceId,
        String locationId,
        String modality,
        LocalDateTime start,
        LocalDateTime end,
        String status,
        int totalCapacity,
        int bookedCount,
        int freeCapacity
) {
}
