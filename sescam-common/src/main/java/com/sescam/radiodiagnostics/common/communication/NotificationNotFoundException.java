package com.sescam.radiodiagnostics.common.communication;

/** Raised when a requested notification ID does not exist. */
public class NotificationNotFoundException extends NotificationException {

    public NotificationNotFoundException(String message) {
        super(NotificationErrorCode.NOTIFICATION_NOT_FOUND, message);
    }
}
