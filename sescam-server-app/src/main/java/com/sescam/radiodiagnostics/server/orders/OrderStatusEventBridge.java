package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingChangedEvent;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureExecutionEvent;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAvailabilityEvent;
import com.sescam.radiodiagnostics.common.orders.OrderStatusSync;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Forwards the booking events of C5 and the execution and report events of C7 to the order status
 * synchronization of C4 (UC-PHY-03, ADR-014). The publishers of those modules call it next to their other
 * subscribers.
 *
 * <p>Best effort: a failure in C4 is logged and never breaks the booking, the execution or the report that raised
 * the event.
 */
@Component
public class OrderStatusEventBridge {

    private static final Logger LOG = LoggerFactory.getLogger(OrderStatusEventBridge.class);

    private final OrderStatusSync orderStatusSync;

    public OrderStatusEventBridge(OrderStatusSync orderStatusSync) {
        this.orderStatusSync = orderStatusSync;
    }

    public void onBookingChanged(BookingChangedEvent event) {
        if (event == null || event.orderId() == null || event.status() == null) {
            return;
        }
        run(() -> {
            switch (event.status()) {
                case BOOKED, RESCHEDULED, CONFIRMED -> orderStatusSync.onAppointmentAssigned(event.orderId(),
                        event.bookingId(), event.slotId(), event.scheduledStart(), event.occurredAt());
                case CANCELLED -> orderStatusSync.onAppointmentReleased(event.orderId(), event.bookingId(),
                        event.occurredAt());
                default -> {
                    // PENDING: nothing assigned yet; EXECUTED: the execution event of C7 carries it
                }
            }
        }, event.orderId());
    }

    public void onExecutionRecorded(ProcedureExecutionEvent event) {
        if (event == null || event.orderId() == null) {
            return;
        }
        run(() -> orderStatusSync.onProcedureExecuted(event.orderId(),
                event.status() == ExecutionStatus.EXECUTED_PENDING_REPORT, event.abortReason(), event.occurredAt()),
                event.orderId());
    }

    public void onReportAvailable(ReportAvailabilityEvent event) {
        if (event == null || event.orderId() == null || event.addendum()) {
            return;
        }
        run(() -> orderStatusSync.onReportAvailable(event.orderId(), event.occurredAt()), event.orderId());
    }

    private static void run(Runnable action, String orderId) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            LOG.warn("Order {} status not synchronized: {}", orderId, ex.toString());
        }
    }
}
