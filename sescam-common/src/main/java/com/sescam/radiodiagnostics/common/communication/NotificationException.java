package com.sescam.radiodiagnostics.common.communication;

/** Base runtime exception for UC-PAT-03 communication operations. */
public abstract class NotificationException extends RuntimeException {

    private final NotificationErrorCode code;

    protected NotificationException(NotificationErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public NotificationErrorCode getCode() {
        return code;
    }
}
