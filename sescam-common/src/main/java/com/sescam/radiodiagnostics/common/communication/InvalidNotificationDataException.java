package com.sescam.radiodiagnostics.common.communication;

/** Raised when notification input payload is missing mandatory fields or violates safety rules. */
public class InvalidNotificationDataException extends NotificationException {

    public InvalidNotificationDataException(String message) {
        super(NotificationErrorCode.INVALID_NOTIFICATION_DATA, message);
    }
}
