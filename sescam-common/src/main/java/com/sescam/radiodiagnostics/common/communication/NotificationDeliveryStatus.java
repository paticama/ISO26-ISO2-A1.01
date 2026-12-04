package com.sescam.radiodiagnostics.common.communication;

/** Outcome status of a notification or per-channel delivery attempt. */
public enum NotificationDeliveryStatus {
    PENDING,
    SENT,
    FAILED,
    PORTAL_ONLY,
    SUPPRESSED
}
