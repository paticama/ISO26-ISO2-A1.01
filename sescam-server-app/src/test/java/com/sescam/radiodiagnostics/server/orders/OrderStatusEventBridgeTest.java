package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingChangedEvent;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.common.diagnostics.ProcedureExecutionEvent;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAvailabilityEvent;
import com.sescam.radiodiagnostics.common.orders.OrderStatusSync;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class OrderStatusEventBridgeTest {

    private static final Instant AT = Instant.parse("2026-12-01T09:00:00Z");
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 10, 8, 30);

    private final OrderStatusSync sync = mock(OrderStatusSync.class);
    private final OrderStatusEventBridge bridge = new OrderStatusEventBridge(sync);

    private static BookingChangedEvent booking(String orderId, BookingStatus status) {
        return new BookingChangedEvent("BK-1", orderId, "PAT-1", "SLOT-1", status, START, AT);
    }

    @Test
    void bookedRescheduledAndConfirmedAssignTheAppointment() {
        bridge.onBookingChanged(booking("ORD-1", BookingStatus.BOOKED));
        bridge.onBookingChanged(booking("ORD-2", BookingStatus.RESCHEDULED));
        bridge.onBookingChanged(booking("ORD-3", BookingStatus.CONFIRMED));

        verify(sync).onAppointmentAssigned("ORD-1", "BK-1", "SLOT-1", START, AT);
        verify(sync).onAppointmentAssigned("ORD-2", "BK-1", "SLOT-1", START, AT);
        verify(sync).onAppointmentAssigned("ORD-3", "BK-1", "SLOT-1", START, AT);
    }

    @Test
    void cancelledReleasesTheAppointment() {
        bridge.onBookingChanged(booking("ORD-1", BookingStatus.CANCELLED));

        verify(sync).onAppointmentReleased("ORD-1", "BK-1", AT);
    }

    @Test
    void pendingExecutedAndIncompleteEventsAreIgnored() {
        bridge.onBookingChanged(booking("ORD-1", BookingStatus.PENDING));
        bridge.onBookingChanged(booking("ORD-1", BookingStatus.EXECUTED));
        bridge.onBookingChanged(booking(null, BookingStatus.BOOKED));
        bridge.onBookingChanged(booking("ORD-1", null));
        bridge.onBookingChanged(null);

        verifyNoInteractions(sync);
    }

    @Test
    void executionEventsCarryWhetherTheProcedureWasCompleted() {
        bridge.onExecutionRecorded(new ProcedureExecutionEvent("EX-1", "ORD-1", "PAT-1",
                ExecutionStatus.EXECUTED_PENDING_REPORT, null, AT));
        bridge.onExecutionRecorded(new ProcedureExecutionEvent("EX-2", "ORD-2", "PAT-1",
                ExecutionStatus.INCOMPLETE_INCIDENT, "Claustrophobia", AT));
        bridge.onExecutionRecorded(new ProcedureExecutionEvent("EX-3", null, "PAT-1",
                ExecutionStatus.EXECUTED_PENDING_REPORT, null, AT));
        bridge.onExecutionRecorded(null);

        verify(sync).onProcedureExecuted("ORD-1", true, null, AT);
        verify(sync).onProcedureExecuted("ORD-2", false, "Claustrophobia", AT);
    }

    @Test
    void onlyTheFirstReportMarksTheOrderAsReported() {
        bridge.onReportAvailable(new ReportAvailabilityEvent("REP-1", "EX-1", "ORD-1", "PAT-1", false, false, AT));
        bridge.onReportAvailable(new ReportAvailabilityEvent("REP-2", "EX-1", "ORD-2", "PAT-1", false, true, AT));
        bridge.onReportAvailable(new ReportAvailabilityEvent("REP-3", "EX-1", null, "PAT-1", false, false, AT));
        bridge.onReportAvailable(null);

        verify(sync).onReportAvailable("ORD-1", AT);
        verify(sync, never()).onReportAvailable("ORD-2", AT);
    }

    @Test
    void aFailureInOrdersNeverBreaksThePublisher() {
        doThrow(new IllegalStateException("boom")).when(sync)
                .onAppointmentAssigned(anyString(), anyString(), anyString(), any(), any());
        doThrow(new IllegalStateException("boom")).when(sync)
                .onProcedureExecuted(anyString(), anyBoolean(), any(), any());
        doThrow(new IllegalStateException("boom")).when(sync).onReportAvailable(anyString(), any());

        assertThatCode(() -> {
            bridge.onBookingChanged(booking("ORD-1", BookingStatus.BOOKED));
            bridge.onExecutionRecorded(new ProcedureExecutionEvent("EX-1", "ORD-1", "PAT-1",
                    ExecutionStatus.EXECUTED_PENDING_REPORT, null, AT));
            bridge.onReportAvailable(new ReportAvailabilityEvent("REP-1", "EX-1", "ORD-1", "PAT-1", false, false, AT));
        }).doesNotThrowAnyException();
    }
}
