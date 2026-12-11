package com.sescam.radiodiagnostics.common.analytics;

/** Outbound port to serialize an operational report into a supported export format (UC-AAD-06). */
public interface ReportExporterGateway {

    ExportedReportDTO export(OperationalReportDTO report, ReportExportFormat format);
}
