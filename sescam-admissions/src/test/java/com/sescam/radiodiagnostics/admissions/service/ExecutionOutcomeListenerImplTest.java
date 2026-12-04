package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.domain.WorklistItem;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryBookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryWorklistRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ExecutionOutcomeListenerImplTest {

    private static final Instant AT = Instant.parse("2026-12-03T10:00:00Z");

    private BookingRepository bookingRepository;
    private WorklistRepository worklistRepository;
    private PendingOrderGateway pendingOrderGateway;
    private AuditService auditService;
    private ExecutionOutcomeListenerImpl listener;

    @BeforeEach
    void setUp() {
        bookingRepository = new InMemoryBookingRepository();
        worklistRepository = new InMemoryWorklistRepository();
        pendingOrderGateway = mock(PendingOrderGateway.class);
        auditService = mock(AuditService.class);
        listener = new ExecutionOutcomeListenerImpl(bookingRepository, worklistRepository, pendingOrderGateway, auditService);
    }

    private Booking seedBooking(String bookingId, String orderId) {
        SlotDTO slot = new SlotDTO("SL-1", "SCH-1", "CT-1", "LOC-MAIN", "CT",
                LocalDateTime.of(2026, 12, 5, 9, 0), LocalDateTime.of(2026, 12, 5, 9, 30), 1, 1, 1L, false);
        Booking booking = new Booking(bookingId, orderId, "PAT-1", "CT", slot, "adm-1", AT);
        bookingRepository.save(booking);
        worklistRepository.save(WorklistItem.forBooking(booking));
        return booking;
    }

    @Test
    void bookingExecutedAuditsFirstMarksExecutedAndRemovesFromWorklist() {
        Booking booking = seedBooking("BKG-1", "ORD-1");

        listener.bookingExecuted("ORD-1", "EXE-1", AT);

        assertThat(bookingRepository.findById("BKG-1").orElseThrow().getStatus()).isEqualTo(BookingStatus.EXECUTED);
        assertThat(worklistRepository.findByBookingId("BKG-1")).isEmpty();

        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService).recordEvent(captor.capture());
        AuditEventDTO event = captor.getValue();
        assertThat(event.action()).isEqualTo("BOOKING_EXECUTED");
        assertThat(event.actorId()).isEqualTo("diagnostics-system");
        assertThat(event.resourceKey()).isEqualTo(booking.getBookingId());
        assertThat(event.previousValue()).isEqualTo("BOOKED");
        assertThat(event.newValue()).isEqualTo("EXECUTED");
    }

    @Test
    void bookingAbortedAuditsCancelAndRescheduleAndMarksOrderPending() {
        seedBooking("BKG-2", "ORD-2");

        listener.bookingAborted("ORD-2", "EXE-2", "Contrast reaction", AT);

        assertThat(bookingRepository.findById("BKG-2").orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(worklistRepository.findByBookingId("BKG-2")).isEmpty();
        verify(pendingOrderGateway).markOrderPending("ORD-2");

        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService, atLeastOnce()).recordEvent(captor.capture());
        List<AuditEventDTO> events = captor.getAllValues();
        assertThat(events).extracting(AuditEventDTO::action)
                .containsExactly("BOOKING_CANCELLED", "BOOKING_RESCHEDULE_REQUESTED");
        assertThat(events.get(1).resourceKey()).isEqualTo("ORD-2");
        assertThat(events.get(1).actorId()).isEqualTo("diagnostics-system");
    }

    @Test
    void bookingAbortedWithoutActiveBookingStillAuditsRescheduleAndMarksPending() {
        listener.bookingAborted("ORD-NO-BOOKING", "EXE-3", "Patient fainted", AT);

        verify(pendingOrderGateway).markOrderPending("ORD-NO-BOOKING");
        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService).recordEvent(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo("BOOKING_RESCHEDULE_REQUESTED");
        assertThat(captor.getValue().resourceKey()).isEqualTo("ORD-NO-BOOKING");
    }

    @Test
    void ignoresBlankOrderId() {
        listener.bookingExecuted("  ", "EXE-1", AT);
        listener.bookingAborted(null, "EXE-2", "reason", AT);
        verifyNoInteractions(auditService, pendingOrderGateway);
    }

    @Test
    void recordsCompensatingAuditEntryWhenSaveFailsAfterAudit() {
        BookingRepository failingRepo = mock(BookingRepository.class);
        Booking booking = seedBooking("BKG-3", "ORD-3");
        when(failingRepo.findAll()).thenReturn(List.of(booking));
        when(failingRepo.save(any())).thenThrow(new IllegalStateException("db write failed"));

        ExecutionOutcomeListenerImpl failingListener = new ExecutionOutcomeListenerImpl(
                failingRepo, worklistRepository, pendingOrderGateway, auditService);

        assertThatThrownBy(() -> failingListener.bookingExecuted("ORD-3", "EXE-3", AT))
                .isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService, atLeastOnce()).recordEvent(captor.capture());
        assertThat(captor.getAllValues()).extracting(AuditEventDTO::action)
                .containsExactly("BOOKING_EXECUTED", "BOOKING_EXECUTION_FAILED");
    }
}
