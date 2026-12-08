package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryBookingRepository;
import com.sescam.radiodiagnostics.common.analytics.FollowUpSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsSnapshotDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrderMetricsDataAdapterTest {

    private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");

    private InMemoryOrderRepository orders;
    private InMemorySurveillancePlanRepository plans;
    private InMemoryBookingRepository bookings;
    private OrderMetricsDataAdapter adapter;

    @BeforeEach
    void setUp() {
        orders = new InMemoryOrderRepository();
        plans = new InMemorySurveillancePlanRepository();
        bookings = new InMemoryBookingRepository();
        adapter = new OrderMetricsDataAdapter(orders, plans, bookings);
    }

    static DiagnosticOrder order(String id, String physician) {
        return order(id, physician, T0);
    }

    static DiagnosticOrder order(String id, String physician, Instant orderedAt) {
        return new DiagnosticOrder(id, "ORD-" + id, "PAT-1", "CT-HEAD", "Head CT", ModalityType.CT,
                "Headache", "Rule out bleeding", PriorityLevel.ROUTINE, false, null, null, physician, orderedAt);
    }

    static SlotDTO slot(String id, LocalDateTime start) {
        return new SlotDTO(id, "SCH-1", "CT-1", "LOC-MAIN", "CT", start, start.plusMinutes(30), 1, 0, 1L, true);
    }

    @Test
    void readsTheMilestonesAndTheRoomOfThePhysiciansOrders() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 2, 9, 0);
        DiagnosticOrder reported = order("O1", "phy-1");
        reported.assignAppointment("BKG-1", "SLOT-1", start, T0.plusSeconds(3600));
        reported.recordExecution(true, "done", Instant.parse("2026-12-02T09:30:00Z"));
        reported.recordReport(Instant.parse("2026-12-02T15:00:00Z"));
        orders.save(reported);
        orders.save(order("O2", "phy-1"));
        orders.save(order("O3", "phy-2"));
        bookings.save(new Booking("BKG-1", "O1", "PAT-1", "CT", slot("SLOT-1", start), "adm-1", T0));

        List<OrderMetricsSnapshotDTO> snapshots = adapter.readOrdersOf("phy-1");

        assertThat(snapshots).extracting(OrderMetricsSnapshotDTO::orderId).containsExactlyInAnyOrder("O1", "O2");
        OrderMetricsSnapshotDTO o1 = snapshots.stream().filter(s -> s.orderId().equals("O1")).findFirst().orElseThrow();
        assertThat(o1.status()).isEqualTo(OrderStatus.REPORTED);
        assertThat(o1.orderedAt()).isEqualTo(T0);
        assertThat(o1.executedAt()).isEqualTo(Instant.parse("2026-12-02T09:30:00Z"));
        assertThat(o1.reportedAt()).isEqualTo(Instant.parse("2026-12-02T15:00:00Z"));
        assertThat(o1.scheduledStart()).isEqualTo(start);
        assertThat(o1.resourceId()).isEqualTo("CT-1");
        assertThat(o1.locationId()).isEqualTo("LOC-MAIN");
        OrderMetricsSnapshotDTO o2 = snapshots.stream().filter(s -> s.orderId().equals("O2")).findFirst().orElseThrow();
        assertThat(o2.executedAt()).isNull();
        assertThat(o2.resourceId()).isNull();
    }

    @Test
    void readsTheFollowUpsWithTheBookingsOfTheirPlan() {
        SurveillancePlan.Details details = new SurveillancePlan.Details("PAT-1", "CT-HEAD", "Head CT",
                ModalityType.CT, "Oncology", "Nodule", "Follow-up", PriorityLevel.ROUTINE,
                RecurrenceInterval.THREE_MONTHS, false, null, null, null, null);
        plans.save(new SurveillancePlan("PLAN-1", "SP-0001", details, "phy-1", T0, LocalDate.of(2026, 9, 1),
                List.of(new FollowUpOccurrence(1, LocalDate.of(2026, 12, 1)),
                        new FollowUpOccurrence(2, LocalDate.of(2027, 3, 1)))));
        plans.save(new SurveillancePlan("PLAN-2", "SP-0002", details, "phy-2", T0, LocalDate.of(2026, 9, 1),
                List.of(new FollowUpOccurrence(1, LocalDate.of(2026, 12, 1)))));
        bookings.save(new Booking("BKG-A", "SP-0001-1", "PAT-1", "CT",
                slot("S-A", LocalDateTime.of(2026, 12, 3, 9, 0)), "adm-1", T0));
        Booking cancelled = new Booking("BKG-B", "PLAN-1", "PAT-1", "CT",
                slot("S-B", LocalDateTime.of(2026, 12, 4, 9, 0)), "adm-1", T0);
        cancelled.cancel("Patient request", "adm-1", T0);
        bookings.save(cancelled);
        bookings.save(new Booking("BKG-C", "PLAN-1", "PAT-OTHER", "CT",
                slot("S-C", LocalDateTime.of(2026, 12, 5, 9, 0)), "adm-1", T0));

        List<FollowUpSnapshotDTO> followUps = adapter.readFollowUpsOf("phy-1");

        assertThat(followUps).hasSize(2);
        assertThat(followUps).allSatisfy(f -> {
            assertThat(f.planId()).isEqualTo("PLAN-1");
            assertThat(f.modality()).isEqualTo(ModalityType.CT);
            assertThat(f.status()).isEqualTo(FollowUpStatus.QUEUED);
            assertThat(f.planBookingDates()).containsExactly(LocalDate.of(2026, 12, 3));
        });
        assertThat(followUps).extracting(FollowUpSnapshotDTO::sequence).containsExactly(1, 2);
    }

    @Test
    void recognisesTheBookingsOfAPlan() {
        assertThat(OrderMetricsDataAdapter.belongsToPlan("PLAN-1", "PLAN-1", "SP-1")).isTrue();
        assertThat(OrderMetricsDataAdapter.belongsToPlan("SP-1", "PLAN-1", "SP-1")).isTrue();
        assertThat(OrderMetricsDataAdapter.belongsToPlan("PLAN-1-2", "PLAN-1", null)).isTrue();
        assertThat(OrderMetricsDataAdapter.belongsToPlan("SP-1-3", null, "SP-1")).isTrue();
        assertThat(OrderMetricsDataAdapter.belongsToPlan("ORD-9", "PLAN-1", "SP-1")).isFalse();
        assertThat(OrderMetricsDataAdapter.belongsToPlan(null, "PLAN-1", "SP-1")).isFalse();
    }
}
