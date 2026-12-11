package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.domain.WorklistItem;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryBookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryWorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.UpdateWorklistStatusRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistException;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class WorklistServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private InMemoryBookingRepository bookingRepository;
    private InMemoryWorklistRepository worklistRepository;
    private AuditService audit;
    private WorklistServiceImpl service;

    @BeforeEach
    void setUp() {
        bookingRepository = new InMemoryBookingRepository();
        worklistRepository = new InMemoryWorklistRepository();
        audit = mock(AuditService.class);
        AccessControlService access = AccessControlService.standardRolesOnly();
        service = new WorklistServiceImpl(bookingRepository, worklistRepository, access, audit, clock);
    }

    private Booking booking(String id, BookingStatus status, LocalDateTime start) {
        SlotDTO slot = new SlotDTO("slot-" + id, "schedule", "resource-1", "loc", "CT",
                start, start.plusMinutes(30), 2, 0, 1L, true);
        Booking booking = new Booking(id, "order-" + id, "patient-" + id, "CT",
                slot, "adm-1", NOW);
        if (status == BookingStatus.CANCELLED) booking.cancel("test", "adm-1", NOW);
        if (status == BookingStatus.CONFIRMED) booking.confirm("patient-" + id, NOW);
        if (status == BookingStatus.EXECUTED) booking.markExecuted("SYSTEM", NOW);
        bookingRepository.save(booking);
        worklistRepository.save(WorklistItem.forBooking(booking));
        return booking;
    }

    @Test
    void mainFlowBuildsConfirmedWorklistExactlyOnceAndAudits() {
        booking("b1", BookingStatus.CONFIRMED, LocalDateTime.of(2026, 11, 30, 9, 0));
        assertEquals(1, service.getDailyWorklist(LocalDate.of(2026, 11, 30), null, null,
                null, "adm-1", "ADMISSIONS_STAFF").size());
        verify(audit).recordEvent(any(AuditEventDTO.class));
    }

    @Test
    void cancellationRemovesActiveEntry() {
        Booking b = booking("b2", BookingStatus.BOOKED, LocalDateTime.of(2026, 11, 30, 10, 0));
        b.cancel("patient cancelled", "adm-1", NOW);
        bookingRepository.save(b);
        assertTrue(service.getDailyWorklist(LocalDate.of(2026, 11, 30), null, null,
                null, "adm-1", "ADMISSIONS_STAFF").isEmpty());
    }

    @Test
    void reschedulingMovesEntryWithoutDuplicate() {
        Booking b = booking("b3", BookingStatus.BOOKED, LocalDateTime.of(2026, 11, 30, 10, 0));
        SlotDTO newSlot = new SlotDTO("slot-new", "schedule", "resource-2", "loc", "CT",
                LocalDateTime.of(2026, 11, 30, 12, 0), LocalDateTime.of(2026, 11, 30, 12, 30),
                2, 0, 1L, true);
        b.reschedule(newSlot, "room changed", "adm-1", NOW);
        bookingRepository.save(b);
        var result = service.getDailyWorklist(LocalDate.of(2026, 11, 30), null, "CT",
                null, "adm-1", "ADMISSIONS_STAFF");
        assertEquals(1, result.size());
        assertEquals("resource-2", result.get(0).resourceId());
    }

    @Test
    void filtersWithinRequestedScope() {
        booking("b4", BookingStatus.CONFIRMED, LocalDateTime.of(2026, 11, 30, 9, 0));
        assertEquals(1, service.getDailyWorklist(LocalDate.of(2026, 11, 30), "resource-1", "CT",
                null, "phys-1", "RADIOLOGIST").size());
        assertTrue(service.getDailyWorklist(LocalDate.of(2026, 11, 30), "unknown", "CT",
                null, "phys-1", "RADIOLOGIST").isEmpty());
    }

    @Test
    void validTransitionAndInvalidTransitionAreHandled() {
        Booking b = booking("b5", BookingStatus.CONFIRMED, LocalDateTime.of(2026, 11, 30, 9, 0));
        var state = worklistRepository.findByBookingId(b.getBookingId()).orElseThrow();
        var updated = service.updateStatus(new UpdateWorklistStatusRequestDTO(b.getBookingId(),
                WorklistStatus.ARRIVED, state.getVersion(), "Patient present", "adm-1", "ADMISSIONS_STAFF"));
        assertEquals(WorklistStatus.ARRIVED, updated.operationalStatus());

        assertThrows(WorklistException.class, () -> service.updateStatus(new UpdateWorklistStatusRequestDTO(
                b.getBookingId(), WorklistStatus.SCHEDULED, updated.version(), "invalid", "adm-1", "ADMISSIONS_STAFF")));
    }

    @Test
    void staleDataAndUnauthorizedScopeAreExplicit() {
        Booking b = booking("b6", BookingStatus.CONFIRMED, LocalDateTime.of(2026, 11, 30, 9, 0));
        WorklistException stale = assertThrows(WorklistException.class, () -> service.updateStatus(
                new UpdateWorklistStatusRequestDTO(b.getBookingId(), WorklistStatus.ARRIVED, 999L,
                        "stale", "adm-1", "ADMISSIONS_STAFF")));
        assertEquals("STALE_WORKLIST_DATA", stale.getCode());

        WorklistException denied = assertThrows(WorklistException.class, () -> service.getDailyWorklist(
                LocalDate.of(2026, 11, 30), null, null, null, "admin-1", "SYSTEM_ADMINISTRATOR"));
        assertEquals("UNAUTHORIZED_SCOPE", denied.getCode());
    }
}
