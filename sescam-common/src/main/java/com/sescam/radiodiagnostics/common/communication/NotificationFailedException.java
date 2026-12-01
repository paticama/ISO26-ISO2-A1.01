package com.sescam.radiodiagnostics.common.communication;

/** Raised when external gateway delivery fails after exhausting immediate handling (A1). */
public class NotificationFailedException extends NotificationException {

    public NotificationFailedException(String message) {
        super(NotificationErrorCode.NOTIFICATION_FAILED, message);
    }
}
