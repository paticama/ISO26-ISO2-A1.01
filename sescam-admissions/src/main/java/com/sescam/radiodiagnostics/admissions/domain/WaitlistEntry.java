package com.sescam.radiodiagnostics.admissions.domain;

import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistException;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Waitlist entry aggregate (UC-AAD-03): one pending examination request waiting to be booked.
 *
 * <p>State machine (see uc-aad-03-class-design):
 * <pre>
 *   WAITING ----confirm----------> CONFIRMED ----transferToBooking----> TRANSFERRED_TO_BOOKING
 *   INCOMPLETE --correctPriority--> WAITING
 *   WAITING / CONFIRMED / INCOMPLETE ----remove----> REMOVED
 * </pre>
 * Every change checks the version the client saw (optimistic locking) and adds one to it.
 * Refusals are thrown as {@link WaitlistException} with an explicit code; the service audits them.
 */
public class WaitlistEntry {

    private final String entryId;
    private final String orderId;
    private final String patientId;
    private final String examTypeCode;
    private final String examTypeName;
    private final String modality;
    /** Priority given by the physician in the order; null if the order had none (A2). */
    private final PriorityLevel originalPriority;
    /** When the examination was requested: the waiting time counts from here. */
    private final Instant requestedAt;
    private PriorityLevel priority;
    private WaitlistStatus status;
    private long version;
    private final List<PriorityCorrection> corrections = new ArrayList<>();

    private WaitlistEntry(String entryId, PendingExamRequestDTO request) {
        this.entryId = Objects.requireNonNull(entryId);
        this.orderId = Objects.requireNonNull(request.orderId());
        this.patientId = Objects.requireNonNull(request.patientId());
        this.examTypeCode = Objects.requireNonNull(request.examTypeCode());
        this.examTypeName = request.examTypeName();
        this.modality = request.modality();
        this.originalPriority = request.priority();
        this.requestedAt = Objects.requireNonNull(request.orderedAt());
        this.priority = request.priority();
        // A2: without priority data the entry is marked incomplete and cannot be promoted.
        this.status = request.priority() == null ? WaitlistStatus.INCOMPLETE : WaitlistStatus.WAITING;
        this.version = 1L;
    }

    /** Copy constructor used by {@link #copy()}. PriorityCorrection is immutable, so copying the list is enough. */
    private WaitlistEntry(WaitlistEntry other) {
        this.entryId = other.entryId;
        this.orderId = other.orderId;
        this.patientId = other.patientId;
        this.examTypeCode = other.examTypeCode;
        this.examTypeName = other.examTypeName;
        this.modality = other.modality;
        this.originalPriority = other.originalPriority;
        this.requestedAt = other.requestedAt;
        this.priority = other.priority;
        this.status = other.status;
        this.version = other.version;
        this.corrections.addAll(other.corrections);
    }

    /** Step 2: creates the entry for a valid pending request (WAITING, or INCOMPLETE when it has no priority). */
    public static WaitlistEntry fromPendingRequest(String entryId, PendingExamRequestDTO request) {
        return new WaitlistEntry(entryId, Objects.requireNonNull(request));
    }

    /**
     * Independent copy of this entry. The service applies a change to a copy, audits it and only then saves the
     * copy, so the stored entry never shows a change that has not been audited (NFR-11).
     */
    public WaitlistEntry copy() {
        return new WaitlistEntry(this);
    }

    /** Step 4: Admissions Staff confirm the entry after reviewing its priority and queue position. */
    public void confirm(long expectedVersion) {
        requireNotIncomplete("confirmed");
        requireStatus(WaitlistStatus.WAITING, "confirmed");
        requireVersion(expectedVersion);
        status = WaitlistStatus.CONFIRMED;
        version++;
    }

