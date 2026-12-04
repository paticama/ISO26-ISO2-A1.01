package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryBookingRepository;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureDTO;
import com.sescam.radiodiagnostics.common.orders.ConsentAndPreparationDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class BookingScheduledProcedureGatewayTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final Instant NOW = Instant.parse("2026-12-03T09:00:00Z");

    private InMemoryBookingRepository bookingRepository;
    private InMemoryOrderRepository orderRepository;
    private BookingScheduledProcedureGateway gateway;

    @BeforeEach
    void setUp() {
        bookingRepository = new InMemoryBookingRepository();
        orderRepository = new InMemoryOrderRepository();
        gateway = new BookingScheduledProcedureGateway(bookingRepository, orderRepository, MADRID);
    }

    @Test
    void convertsMadridLocalTimeCorrectlyInWinterAndSummerAndEnrichesFromC4() {
        LocalDateTime winterStart = LocalDateTime.of(2026, 12, 10, 9, 0); // CET (+01:00) -> 08:00Z
        LocalDateTime summerStart = LocalDateTime.of(2026, 7, 10, 9, 0);  // CEST (+02:00) -> 07:00Z

        bookingRepository.save(new Booking("BKG-W", "ORD-W", "PAT-1", "CT",
                new SlotDTO("SL-W", "SCH-1", "CT-1", "LOC-MAIN", "CT", winterStart, winterStart.plusMinutes(30), 1, 1, 1L, false),
                "adm-1", NOW));
        bookingRepository.save(new Booking("BKG-S", "ORD-S", "PAT-2", "MRI",
                new SlotDTO("SL-S", "SCH-2", "MR-1", "LOC-MAIN", "MRI", summerStart, summerStart.plusMinutes(30), 1, 1, 1L, false),
                "adm-1", NOW));

        orderRepository.save(new DiagnosticOrder("ORD-W", "PHY-W", "PAT-1", "CT-ABD-C", "Abdominal CT",
                ModalityType.CT, "Pain", "Check", PriorityLevel.ROUTINE, true,
                new ConsentAndPreparationDTO(true, "CONSENT-1", "Fast", true, true), null, "dr-1", NOW));

        ScheduledProcedureDTO winter = gateway.findByOrderId("ORD-W").orElseThrow();
        assertThat(winter.scheduledAt()).isEqualTo(Instant.parse("2026-12-10T08:00:00Z"));
        assertThat(winter.requiresContrast()).isTrue();
        assertThat(winter.requiresInformedConsent()).isTrue();
        assertThat(winter.examTypeCode()).isEqualTo("CT-ABD-C");

        // Fallback when C4 order is absent
        ScheduledProcedureDTO summer = gateway.findByOrderId("ORD-S").orElseThrow();
        assertThat(summer.scheduledAt()).isEqualTo(Instant.parse("2026-07-10T07:00:00Z"));
        assertThat(summer.modality()).isEqualTo(ModalityType.MRI);
        assertThat(summer.requiresContrast()).isFalse();

        assertThat(gateway.findByOrderId("   ")).isEmpty();
        assertThat(gateway.findByOrderId("ORD-NOPE")).isEmpty();
    }

    @Test
    void excludesCancelledAndExecutedBookings() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 10, 10, 0);
        Booking cancelled = new Booking("BKG-C", "ORD-C", "PAT-1", "CT",
                new SlotDTO("SL-C", "SCH-1", "CT-1", "LOC-MAIN", "CT", start, start.plusMinutes(30), 1, 1, 1L, false),
                "adm-1", NOW);
        cancelled.cancel("Cancelled", "adm-1", NOW);
        bookingRepository.save(cancelled);

        assertThat(gateway.listBookedProcedures()).isEmpty();
        assertThat(gateway.findByOrderId("ORD-C")).isEmpty();
    }
}
