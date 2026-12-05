package com.sescam.radiodiagnostics.common.analytics;

/** Primary inbound service contract of C10 (sescam-analytics) for UC-AAD-06: Generate Operational Reports. */
public interface OperationalReportService {

    OperationalReportDTO generateReport(OperationalReportRequestDTO request);

    ExportedReportDTO exportReport(OperationalReportRequestDTO request, ReportExportFormat format);
}
