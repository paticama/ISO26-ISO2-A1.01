package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.common.communication.NotificationType;
import com.sescam.radiodiagnostics.communication.domain.NotificationTemplate;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public class InMemoryNotificationTemplateRepository implements NotificationTemplateRepository {

    private final Map<NotificationType, NotificationTemplate> templates = new EnumMap<>(NotificationType.class);

    public InMemoryNotificationTemplateRepository() {
        templates.put(NotificationType.APPOINTMENT_BOOKED, new NotificationTemplate(
                NotificationType.APPOINTMENT_BOOKED,
                "Appointment booked for {scheduledStart}",
                "Your diagnostic appointment ({bookingId}) is scheduled for {scheduledStart} at {location}."
        ));
        templates.put(NotificationType.APPOINTMENT_RESCHEDULED, new NotificationTemplate(
                NotificationType.APPOINTMENT_RESCHEDULED,
                "Appointment rescheduled to {scheduledStart}",
                "Your diagnostic appointment ({bookingId}) has been moved to {scheduledStart} at {location}."
        ));
        templates.put(NotificationType.APPOINTMENT_CANCELLED, new NotificationTemplate(
                NotificationType.APPOINTMENT_CANCELLED,
                "Appointment cancelled",
                "Your diagnostic appointment ({bookingId}) previously scheduled for {scheduledStart} has been cancelled."
        ));
        templates.put(NotificationType.APPOINTMENT_REMINDER, new NotificationTemplate(
                NotificationType.APPOINTMENT_REMINDER,
                "Upcoming appointment reminder ({scheduledStart})",
                "Reminder: you have a diagnostic appointment ({bookingId}) on {scheduledStart} at {location}."
        ));
        templates.put(NotificationType.PREPARATION_INSTRUCTIONS, new NotificationTemplate(
                NotificationType.PREPARATION_INSTRUCTIONS,
                "Preparation instructions for {scheduledStart}",
                "Preparation for your appointment ({bookingId}) on {scheduledStart}: {preparation}"
        ));
        templates.put(NotificationType.REPORT_AVAILABLE, new NotificationTemplate(
                NotificationType.REPORT_AVAILABLE,
                "Diagnostic report available",
                "Your {reportKind} is now available in the SESCAM patient portal. Sign in to view it."
        ));
    }

    @Override
    public Optional<NotificationTemplate> findByType(NotificationType type) {
        return Optional.ofNullable(templates.get(type));
    }
}
