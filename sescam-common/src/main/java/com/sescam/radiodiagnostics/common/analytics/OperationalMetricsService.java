package com.sescam.radiodiagnostics.common.analytics;

/**
 * Public service contract of C10 (sescam-analytics) realizing UC-PHY-06: Consult Operational Metrics on Orders.
 * Only physicians may consult it, and only over the orders and surveillance plans they prescribed. Read only: every
 * consultation, refusal and export is audited (NFR-11).
 */
public interface OperationalMetricsService {

    /**
     * Steps 2-4: computes the metrics of the physician's orders that match the filter. When nothing matches, returns
     * metrics with status {@link ReportDataQualityStatus#EMPTY} instead of failing (3a).
     *
     * @throws UnauthorizedReportAccessException    if the actor is not a physician
     * @throws InvalidReportFilterException         if the range is missing, reversed or too long, or a filter is not
     *                                              valid
     * @throws ReportingSourceUnavailableException  if orders, bookings or schedules cannot be read (no partial result)
     */
    OperationalMetricsDTO consultOrderMetrics(MetricsFilterDTO filter);

    /**
     * Exports the same metrics as a CSV or JSON summary for clinical audit meetings.
     *
     * @throws ReportExportException if the summary cannot be produced
     */
    ExportedReportDTO exportOrderMetrics(MetricsFilterDTO filter, ReportExportFormat format);
}
