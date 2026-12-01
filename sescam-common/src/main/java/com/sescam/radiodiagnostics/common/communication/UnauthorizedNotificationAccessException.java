package com.sescam.radiodiagnostics.common.communication;

/** Raised when a caller lacks role permissions or attempts to access another patient's notification. */
public class UnauthorizedNotificationAccessException extends NotificationException {

    public UnauthorizedNotificationAccessException(String message) {
        super(NotificationErrorCode.ACCESS_DENIED, message);
    }
}
