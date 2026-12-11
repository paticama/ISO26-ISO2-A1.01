package com.sescam.radiodiagnostics.common.analytics;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Generated usage report (UC-ADM-05 step 4): metric names, period, grouping, filter and data coverage.
 *
 * @param dataQualityStatus {@code COMPLETE}; {@code EMPTY} when the period has no matching activity (A2, metrics and
 *                          breakdown are then empty, never zeros); {@code INCOMPLETE} when part of the period could
 *                          not be read, listed in {@code coverageNotes}
 * @param statusMessage     sentence shown to the administrator about the coverage
 * @param coverageNotes     what is missing, e.g. "2026-12-03: more than 500 audit events, not counted"
 * @param metrics           totals of the report (reuses the C10 metric record of UC-AAD-06)
 * @param breakdown         one row per group, in group order
 */
public record UsageReportDTO(
        String reportId,
        UsageReportType reportType,
        LocalDate fromDate,
        LocalDate toDate,
        UsageGrouping grouping,
        UsageModule module,
        ReportDataQualityStatus dataQualityStatus,
        String statusMessage,
        List<String> coverageNotes,
        List<OperationalMetricDTO> metrics,
        List<UsageBreakdownRowDTO> breakdown,
        Instant generatedAt,
        String generatedBy
) {
    public UsageReportDTO {
        coverageNotes = coverageNotes == null ? List.of() : List.copyOf(coverageNotes);
        metrics = metrics == null ? List.of() : List.copyOf(metrics);
        breakdown = breakdown == null ? List.of() : List.copyOf(breakdown);
    }
}
