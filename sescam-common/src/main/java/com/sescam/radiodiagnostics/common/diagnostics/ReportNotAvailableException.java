package com.sescam.radiodiagnostics.common.diagnostics;

/** Raised when a finalized report is requested directly while still pending or draft (A2, HTTP 409). */
public class ReportNotAvailableException extends DiagnosticHistoryException {

    public ReportNotAvailableException(String message) {
        super(DiagnosticHistoryErrorCode.REPORT_NOT_AVAILABLE, message);
    }
}
