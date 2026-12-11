package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryBookingRepository;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureDTO;
import com.sescam.radiodiagnostics.common.orders.ConsentAndPreparationDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import com.sescam.radiodiagnostics.server.admissions.FollowUpSchedulingQueue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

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

    @Test
    void enrichesBookedSurveillanceFollowUpFromPlanRepositoryAndFallbackQueue() {
        InMemorySurveillancePlanRepository planRepo = new InMemorySurveillancePlanRepository();
        FollowUpSchedulingQueue followUpQueue = new FollowUpSchedulingQueue(planRepo, new InMemoryExamTypeService());
        BookingScheduledProcedureGateway enrichedGateway = new BookingScheduledProcedureGateway(
                bookingRepository, orderRepository, planRepo, followUpQueue, MADRID);

        SurveillancePlan.Details details = new SurveillancePlan.Details(
                "PAT-1", "CT-ABD-C", "Abdominal CT with contrast", ModalityType.CT,
                "Oncological restaging", "Follow-up", "Restaging",
                PriorityLevel.PREFERENTIAL, RecurrenceInterval.SIX_MONTHS, true,
                new ConsentAndPreparationDTO(true, "CONSENT-CONTRAST", "Fast", true, true),
                null, null, null);
        planRepo.save(new SurveillancePlan("SVP-CT", "SVP-2026-CT", details, "dr-1", NOW,
                LocalDate.of(2026, 12, 3), List.of(new FollowUpOccurrence(1, LocalDate.of(2027, 6, 3)))));

        followUpQueue.enqueue(new FollowUpQueuedEvent("SVP-CT", "SVP-2026-CT", 1, "PAT-1",
                "CT-ABD-C", PriorityLevel.PREFERENTIAL, true, LocalDate.of(2027, 6, 3), NOW));
        followUpQueue.enqueue(new FollowUpQueuedEvent("SVP-ORPHAN", "SVP-2026-O", 1, "PAT-2",
                "XR-CHEST", PriorityLevel.ROUTINE, false, LocalDate.of(2027, 6, 3), NOW));

        LocalDateTime start = LocalDateTime.of(2027, 6, 3, 9, 0);
        bookingRepository.save(new Booking("BKG-F1", "SVP-CT-F1", "PAT-1", "CT",
                new SlotDTO("SL-1", "SCH-1", "CT-1", "LOC-MAIN", "CT", start, start.plusMinutes(30), 1, 1, 1L, false),
                "adm-1", NOW));
        bookingRepository.save(new Booking("BKG-F2", "SVP-ORPHAN-F1", "PAT-2", "X_RAY",
                new SlotDTO("SL-2", "SCH-2", "XR-1", "LOC-MAIN", "X_RAY", start, start.plusMinutes(15), 1, 1, 1L, false),
                "adm-1", NOW));

        ScheduledProcedureDTO fromPlan = enrichedGateway.findByOrderId("SVP-CT-F1").orElseThrow();
        assertThat(fromPlan.examTypeCode()).isEqualTo("CT-ABD-C");
        assertThat(fromPlan.examTypeName()).isEqualTo("Abdominal CT with contrast");
        assertThat(fromPlan.modality()).isEqualTo(ModalityType.CT);
        assertThat(fromPlan.requiresContrast()).isTrue();
        assertThat(fromPlan.requiresInformedConsent()).isTrue();

        ScheduledProcedureDTO fromQueueOnly = enrichedGateway.findByOrderId("SVP-ORPHAN-F1").orElseThrow();
        assertThat(fromQueueOnly.examTypeCode()).isEqualTo("XR-CHEST");
        assertThat(fromQueueOnly.modality()).isEqualTo(ModalityType.X_RAY);
        assertThat(fromQueueOnly.requiresContrast()).isFalse();
        assertThat(fromQueueOnly.requiresInformedConsent()).isFalse();
    }
}
