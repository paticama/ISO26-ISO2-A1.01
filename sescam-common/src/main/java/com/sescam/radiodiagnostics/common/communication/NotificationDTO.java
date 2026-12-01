package com.sescam.radiodiagnostics.common.communication;

import java.time.Instant;
import java.util.Map;

/**
 * Patient notification representation returned by C8 (sescam-communication) for portal inbox and tracking.
 */
public record NotificationDTO(
        String notificationId,
        String eventId,
        String patientId,
        NotificationType type,
        String title,
        String message,
        Map<NotificationChannel, NotificationDeliveryStatus> channelStatuses,
        NotificationDeliveryStatus overallStatus,
        int attemptCount,
        int maxRetries,
        boolean missingContactChannel,
        boolean read,
        String linkedAppointmentId,
        String linkedReportId,
        String linkedExecutionId,
        Instant scheduledFor,
        Instant createdAt,
        Instant deliveredAt,
        String lastError
) {
}
