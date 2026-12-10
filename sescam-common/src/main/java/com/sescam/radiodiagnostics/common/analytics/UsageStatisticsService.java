package com.sescam.radiodiagnostics.common.analytics;

/**
 * Inbound service contract of C10 (sescam-analytics v1.1.0) for UC-ADM-05: Generate Statistics and Usage Analytics.
 *
 * <p>Only a System Administrator may use it ({@code AccessControlService.canViewUsageStatistics}). The statistics are
 * calculated from the audit trail of C1 and contain counts only: no patient ids, resource keys or audit details
 * leave this service (data protection, acceptance criterion 6).</p>
 *
 * <p>Errors reuse the C10 reporting family of UC-AAD-06: {@link UnauthorizedReportAccessException} (403, A1),
 * {@link InvalidReportFilterException} (400, A3, with the fields to change and how to narrow the request),
 * {@link ReportingSourceUnavailableException} (503, A4) and {@link ReportExportException} (export failure).
 * A period without activity is not an error: the report comes back with status {@code EMPTY} (A2).</p>
 */
public interface UsageStatisticsService {

    /** Steps 2-4 (+A1-A4): calculates the selected usage report for the period, grouping and filter. */
    UsageReportDTO generateUsageReport(UsageReportRequestDTO request);

    /** Step 5: the same report exported as CSV or JSON, with the same access control and an audit entry. */
    ExportedReportDTO exportUsageReport(UsageReportRequestDTO request, ReportExportFormat format);
}
