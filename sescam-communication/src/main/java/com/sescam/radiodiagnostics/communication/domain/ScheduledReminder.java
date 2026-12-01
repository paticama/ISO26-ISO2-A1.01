package com.sescam.radiodiagnostics.communication.domain;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Tracks active reminder and preparation-instruction schedules for an appointment booking (A2).
 */
public class ScheduledReminder {

    private final String reminderId;
    private final String bookingId;
    private final String patientId;
    private final String examTypeCode;
    private final String location;
    private final LocalDateTime scheduledStart;
    private final Instant appointmentStartInstant;
    private final Instant reminderDueAt;
    private final Instant preparationDueAt;
    private boolean active;
    private boolean reminderDispatched;
    private boolean preparationDispatched;

    public ScheduledReminder(String reminderId,
                             String bookingId,
                             String patientId,
                             String examTypeCode,
                             String location,
                             LocalDateTime scheduledStart,
                             Instant appointmentStartInstant,
                             Instant reminderDueAt,
                             Instant preparationDueAt) {
        this.reminderId = Objects.requireNonNull(reminderId);
        this.bookingId = Objects.requireNonNull(bookingId);
        this.patientId = Objects.requireNonNull(patientId);
        this.examTypeCode = examTypeCode;
        this.location = location;
        this.scheduledStart = Objects.requireNonNull(scheduledStart);
        this.appointmentStartInstant = Objects.requireNonNull(appointmentStartInstant);
        this.reminderDueAt = Objects.requireNonNull(reminderDueAt);
        this.preparationDueAt = Objects.requireNonNull(preparationDueAt);
        this.active = true;
    }

    public boolean isReminderDue(Instant asOf) {
        return active && !reminderDispatched && !asOf.isBefore(reminderDueAt)
                && asOf.isBefore(appointmentStartInstant);
    }

    public boolean isPreparationDue(Instant asOf) {
        return active && !preparationDispatched && !asOf.isBefore(preparationDueAt)
                && asOf.isBefore(appointmentStartInstant);
    }

    public void markReminderDispatched() {
        this.reminderDispatched = true;
    }

    public void markPreparationDispatched() {
        this.preparationDispatched = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public String getReminderId() { return reminderId; }
    public String getBookingId() { return bookingId; }
    public String getPatientId() { return patientId; }
    public String getExamTypeCode() { return examTypeCode; }
    public String getLocation() { return location; }
    public LocalDateTime getScheduledStart() { return scheduledStart; }
    public Instant getAppointmentStartInstant() { return appointmentStartInstant; }
    public Instant getReminderDueAt() { return reminderDueAt; }
    public Instant getPreparationDueAt() { return preparationDueAt; }
    public boolean isActive() { return active; }
    public boolean isReminderDispatched() { return reminderDispatched; }
    public boolean isPreparationDispatched() { return preparationDispatched; }
}
