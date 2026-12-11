package com.sescam.radiodiagnostics.common.analytics;

import java.time.Instant;

/** Exported operational report artifact in CSV or JSON format (UC-AAD-06). */
public record ExportedReportDTO(
        String reportId,
        ReportExportFormat format,
        String fileName,
        String contentType,
        String content,
        Instant exportedAt
) {
}
