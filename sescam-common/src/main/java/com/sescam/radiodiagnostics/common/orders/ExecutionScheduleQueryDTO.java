package com.sescam.radiodiagnostics.common.orders;

import java.time.LocalDate;

/**
 * Step 4 of UC-PHY-03: which execution schedules to consult. {@code from}/{@code to} are inclusive and may span at
 * most {@link #MAX_DAYS} days; null modality or location do not filter.
 */
public record ExecutionScheduleQueryDTO(
        LocalDate from,
        LocalDate to,
        String modality,
        String locationId
) {
    public static final int MAX_DAYS = 14;
}
