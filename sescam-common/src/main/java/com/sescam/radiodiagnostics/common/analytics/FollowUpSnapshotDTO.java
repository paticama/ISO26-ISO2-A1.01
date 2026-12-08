package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only snapshot of one follow-up of a surveillance plan of C4 (UC-PHY-02) for UC-PHY-06.
 *
 * @param planBookingDates dates of the non-cancelled bookings that admissions (C5) made for the plan, oldest first
 */
public record FollowUpSnapshotDTO(
        String planId,
        int sequence,
        String examTypeCode,
        ModalityType modality,
        PriorityLevel priority,
        LocalDate dueDate,
        FollowUpStatus status,
        List<LocalDate> planBookingDates
) {
    public FollowUpSnapshotDTO {
        planBookingDates = planBookingDates == null ? List.of() : List.copyOf(planBookingDates);
    }
}
