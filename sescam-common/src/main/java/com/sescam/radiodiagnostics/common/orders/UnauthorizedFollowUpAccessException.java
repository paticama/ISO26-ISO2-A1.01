package com.sescam.radiodiagnostics.common.orders;

/** Raised when a caller lacks PATIENT permissions or attempts to view another patient's follow-up (UC-PAT-04 A5). */
public class UnauthorizedFollowUpAccessException extends RuntimeException {

    public UnauthorizedFollowUpAccessException(String message) {
        super(message);
    }
}
