package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.ExecutionOutcomeListener;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * C5 (sescam-admissions) realization of {@link ExecutionOutcomeListener} (UC-PHY-05 / ADR-014).
 *
 * <p>Follows the audit-before-persist rule (NFR-11): every booking transition is audited before saving,
 * and a compensating {@code ..._FAILED} entry is recorded if persisting the state change fails.
 */
public class ExecutionOutcomeListenerImpl implements ExecutionOutcomeListener {

    static final String SYSTEM_ACTOR = "diagnostics-system";

    private final BookingRepository bookingRepository;
    private final WorklistRepository worklistRepository;
    private final PendingOrderGateway pendingOrderGateway;
    private final AuditService auditService;
    private final Clock clock;

    public ExecutionOutcomeListenerImpl(BookingRepository bookingRepository,
                                        WorklistRepository worklistRepository,
                                        PendingOrderGateway pendingOrderGateway,
                                        AuditService auditService) {
        this(bookingRepository, worklistRepository, pendingOrderGateway, auditService, Clock.systemUTC());
    }

    public ExecutionOutcomeListenerImpl(BookingRepository bookingRepository,
                                        WorklistRepository worklistRepository,
                                        PendingOrderGateway pendingOrderGateway,
                                        AuditService auditService,
                                        Clock clock) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
        this.worklistRepository = Objects.requireNonNull(worklistRepository, "worklistRepository must not be null");
        this.pendingOrderGateway = Objects.requireNonNull(pendingOrderGateway, "pendingOrderGateway must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public synchronized void bookingExecuted(String orderId, String executionId, Instant occurredAt) {
        if (orderId == null || orderId.isBlank()) {
            return;
        }
        String trimmedOrderId = orderId.trim();
        Instant at = occurredAt != null ? occurredAt : clock.instant();
        Booking activeBooking = findActiveBooking(trimmedOrderId);
        if (activeBooking == null) {
            return;
        }

        String bookingId = activeBooking.getBookingId();
        String previousStatus = activeBooking.getStatus().name();
        boolean audited = false;
        try {
            auditService.recordEvent(new AuditEventDTO(
                    "BOOKING_EXECUTED",
                    SYSTEM_ACTOR,
                    bookingId,
                    previousStatus,
                    BookingStatus.EXECUTED.name(),
                    "Execution " + executionId + " completed for order " + trimmedOrderId,
                    at
            ));
            audited = true;
            activeBooking.markExecuted(SYSTEM_ACTOR, at);
            bookingRepository.save(activeBooking);
            worklistRepository.remove(bookingId);
        } catch (RuntimeException ex) {
            if (audited) {
                auditCompensating("BOOKING_EXECUTION_FAILED", bookingId,
                        "Booking " + bookingId + " for order " + trimmedOrderId
                                + " could not be persisted as EXECUTED after audit: " + ex.getClass().getSimpleName(),
                        at);
            }
            throw ex;
        }
    }

    @Override
    public synchronized void bookingAborted(String orderId, String executionId, String reason, Instant occurredAt) {
        if (orderId == null || orderId.isBlank()) {
            return;
        }
        String trimmedOrderId = orderId.trim();
        Instant at = occurredAt != null ? occurredAt : clock.instant();
        String cancelReason = reason != null && !reason.isBlank()
                ? "Procedure aborted: " + reason.trim()
                : "Procedure aborted due to clinical/operational incident";
        Booking activeBooking = findActiveBooking(trimmedOrderId);

        boolean audited = false;
        String bookingId = activeBooking != null ? activeBooking.getBookingId() : null;
        try {
            if (activeBooking != null) {
                auditService.recordEvent(new AuditEventDTO(
                        "BOOKING_CANCELLED",
                        SYSTEM_ACTOR,
                        bookingId,
                        activeBooking.getStatus().name(),
                        BookingStatus.CANCELLED.name(),
                        cancelReason + " (execution " + executionId + ")",
                        at
                ));
            }
            auditService.recordEvent(new AuditEventDTO(
                    "BOOKING_RESCHEDULE_REQUESTED",
                    SYSTEM_ACTOR,
                    trimmedOrderId,
                    null,
                    null,
                    "Aborted execution " + executionId + " returned order " + trimmedOrderId
                            + " to Admissions for rescheduling",
                    at
            ));
            audited = true;

            if (activeBooking != null) {
                activeBooking.cancel(cancelReason, SYSTEM_ACTOR, at);
                bookingRepository.save(activeBooking);
                worklistRepository.remove(bookingId);
            }
            pendingOrderGateway.markOrderPending(trimmedOrderId);
        } catch (RuntimeException ex) {
            if (audited) {
                auditCompensating("BOOKING_ABORT_SYNC_FAILED", bookingId != null ? bookingId : trimmedOrderId,
                        "Aborted execution " + executionId + " for order " + trimmedOrderId
                                + " could not be persisted after audit: " + ex.getClass().getSimpleName(),
                        at);
            }
            throw ex;
        }
    }

    private Booking findActiveBooking(String orderId) {
        return bookingRepository.findAll().stream()
                .filter(b -> !b.isFinal() && orderId.equals(b.getOrderId()))
                .findFirst()
                .orElse(null);
    }

    private void auditCompensating(String action, String resourceKey, String details, Instant at) {
        try {
            auditService.recordEvent(new AuditEventDTO(action, SYSTEM_ACTOR, resourceKey, null, null, details, at));
        } catch (RuntimeException ignored) {
            // Best-effort compensating audit must not mask the original persistence error
        }
    }
}
