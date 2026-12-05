package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ExportedReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;

import java.time.LocalDate;

/** Client contract for calling the C10 operational reporting REST endpoints (UC-AAD-06). */
public interface OperationalReportApiClient {

    OperationalReportDTO generateReport(OperationalReportType reportType, LocalDate fromDate, LocalDate toDate,
                                        String modality, String resourceId, String locationId,
                                        String actorId, String actorRole);

    ExportedReportDTO exportReport(OperationalReportType reportType, LocalDate fromDate, LocalDate toDate,
                                   String modality, String resourceId, String locationId,
                                   ReportExportFormat format, String actorId, String actorRole);
}
