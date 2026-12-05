package com.sescam.radiodiagnostics.common.analytics;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Generated operational report with explicit period, filters, data-quality status, and metrics (UC-AAD-06). */
public record OperationalReportDTO(
        String reportId,
        OperationalReportType reportType,
        LocalDate fromDate,
        LocalDate toDate,
        String modality,
        String resourceId,
        String locationId,
        ReportDataQualityStatus dataQualityStatus,
        String statusMessage,
        boolean scopeRestricted,
        List<String> restrictionNotes,
        List<OperationalMetricDTO> metrics,
        List<OperationalBreakdownRowDTO> breakdown,
        Instant generatedAt,
        String generatedBy
) {
    public OperationalReportDTO {
        restrictionNotes = restrictionNotes == null ? List.of() : List.copyOf(restrictionNotes);
        metrics = metrics == null ? List.of() : List.copyOf(metrics);
        breakdown = breakdown == null ? List.of() : List.copyOf(breakdown);
    }
}
