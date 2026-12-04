package com.sescam.radiodiagnostics.communication.domain;

import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationDeliveryStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationType;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Aggregate root representing a patient notification in the portal inbox and its external delivery state.
 */
public class Notification {

    private final String notificationId;
    private final String eventId;
    private final String patientId;
    private final NotificationType type;
    private final String title;
    private final String message;
    private final Map<NotificationChannel, NotificationDeliveryStatus> channelStatuses;
    private NotificationDeliveryStatus overallStatus;
    private int attemptCount;
    private final int maxRetries;
    private final boolean missingContactChannel;
    private boolean read;
    private final String linkedAppointmentId;
    private final String linkedReportId;
    private final String linkedExecutionId;
    private final Instant scheduledFor;
    private final Instant createdAt;
    private Instant deliveredAt;
    private String lastError;

    public Notification(String notificationId,
                        String eventId,
                        String patientId,
                        NotificationType type,
                        String title,
                        String message,
                        int maxRetries,
                        boolean missingContactChannel,
                        String linkedAppointmentId,
                        String linkedReportId,
                        String linkedExecutionId,
                        Instant scheduledFor,
                        Instant createdAt) {
        this.notificationId = Objects.requireNonNull(notificationId);
        this.eventId = Objects.requireNonNull(eventId);
        this.patientId = Objects.requireNonNull(patientId);
        this.type = Objects.requireNonNull(type);
        this.title = Objects.requireNonNull(title);
        this.message = Objects.requireNonNull(message);
        this.channelStatuses = new EnumMap<>(NotificationChannel.class);
        this.channelStatuses.put(NotificationChannel.PORTAL_INBOX, NotificationDeliveryStatus.SENT);
        this.overallStatus = NotificationDeliveryStatus.PORTAL_ONLY;
        this.attemptCount = 0;
        this.maxRetries = Math.max(0, maxRetries);
        this.missingContactChannel = missingContactChannel;
        this.read = false;
        this.linkedAppointmentId = linkedAppointmentId;
        this.linkedReportId = linkedReportId;
        this.linkedExecutionId = linkedExecutionId;
        this.scheduledFor = scheduledFor;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.deliveredAt = createdAt;
    }

    public void markExternalSent(NotificationChannel channel, Instant timestamp) {
        channelStatuses.put(channel, NotificationDeliveryStatus.SENT);
        attemptCount++;
        lastError = null;
        deliveredAt = timestamp;
        recomputeOverallStatus();
    }

    public void markExternalPending(NotificationChannel channel) {
        channelStatuses.put(channel, NotificationDeliveryStatus.PENDING);
        recomputeOverallStatus();
    }

    public void markExternalFailed(NotificationChannel channel, String error, Instant timestamp) {
        channelStatuses.put(channel, NotificationDeliveryStatus.FAILED);
        attemptCount++;
        lastError = error;
        deliveredAt = timestamp;
        recomputeOverallStatus();
    }

    public void suppressPendingExternal(Instant timestamp) {
        boolean changed = false;
        for (Map.Entry<NotificationChannel, NotificationDeliveryStatus> entry : channelStatuses.entrySet()) {
            if (entry.getKey() != NotificationChannel.PORTAL_INBOX
                    && entry.getValue() == NotificationDeliveryStatus.PENDING) {
                entry.setValue(NotificationDeliveryStatus.SUPPRESSED);
                changed = true;
            }
        }
        if (changed) {
            overallStatus = NotificationDeliveryStatus.SUPPRESSED;
            deliveredAt = timestamp;
        }
    }

    public void markRead() {
        this.read = true;
    }

    public boolean canRetry() {
        return overallStatus == NotificationDeliveryStatus.FAILED && attemptCount <= maxRetries;
    }

    public boolean hasPendingExternal() {
        return channelStatuses.entrySet().stream()
                .anyMatch(e -> e.getKey() != NotificationChannel.PORTAL_INBOX
                        && e.getValue() == NotificationDeliveryStatus.PENDING);
    }

    private void recomputeOverallStatus() {
        boolean anyFailed = false;
        boolean anyPending = false;
        boolean anyExternalSent = false;
        for (Map.Entry<NotificationChannel, NotificationDeliveryStatus> entry : channelStatuses.entrySet()) {
            if (entry.getKey() == NotificationChannel.PORTAL_INBOX) {
                continue;
            }
            switch (entry.getValue()) {
                case FAILED -> anyFailed = true;
                case PENDING -> anyPending = true;
                case SENT -> anyExternalSent = true;
                case SUPPRESSED, PORTAL_ONLY -> { }
            }
        }
        if (anyFailed) {
            overallStatus = NotificationDeliveryStatus.FAILED;
        } else if (anyPending) {
            overallStatus = NotificationDeliveryStatus.PENDING;
        } else if (anyExternalSent) {
            overallStatus = NotificationDeliveryStatus.SENT;
        } else {
            overallStatus = NotificationDeliveryStatus.PORTAL_ONLY;
        }
    }

    public String getNotificationId() { return notificationId; }
    public String getEventId() { return eventId; }
    public String getPatientId() { return patientId; }
    public NotificationType getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Map<NotificationChannel, NotificationDeliveryStatus> getChannelStatuses() { return Map.copyOf(channelStatuses); }
    public NotificationDeliveryStatus getOverallStatus() { return overallStatus; }
    public int getAttemptCount() { return attemptCount; }
    public int getMaxRetries() { return maxRetries; }
    public boolean isMissingContactChannel() { return missingContactChannel; }
    public boolean isRead() { return read; }
    public String getLinkedAppointmentId() { return linkedAppointmentId; }
    public String getLinkedReportId() { return linkedReportId; }
    public String getLinkedExecutionId() { return linkedExecutionId; }
    public Instant getScheduledFor() { return scheduledFor; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public String getLastError() { return lastError; }

    public NotificationDTO toDTO() {
        return new NotificationDTO(
                notificationId, eventId, patientId, type, title, message,
                Map.copyOf(channelStatuses), overallStatus, attemptCount, maxRetries,
                missingContactChannel, read, linkedAppointmentId, linkedReportId,
                linkedExecutionId, scheduledFor, createdAt, deliveredAt, lastError);
    }
}
