package com.sescam.radiodiagnostics.common.analytics;

/** Thrown when exporting an operational report fails (502, A4). */
public class ReportExportException extends OperationalReportException {

    public ReportExportException(String message, Throwable cause) {
        super(OperationalReportErrorCode.REPORT_EXPORT_FAILED, message, cause);
    }
}
