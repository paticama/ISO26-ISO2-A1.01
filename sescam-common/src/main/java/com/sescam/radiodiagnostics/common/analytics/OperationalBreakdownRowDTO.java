package com.sescam.radiodiagnostics.common.analytics;

/** Per-modality operational breakdown row (UC-AAD-06). */
public record OperationalBreakdownRowDTO(
        String dimension,
        String label,
        int totalSlots,
        int bookedCount,
        int cancelledCount,
        int executedCount,
        int waitlistCount,
        double occupancyRatePercent,
        double averageWaitHours
) {
}
