package com.sescam.radiodiagnostics.common.diagnostics;

/** Base exception for UC-PAT-02 diagnostic history queries. */
public abstract class DiagnosticHistoryException extends RuntimeException {

    private final DiagnosticHistoryErrorCode code;

    protected DiagnosticHistoryException(DiagnosticHistoryErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public DiagnosticHistoryErrorCode getCode() {
        return code;
    }
}
