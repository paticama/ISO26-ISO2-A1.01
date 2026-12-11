package com.sescam.radiodiagnostics.common.analytics;

/** Thrown when an operational reporting data source is unavailable (503, A5). */
public class ReportingSourceUnavailableException extends OperationalReportException {

    public ReportingSourceUnavailableException(String message, Throwable cause) {
        super(OperationalReportErrorCode.SERVICE_UNAVAILABLE, message, cause);
    }
}
