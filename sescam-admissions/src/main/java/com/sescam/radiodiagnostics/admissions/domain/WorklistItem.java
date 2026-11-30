package com.sescam.radiodiagnostics.admissions.domain;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatusChangeDTO;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Canonical operational worklist projection synchronized with one booking. */
public class WorklistItem {
    private final String worklistId;
    private final String bookingId;
    private final String orderId;
    private final String patientId;
    private String resourceId;
    private String modality;
    private LocalDateTime scheduledStart;
    private LocalDateTime scheduledEnd;
    private BookingStatus bookingStatus;
    private WorklistStatus operationalStatus;
    private long version;
    private long bookingVersion;
    private final List<WorklistStatusChangeDTO> history = new ArrayList<>();

    /** Compatibility constructor used by the existing booking and patient-appointment services. */
    public WorklistItem(String worklistId, String bookingId, String orderId, String patientId,
                        String resourceId, String modality, LocalDateTime scheduledStart,
                        LocalDateTime scheduledEnd, BookingStatus status) {
        this(worklistId, bookingId, orderId, patientId, resourceId, modality, scheduledStart, scheduledEnd,
                status, status == BookingStatus.EXECUTED ? WorklistStatus.COMPLETED : WorklistStatus.SCHEDULED,
                1L, 0L, List.of());
    }

    public WorklistItem(String worklistId, String bookingId, String orderId, String patientId,
                        String resourceId, String modality, LocalDateTime scheduledStart,
                        LocalDateTime scheduledEnd, BookingStatus bookingStatus, WorklistStatus operationalStatus,
                        long version, long bookingVersion, List<WorklistStatusChangeDTO> history) {
        this.worklistId = Objects.requireNonNull(worklistId);
        this.bookingId = Objects.requireNonNull(bookingId);
        this.orderId = Objects.requireNonNull(orderId);
        this.patientId = Objects.requireNonNull(patientId);
        this.resourceId = Objects.requireNonNull(resourceId);
        this.modality = Objects.requireNonNull(modality);
        this.scheduledStart = Objects.requireNonNull(scheduledStart);
        this.scheduledEnd = Objects.requireNonNull(scheduledEnd);
        this.bookingStatus = Objects.requireNonNull(bookingStatus);
        this.operationalStatus = Objects.requireNonNull(operationalStatus);
        this.version = version;
        this.bookingVersion = bookingVersion;
        if (history != null) this.history.addAll(history);
    }

    public static WorklistItem forBooking(Booking booking) {
        WorklistStatus initial = booking.getStatus() == BookingStatus.EXECUTED
                ? WorklistStatus.COMPLETED : WorklistStatus.SCHEDULED;
        return new WorklistItem("WL-" + booking.getBookingId(), booking.getBookingId(), booking.getOrderId(),
                booking.getPatientId(), booking.getResourceId(), booking.getModality(), booking.getScheduledStart(),
                booking.getScheduledEnd(), booking.getStatus(), initial, 1L, booking.getVersion(), List.of());
    }

    /** Refresh booking-derived data and advance the worklist revision when the booking changed. */
    public synchronized boolean synchronize(Booking booking, Instant changedAt) {
        boolean bookingChanged = booking.getVersion() != bookingVersion
                || !Objects.equals(resourceId, booking.getResourceId())
                || !Objects.equals(modality, booking.getModality())
                || !Objects.equals(scheduledStart, booking.getScheduledStart())
                || !Objects.equals(scheduledEnd, booking.getScheduledEnd())
                || bookingStatus != booking.getStatus();
        if (!bookingChanged) return false;

        this.resourceId = booking.getResourceId();
        this.modality = booking.getModality();
        this.scheduledStart = booking.getScheduledStart();
        this.scheduledEnd = booking.getScheduledEnd();
        this.bookingStatus = booking.getStatus();
        this.bookingVersion = booking.getVersion();
        if (bookingStatus == BookingStatus.EXECUTED && operationalStatus != WorklistStatus.COMPLETED) {
            WorklistStatus previous = operationalStatus;
            operationalStatus = WorklistStatus.COMPLETED;
            history.add(new WorklistStatusChangeDTO(previous, operationalStatus, "SYSTEM", "Execution recorded", changedAt));
        }
        version++;
        return true;
    }

    public synchronized void updateStatus(WorklistStatus requested, long expectedVersion,
                                          String actorId, String reason, Instant changedAt) {
        if (version != expectedVersion) throw new IllegalStateException("STALE_WORKLIST_DATA");
        if (!isAllowed(operationalStatus, requested)) throw new IllegalArgumentException("INVALID_STATUS_TRANSITION");
        WorklistStatus previous = operationalStatus;
        operationalStatus = requested;
        version++;
        history.add(new WorklistStatusChangeDTO(previous, requested, actorId,
                reason == null || reason.isBlank() ? null : reason.trim(), changedAt));
    }

    public static boolean isAllowed(WorklistStatus from, WorklistStatus to) {
        if (to == null || from == to || from == WorklistStatus.COMPLETED) return false;
        return switch (from) {
            case SCHEDULED -> to == WorklistStatus.ARRIVED || to == WorklistStatus.EXCEPTION;
            case ARRIVED -> to == WorklistStatus.IN_PROGRESS || to == WorklistStatus.EXCEPTION;
            case IN_PROGRESS -> to == WorklistStatus.COMPLETED || to == WorklistStatus.EXCEPTION;
            case EXCEPTION -> to == WorklistStatus.ARRIVED || to == WorklistStatus.IN_PROGRESS
                    || to == WorklistStatus.COMPLETED;
            case COMPLETED -> false;
        };
    }

    public boolean isActive() {
        return bookingStatus != BookingStatus.CANCELLED && bookingStatus != BookingStatus.PENDING;
    }

    public String getWorklistId() { return worklistId; }
    public String getBookingId() { return bookingId; }
    public String getOrderId() { return orderId; }
    public String getPatientId() { return patientId; }
    public synchronized String getResourceId() { return resourceId; }
    public synchronized String getModality() { return modality; }
    public synchronized LocalDateTime getScheduledStart() { return scheduledStart; }
    public synchronized LocalDateTime getScheduledEnd() { return scheduledEnd; }
    public synchronized BookingStatus getBookingStatus() { return bookingStatus; }
    public synchronized WorklistStatus getOperationalStatus() { return operationalStatus; }
    public synchronized long getVersion() { return version; }

    public synchronized WorklistItemDTO toDTO() {
        return new WorklistItemDTO(worklistId, bookingId, orderId, patientId, resourceId, modality,
                scheduledStart, scheduledEnd, bookingStatus, operationalStatus, version, List.copyOf(history));
    }
}
