package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryBookingRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import com.sescam.radiodiagnostics.server.admissions.FollowUpSchedulingQueue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class BookingRepositoryFollowUpLookupGatewayTest {

    private static final Instant NOW = Instant.parse("2026-12-10T09:00:00Z");

    private InMemoryBookingRepository bookingRepository;
    private FollowUpSchedulingQueue followUpQueue;
    private BookingRepositoryFollowUpLookupGateway gateway;

    @BeforeEach
    void setUp() {
        bookingRepository = new InMemoryBookingRepository();
        followUpQueue = new FollowUpSchedulingQueue(
                new InMemorySurveillancePlanRepository(), new InMemoryExamTypeService());
        gateway = new BookingRepositoryFollowUpLookupGateway(bookingRepository, followUpQueue);
    }

    private static SlotDTO slot(String id, LocalDateTime start) {
        return new SlotDTO(id, "SCH-1", "ROOM-1", "LOC-MAIN", "X_RAY", start, start.plusMinutes(20), 1, 1, 1L, false);
    }

    private void enqueue(String planId, int sequence, String patientId) {
        followUpQueue.enqueue(new FollowUpQueuedEvent(planId, "SVP-2026-" + planId, sequence, patientId,
                "XR-CHEST", PriorityLevel.ROUTINE, false, LocalDate.of(2027, 6, 1).plusMonths(sequence), NOW));
    }

    @Test
    void returnsEmptyWhenBlankOrUnregisteredOrUnbookedOrOwnedByAnotherPatient() {
        enqueue("SVP-1", 1, "PAT-1");
        assertThat(gateway.findBookingForFollowUp(null, "SVP-1", "SVP-2026-SVP-1")).isEmpty();
        assertThat(gateway.findBookingForFollowUp("PAT-1", " ", "SVP-2026-SVP-1")).isEmpty();
        assertThat(gateway.findBookingForFollowUp("PAT-1", "SVP-UNKNOWN", null)).isEmpty();
        assertThat(gateway.findBookingForFollowUp("PAT-1", "SVP-1", "SVP-2026-SVP-1")).isEmpty();

        bookingRepository.save(new Booking("BKG-1", "SVP-1-F1", "PAT-1", "X_RAY",
                slot("SL-1", LocalDateTime.of(2027, 6, 1, 9, 0)), "adm-1", NOW));

        assertThat(gateway.findBookingForFollowUp("PAT-OTHER", "SVP-1", "SVP-2026-SVP-1")).isEmpty();
    }

    @Test
    void returnsActiveBookingAndIgnoresCancelledBookings() {
        enqueue("SVP-1", 1, "PAT-1");
        Booking cancelled = new Booking("BKG-OLD", "SVP-1-F1", "PAT-1", "X_RAY",
                slot("SL-1", LocalDateTime.of(2027, 6, 1, 9, 0)), "adm-1", NOW);
        cancelled.cancel("Patient postponed", "adm-1", NOW.plusSeconds(60));
        bookingRepository.save(cancelled);

        assertThat(gateway.findBookingForFollowUp("PAT-1", "SVP-1", "SVP-2026-SVP-1")).isEmpty();

        Booking rebooked = new Booking("BKG-NEW", "SVP-1-F1", "PAT-1", "X_RAY",
                slot("SL-2", LocalDateTime.of(2027, 6, 5, 10, 0)), "adm-1", NOW.plusSeconds(120));
        rebooked.confirm("PAT-1", NOW.plusSeconds(180));
        bookingRepository.save(rebooked);

        LinkedAppointmentDTO linked = gateway.findBookingForFollowUp("PAT-1", "SVP-1", "SVP-2026-SVP-1").orElseThrow();
        assertThat(linked.bookingId()).isEqualTo("BKG-NEW");
        assertThat(linked.bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(linked.locationId()).isEqualTo("LOC-MAIN");
        assertThat(linked.resourceId()).isEqualTo("ROOM-1");
    }

    @Test
    void handlesMultiOccurrenceExecutionAndActivePrecedence() {
        enqueue("SVP-2", 1, "PAT-1");
        enqueue("SVP-2", 2, "PAT-1");

        Booking firstExecuted = new Booking("BKG-1", "SVP-2-F1", "PAT-1", "X_RAY",
                slot("SL-1", LocalDateTime.of(2027, 6, 1, 9, 0)), "adm-1", NOW);
        firstExecuted.markExecuted("diagnostics-system", NOW.plusSeconds(3600));
        bookingRepository.save(firstExecuted);

        // Occurrence #2 is still unbooked, so the plan is NOT completed yet
        assertThat(gateway.findBookingForFollowUp("PAT-1", "SVP-2", "SVP-2026-SVP-2")).isEmpty();

        // Once occurrence #2 is booked, the active booking is returned
        Booking secondActive = new Booking("BKG-2", "SVP-2-F2", "PAT-1", "X_RAY",
                slot("SL-2", LocalDateTime.of(2027, 12, 1, 9, 0)), "adm-1", NOW.plusSeconds(7200));
        bookingRepository.save(secondActive);

        LinkedAppointmentDTO active = gateway.findBookingForFollowUp("PAT-1", "SVP-2", "SVP-2026-SVP-2").orElseThrow();
        assertThat(active.bookingId()).isEqualTo("BKG-2");
        assertThat(active.bookingStatus()).isEqualTo(BookingStatus.BOOKED);

        // Once occurrence #2 is also executed, all occurrences are completed -> latest executed booking returned
        secondActive.markExecuted("diagnostics-system", NOW.plusSeconds(10800));
        bookingRepository.save(secondActive);

        LinkedAppointmentDTO completed = gateway.findBookingForFollowUp("PAT-1", "SVP-2", "SVP-2026-SVP-2").orElseThrow();
        assertThat(completed.bookingId()).isEqualTo("BKG-2");
        assertThat(completed.bookingStatus()).isEqualTo(BookingStatus.EXECUTED);
    }
}
