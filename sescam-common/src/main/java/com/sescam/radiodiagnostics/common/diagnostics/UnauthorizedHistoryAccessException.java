package com.sescam.radiodiagnostics.common.diagnostics;

/** Raised when a patient attempts to access another patient's record or lacks PATIENT role (A5, HTTP 403). */
public class UnauthorizedHistoryAccessException extends DiagnosticHistoryException {

    public UnauthorizedHistoryAccessException(String message) {
        super(DiagnosticHistoryErrorCode.ACCESS_DENIED, message);
    }
}
