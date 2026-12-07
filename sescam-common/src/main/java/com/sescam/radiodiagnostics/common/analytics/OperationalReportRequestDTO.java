package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;

/** Request payload for generating or exporting an operational report (UC-AAD-06). */
public record OperationalReportRequestDTO(
        OperationalReportType reportType,
        LocalDate fromDate,
        LocalDate toDate,
        String modality,
        String resourceId,
        String locationId,
        String actorId,
        String actorRole
) {
}
