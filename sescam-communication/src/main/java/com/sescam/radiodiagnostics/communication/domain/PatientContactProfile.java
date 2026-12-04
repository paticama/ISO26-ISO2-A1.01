package com.sescam.radiodiagnostics.communication.domain;

import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;

import java.util.EnumSet;
import java.util.Set;

/**
 * Resolved patient contact preferences and external addresses for UC-PAT-03 channel selection (A4, A5).
 */
public record PatientContactProfile(
        String patientId,
        String email,
        String phone,
        PreferredNotificationChannel preferredChannel,
        boolean pushEnabled,
        Set<NotificationChannel> optedOutChannels
) {
    public boolean isOptedOutCompletely() {
        return preferredChannel == PreferredNotificationChannel.NONE
                || preferredChannel == PreferredNotificationChannel.POSTAL;
    }

    public Set<NotificationChannel> effectiveOptOuts() {
        return optedOutChannels == null ? EnumSet.noneOf(NotificationChannel.class) : optedOutChannels;
    }

    public boolean hasAnyExternalAddress() {
        return !isBlank(email) || !isBlank(phone) || pushEnabled;
    }

    public String addressFor(NotificationChannel channel) {
        return switch (channel) {
            case EMAIL -> isBlank(email) ? null : email.trim();
            case SMS -> isBlank(phone) ? null : phone.trim();
            case PUSH -> pushEnabled ? "push://" + patientId : null;
            case PORTAL_INBOX -> patientId;
        };
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
