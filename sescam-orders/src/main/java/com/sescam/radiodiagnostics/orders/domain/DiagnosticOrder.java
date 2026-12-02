package com.sescam.radiodiagnostics.orders.domain;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.AssignedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.ConsentAndPreparationDTO;
import com.sescam.radiodiagnostics.common.orders.OrderHistoryEntryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Entity of C4: a diagnostic procedure order (UC-PHY-01). The examination data needed to read the order later (name,
 * modality, consent attachment) is copied at order time, so a later change of the catalogue does not rewrite history.
 *
 * <p>UC-PHY-03: priority and clinical details can change, and the order can be cancelled, while it has not been
 * executed ({@link #isModifiable()}). Admissions and diagnostics move its status through their events. Every change
 * adds a history entry and raises the version.
 */
public class DiagnosticOrder {

    private final String id;
    private final String orderNumber;
    private final String patientId;
    private final String examTypeCode;
    private final String examTypeName;
    private final ModalityType modality;
    private String clinicalIndication;
    private String clinicalJustification;
    private static final Set<OrderStatus> MODIFIABLE = EnumSet.of(OrderStatus.PENDING_SCHEDULING, OrderStatus.SCHEDULED);

    private PriorityLevel priority;
    private final boolean requiresContrast;
    private final ConsentAndPreparationDTO consent;
    private final boolean overrideApproved;
    private final String overrideJustification;
    private final String orderedBy;
    private final Instant orderedAt;
    private OrderStatus status;
    private long version;
    private AssignedAppointmentDTO appointment;
    private String cancellationReason;
    private final List<OrderHistoryEntryDTO> history = new ArrayList<>();

    /** Creates a new order in {@link OrderStatus#PENDING_SCHEDULING} status, version 1. */
    public DiagnosticOrder(String id, String orderNumber, String patientId,
                           String examTypeCode, String examTypeName, ModalityType modality,
                           String clinicalIndication, String clinicalJustification, PriorityLevel priority,
                           boolean requiresContrast, ConsentAndPreparationDTO consent,
                           String overrideJustification, String orderedBy, Instant orderedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.orderNumber = Objects.requireNonNull(orderNumber, "orderNumber");
        this.patientId = Objects.requireNonNull(patientId, "patientId");
        this.examTypeCode = Objects.requireNonNull(examTypeCode, "examTypeCode");
        this.examTypeName = examTypeName;
        this.modality = modality;
        this.clinicalIndication = Objects.requireNonNull(clinicalIndication, "clinicalIndication");
        this.clinicalJustification = Objects.requireNonNull(clinicalJustification, "clinicalJustification");
        this.priority = Objects.requireNonNull(priority, "priority");
        this.requiresContrast = requiresContrast;
        this.consent = consent;
        this.overrideJustification = overrideJustification == null || overrideJustification.isBlank()
                ? null : overrideJustification.trim();
        this.overrideApproved = this.overrideJustification != null;
        this.orderedBy = Objects.requireNonNull(orderedBy, "orderedBy");
        this.orderedAt = Objects.requireNonNull(orderedAt, "orderedAt");
        this.status = OrderStatus.PENDING_SCHEDULING;
        this.version = 1L;
        this.history.add(new OrderHistoryEntryDTO(orderedAt, "CREATED", null, status, orderedBy,
                this.overrideApproved ? "Created with a safety override" : null));
    }

    /** 3a: the order has not been executed, reported or cancelled. */
    public boolean isModifiable() {
        return MODIFIABLE.contains(status);
    }

    /**
     * The fields that {@link #modify} would change, without changing anything. Null or blank values keep the
     * current one.
     */
    public List<String> changesFor(PriorityLevel newPriority, String newIndication, String newJustification) {
        List<String> changed = new ArrayList<>();
        if (newPriority != null && newPriority != priority) {
            changed.add("priority " + priority + " -> " + newPriority);
        }
        if (!isBlank(newIndication) && !newIndication.trim().equals(clinicalIndication)) {
            changed.add("clinicalIndication");
        }
        if (!isBlank(newJustification) && !newJustification.trim().equals(clinicalJustification)) {
            changed.add("clinicalJustification");
        }
        return changed;
    }

    /**
     * 3a: changes priority and clinical details. Null or blank values keep the current one.
     *
     * @return the fields that changed; empty when nothing changed (the order is untouched)
     */
    public List<String> modify(PriorityLevel newPriority, String newIndication, String newJustification,
                               String reason, String actorId, Instant at) {
        requireModifiable();
        List<String> changed = changesFor(newPriority, newIndication, newJustification);
        if (changed.isEmpty()) {
            return changed;
        }
        if (newPriority != null) {
            priority = newPriority;
        }
        if (!isBlank(newIndication)) {
            clinicalIndication = newIndication.trim();
        }
        if (!isBlank(newJustification)) {
            clinicalJustification = newJustification.trim();
        }
        record(at, "MODIFIED", status, actorId, String.join(", ", changed) + ". Reason: " + reason);
        return changed;
    }

    /** 3a: cancels the order; the appointment, if any, must already be released by admissions. */
    public void cancel(String reason, String actorId, Instant at) {
        requireModifiable();
        cancellationReason = Objects.requireNonNull(reason, "reason").trim();
        appointment = null;
        record(at, "CANCELLED", OrderStatus.CANCELLED, actorId, "Reason: " + cancellationReason);
    }

    /** Booking created, rescheduled or confirmed in C5. Ignored unless the order is waiting for or has a slot. */
    public boolean assignAppointment(String bookingId, String slotId, LocalDateTime scheduledStart, Instant at) {
        if (!isModifiable() && status != OrderStatus.INCOMPLETE_INCIDENT) {
            return false;
        }
        AssignedAppointmentDTO next = new AssignedAppointmentDTO(bookingId, slotId, scheduledStart);
        if (next.equals(appointment) && status == OrderStatus.SCHEDULED) {
            return false;
        }
        appointment = next;
        record(at, "APPOINTMENT_ASSIGNED", OrderStatus.SCHEDULED, null,
                "Booking " + bookingId + ", slot " + slotId + " at " + scheduledStart);
        return true;
    }

    /** Booking cancelled in C5: back to waiting for a slot. Ignored unless it is the order's current booking. */
    public boolean releaseAppointment(String bookingId, Instant at) {
        if (status != OrderStatus.SCHEDULED || appointment == null || !appointment.bookingId().equals(bookingId)) {
            return false;
        }
        appointment = null;
        record(at, "APPOINTMENT_RELEASED", OrderStatus.PENDING_SCHEDULING, null, "Booking " + bookingId + " cancelled");
        return true;
    }

    /** Execution recorded in C7 (UC-PHY-05). Ignored for cancelled or already executed orders. */
    public boolean recordExecution(boolean completed, String detail, Instant at) {
        if (!isModifiable() && status != OrderStatus.INCOMPLETE_INCIDENT) {
            return false;
        }
        if (completed) {
            record(at, "EXECUTED", OrderStatus.EXECUTED_PENDING_REPORT, null, detail);
        } else {
            appointment = null;
            record(at, "INCOMPLETE_INCIDENT", OrderStatus.INCOMPLETE_INCIDENT, null, detail);
        }
        return true;
    }

    /** Report finalized in C7 (UC-PHY-04). Ignored unless the order was executed. */
    public boolean recordReport(Instant at) {
        if (status != OrderStatus.EXECUTED_PENDING_REPORT) {
            return false;
        }
        record(at, "REPORTED", OrderStatus.REPORTED, null, null);
        return true;
    }

    public OrderTrackingDTO toTrackingDTO() {
        return new OrderTrackingDTO(toDTO(), appointment, history, isModifiable());
    }

    private void requireModifiable() {
        if (!isModifiable()) {
            throw new IllegalStateException("Order " + orderNumber + " is " + status + " and cannot change.");
        }
    }

    private void record(Instant at, String event, OrderStatus to, String actorId, String detail) {
        history.add(new OrderHistoryEntryDTO(Objects.requireNonNull(at, "at"), event, status, to, actorId, detail));
        status = to;
        version++;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public OrderResponseDTO toDTO() {
        return new OrderResponseDTO(id, orderNumber, patientId, examTypeCode, examTypeName, modality,
                clinicalIndication, clinicalJustification, priority, status, requiresContrast, consent,
                overrideApproved, overrideJustification, orderedBy, orderedAt, version);
    }

    public String getId() {
        return id;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getExamTypeCode() {
        return examTypeCode;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public boolean isRequiresContrast() {
        return requiresContrast;
    }

    public boolean isOverrideApproved() {
        return overrideApproved;
    }

    public String getOverrideJustification() {
        return overrideJustification;
    }

    public String getOrderedBy() {
        return orderedBy;
    }

    public Instant getOrderedAt() {
        return orderedAt;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public ModalityType getModality() {
        return modality;
    }

    public String getClinicalIndication() {
        return clinicalIndication;
    }

    public String getClinicalJustification() {
        return clinicalJustification;
    }

    public AssignedAppointmentDTO getAppointment() {
        return appointment;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public List<OrderHistoryEntryDTO> getHistory() {
        return List.copyOf(history);
    }
}
