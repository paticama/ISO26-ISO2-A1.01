package com.sescam.radiodiagnostics.communication.domain;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;

/**
 * Operational notification configuration resolved from C2 (sescam-catalogue) parameters.
 */
public record NotificationPolicy(
        int reminderOffsetHours,
        int preparationOffsetHours,
        int maxRetries,
        boolean quietHoursEnabled,
        int quietStartHour,
        int quietEndHour
) {
    public static NotificationPolicy defaults() {
        return new NotificationPolicy(24, 48, 3, true, 22, 8);
    }

    public boolean isInQuietHours(Instant instant) {
        if (!quietHoursEnabled) {
            return false;
        }
        LocalTime time = instant.atZone(ZoneOffset.UTC).toLocalTime();
        int hour = time.getHour();
        if (quietStartHour > quietEndHour) {
            return hour >= quietStartHour || hour < quietEndHour;
        }
        return hour >= quietStartHour && hour < quietEndHour;
    }
}
