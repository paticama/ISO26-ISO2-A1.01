package com.sescam.radiodiagnostics.common.communication;

import com.sescam.radiodiagnostics.common.admissions.BookingChangedEvent;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAvailabilityEvent;

import java.time.Instant;
import java.util.List;

/**
 * Public service contract for C8 (sescam-communication) realizing UC-PAT-03: Notify Patient.
 */
public interface NotificationService {

    /**
     * Processes a booking lifecycle event (booked, rescheduled, cancelled), dispatches the immediate
     * appointment notice, and schedules or suppresses appointment reminders and preparation instructions.
     */
    NotificationDTO handleBookingChanged(BookingChangedEvent event, String examTypeCode, String location);

    /**
     * Processes a report-availability event emitted when a diagnostic report is finalized or amended.
     * Never sends notices for drafts and never includes clinical findings in external messages.
     */
    NotificationDTO handleReportAvailable(ReportAvailabilityEvent event);

    /**
     * Evaluates and dispatches appointment reminders and preparation instructions due at or before {@code asOf}.
     */
    List<NotificationDTO> processDueReminders(Instant asOf);

    /**
     * Retries failed external deliveries that have not exhausted the configured retry policy.
     */
    List<NotificationDTO> retryFailedNotifications(Instant asOf);

    /**
     * Lists portal inbox notifications for a patient (newest first).
     */
    List<NotificationDTO> listPatientInbox(String patientId, String actorId, String actorRole);

    /**
     * Retrieves a single notification from the patient portal inbox.
     */
    NotificationDTO getNotification(String notificationId, String actorId, String actorRole);

    /**
     * Marks a portal notification as read by its owning patient.
     */
    NotificationDTO markAsRead(String notificationId, String actorId, String actorRole);

    /**
     * Lists notifications flagged with missing external contact channels (A4) for Admissions follow-up.
     */
    List<NotificationDTO> listChannelIssues(String actorId, String actorRole);
}