    /**
     * A3: authorized priority correction. The previous value, new value, reason, actor and time are stored.
     * An INCOMPLETE entry becomes WAITING because it now has priority data; other states keep their state.
     */
    public void correctPriority(PriorityLevel newPriority, String reason, long expectedVersion,
                                String actorId, Instant now) {
        if (newPriority == null || reason == null || reason.isBlank()) {
            throw new WaitlistException(WaitlistErrorCode.INVALID_WAITLIST_DATA,
                    "A priority correction needs the new priority and a reason.");
        }
        requireActive("corrected");
        requireVersion(expectedVersion);
        if (newPriority == priority) {
            throw new WaitlistException(WaitlistErrorCode.INVALID_WAITLIST_DATA,
                    "The new priority must be different from the current priority (" + priority + ").");
        }
        corrections.add(new PriorityCorrection(priority, newPriority, reason.trim(), actorId, now));
        priority = newPriority;
        if (status == WaitlistStatus.INCOMPLETE) {
            status = WaitlistStatus.WAITING;
        }
        version++;
    }

    /** Auditable removal (postcondition 2): any active entry can be removed; the service checks the reason. */
    public void remove(long expectedVersion) {
        requireActive("removed");
        requireVersion(expectedVersion);
        status = WaitlistStatus.REMOVED;
        version++;
    }

    /**
     * Step 6: checks that the entry can go to booking, without changing it: it must have priority (A2), be
     * CONFIRMED and have the expected version. The service calls it before checking capacity (A4).
     */
    public void requireTransferable(long expectedVersion) {
        requireNotIncomplete("transferred to booking");
        requireStatus(WaitlistStatus.CONFIRMED, "transferred to booking");
        requireVersion(expectedVersion);
    }

    /** Step 7: the entry leaves the queue and goes to booking. Capacity is checked by the service (A4). */
    public void transferToBooking(long expectedVersion) {
        requireTransferable(expectedVersion);
        status = WaitlistStatus.TRANSFERRED_TO_BOOKING;
        version++;
    }

    /** Active = still in the waitlist (WAITING, CONFIRMED or INCOMPLETE). */
    public boolean isActive() {
        return status == WaitlistStatus.WAITING || status == WaitlistStatus.CONFIRMED
                || status == WaitlistStatus.INCOMPLETE;
    }

    /** Queued = active and with priority, so it has a queue position (WAITING or CONFIRMED). */
    public boolean isQueued() {
        return status == WaitlistStatus.WAITING || status == WaitlistStatus.CONFIRMED;
    }

    private void requireNotIncomplete(String action) {
        if (status == WaitlistStatus.INCOMPLETE) {
            throw new WaitlistException(WaitlistErrorCode.MISSING_PRIORITY,
                    "Entry '" + entryId + "' has no priority and cannot be " + action + ". Correct the priority first.");
        }
    }

    private void requireStatus(WaitlistStatus expected, String action) {
        if (status != expected) {
            throw new WaitlistException(WaitlistErrorCode.INVALID_REQUEST_STATE,
                    "Entry '" + entryId + "' is " + status + " and cannot be " + action + ".");
        }
    }

    private void requireActive(String action) {
        if (!isActive()) {
            throw new WaitlistException(WaitlistErrorCode.INVALID_REQUEST_STATE,
                    "Entry '" + entryId + "' is " + status + " and cannot be " + action + ".");
        }
    }

    private void requireVersion(long expectedVersion) {
        if (expectedVersion != version) {
            throw new WaitlistException(WaitlistErrorCode.INVALID_REQUEST_STATE,
                    "Entry '" + entryId + "' was changed by someone else. Reload the waitlist.");
        }
    }

    /** @param queuePosition position computed by WaitlistOrdering, or null when the entry is not queued */
    public WaitlistEntryDTO toDTO(Integer queuePosition) {
        return new WaitlistEntryDTO(entryId, orderId, patientId, examTypeCode, examTypeName, modality,
                priority, originalPriority, requestedAt, status, isQueued() ? queuePosition : null, version,
                corrections.stream().map(PriorityCorrection::toDTO).toList());
    }

    public String getEntryId() {
        return entryId;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getExamTypeCode() {
        return examTypeCode;
    }

    public String getModality() {
        return modality;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public WaitlistStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }
}
