package com.sescam.radiodiagnostics.common.analytics;

/** Thrown when an actor is not authorized to generate or export operational reports (403). */
public class UnauthorizedReportAccessException extends OperationalReportException {

    public UnauthorizedReportAccessException(String message) {
        super(OperationalReportErrorCode.UNAUTHORIZED_REPORT_ACCESS, message);
    }
}
