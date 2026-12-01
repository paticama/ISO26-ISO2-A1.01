package com.sescam.radiodiagnostics.common.communication;

/** Raised when an identical triggering event has already been processed (A3 idempotency). */
public class DuplicateNotificationEventException extends NotificationException {

    public DuplicateNotificationEventException(String message) {
        super(NotificationErrorCode.DUPLICATE_EVENT, message);
    }
}
