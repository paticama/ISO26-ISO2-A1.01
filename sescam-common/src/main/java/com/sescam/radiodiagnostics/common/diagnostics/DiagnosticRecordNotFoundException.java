package com.sescam.radiodiagnostics.common.diagnostics;

/** Raised when a diagnostic execution record cannot be found (HTTP 404). */
public class DiagnosticRecordNotFoundException extends DiagnosticHistoryException {

    public DiagnosticRecordNotFoundException(String message) {
        super(DiagnosticHistoryErrorCode.RECORD_NOT_FOUND, message);
    }
}
