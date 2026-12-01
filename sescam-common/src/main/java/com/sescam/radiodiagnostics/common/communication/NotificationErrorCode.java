package com.sescam.radiodiagnostics.common.communication;

/** Explicit error codes specified by UC-PAT-03 (C8). */
public enum NotificationErrorCode {
    NOTIFICATION_FAILED,
    NO_CONTACT_CHANNEL,
    TEMPLATE_NOT_FOUND,
    DUPLICATE_EVENT,
    NOTIFICATION_NOT_FOUND,
    INVALID_NOTIFICATION_DATA,
    ACCESS_DENIED
}
