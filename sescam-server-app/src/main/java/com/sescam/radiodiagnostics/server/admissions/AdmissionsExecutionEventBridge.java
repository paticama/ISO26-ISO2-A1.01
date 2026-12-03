package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureExecutionEvent;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

/**
 * Subscribes C5 (sescam-admissions) to execution events published by C7 (sescam-diagnostics, UC-PHY-05).
 *
 * <p>When a procedure is completed, its active booking is marked {@code EXECUTED} and removed from the
 * active worklist. When a procedure is aborted with an incident ({@link ProcedureExecutionEvent#requiresRescheduling()}),
 * the active booking is cancelled, the order is returned to pending status for rescheduling, and an audit
 * entry is recorded. Best effort: failures are logged and never break execution recording in C7.
 */
@Component
public class AdmissionsExecutionEventBridge {

    static final String SYSTEM_ACTOR = "diagnostics-system";
    private static final Logger LOG = LoggerFactory.getLogger(AdmissionsExecutionEventBridge.class);

    private final BookingRepository bookingRepository;
    private final WorklistRepository worklistRepository;
    private final PendingOrderGateway pendingOrderGateway;
    private final AuditService auditService;

    public AdmissionsExecutionEventBridge(BookingRepository bookingRepository,
                                            WorklistRepository worklistRepository,
                                            PendingOrderGateway pendingOrderGateway,
                                            AuditService auditService) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
        this.worklistRepository = Objects.requireNonNull(worklistRepository, "worklistRepository must not be null");
        this.pendingOrderGateway = Objects.requireNonNull(pendingOrderGateway, "pendingOrderGateway must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    public void onExecutionRecorded(ProcedureExecutionEvent event) {
        if (event == null || event.orderId() == null || event.orderId().isBlank()) {
            return;
        }
        try {
            String orderId = event.orderId().trim();
            Instant at = event.occurredAt() != null ? event.occurredAt() : Instant.now();
            Booking activeBooking = bookingRepository.findAll().stream()
                    .filter(b -> !b.isFinal() && orderId.equals(b.getOrderId()))
                    .findFirst()
                    .orElse(null);

            if (event.requiresRescheduling()) {
                if (activeBooking != null) {
                    String reason = event.abortReason() != null && !event.abortReason().isBlank()
                            ? "Procedure aborted: " + event.abortReason()
                            : "Procedure aborted due to clinical/operational incident";
                    activeBooking.cancel(reason, SYSTEM_ACTOR, at);
                    bookingRepository.save(activeBooking);
                    worklistRepository.remove(activeBooking.getBookingId());
                }
                pendingOrderGateway.markOrderPending(orderId);
                auditService.recordEvent(new AuditEventDTO(
                        null,
                        SYSTEM_ACTOR,
                        "BOOKING_RESCHEDULE_REQUESTED",
                        "Order",
                        orderId,
                        "Aborted execution " + event.executionId() + " returned order to Admissions for rescheduling",
                        at
                ));
            } else if (activeBooking != null) {
                activeBooking.markExecuted(SYSTEM_ACTOR, at);
                bookingRepository.save(activeBooking);
                worklistRepository.remove(activeBooking.getBookingId());
            }
        } catch (RuntimeException ex) {
            LOG.warn("Admissions booking for order {} not updated after execution event: {}",
                    event.orderId(), ex.toString());
        }
    }
}
