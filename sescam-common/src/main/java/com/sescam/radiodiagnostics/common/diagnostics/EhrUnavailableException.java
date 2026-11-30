package com.sescam.radiodiagnostics.common.diagnostics;

/** Raised by {@link EhrDiagnosticHistoryGateway} when the external Hospital EHR is unreachable (A4). */
public class EhrUnavailableException extends DiagnosticHistoryException {

    public EhrUnavailableException(String message) {
        super(DiagnosticHistoryErrorCode.EHR_UNAVAILABLE, message);
    }
}
