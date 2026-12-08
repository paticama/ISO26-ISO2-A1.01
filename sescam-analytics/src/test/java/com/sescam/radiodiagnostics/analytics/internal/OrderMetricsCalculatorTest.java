package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.FollowUpAdherenceDTO;
import com.sescam.radiodiagnostics.common.analytics.FollowUpSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ModalityWorkloadDTO;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ResourceUtilizationDTO;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrderMetricsCalculatorTest {

    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 7);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    private final OrderMetricsCalculator calculator = new OrderMetricsCalculator();

    private static Instant at(String iso) {
        return Instant.parse(iso);
    }

    private static OrderMetricsSnapshotDTO order(String id, ModalityType modality, String exam, PriorityLevel priority,
                                                 OrderStatus status, String ordered, String executed, String reported,
                                                 LocalDateTime start, String room) {
        return new OrderMetricsSnapshotDTO(id, exam, modality, priority, status, at(ordered),
                executed == null ? null : at(executed), reported == null ? null : at(reported),
                start, room, room == null ? null : "LOC-MAIN");
    }

    private static OrderMetricsCalculator.Criteria all() {
        return new OrderMetricsCalculator.Criteria(FROM, TO, null, null, null);
    }

    /** Three CT orders and one MRI order inside the period, one CT order before it. */
    private static List<OrderMetricsSnapshotDTO> orders() {
        return List.of(
                // reported: 24 h to execution, 12 h to report, 36 h in total
                order("O1", ModalityType.CT, "CT-HEAD", PriorityLevel.ROUTINE, OrderStatus.REPORTED,
                        "2026-12-01T08:00:00Z", "2026-12-02T08:00:00Z", "2026-12-02T20:00:00Z",
                        LocalDateTime.of(2026, 12, 2, 8, 0), "CT-1"),
                // executed, waiting for the report: 48 h to execution, backlog
                order("O2", ModalityType.CT, "CT-HEAD", PriorityLevel.STAT_URGENT, OrderStatus.EXECUTED_PENDING_REPORT,
                        "2026-12-02T08:00:00Z", "2026-12-04T08:00:00Z", null,
                        LocalDateTime.of(2026, 12, 4, 8, 0), "CT-1"),
                // cancelled before execution
                order("O3", ModalityType.CT, "CT-CHEST", PriorityLevel.ROUTINE, OrderStatus.CANCELLED,
                        "2026-12-03T08:00:00Z", null, null, null, null),
                // MRI reported: 72 h to execution, 6 h to report
                order("O4", ModalityType.MRI, "MR-KNEE", PriorityLevel.ROUTINE, OrderStatus.REPORTED,
                        "2026-12-05T00:00:00Z", "2026-12-08T00:00:00Z", "2026-12-08T06:00:00Z",
                        LocalDateTime.of(2026, 12, 8, 0, 0), "MR-1"),
                // prescribed before the period but scheduled inside it
                order("O0", ModalityType.CT, "CT-HEAD", PriorityLevel.ROUTINE, OrderStatus.SCHEDULED,
                        "2026-11-20T08:00:00Z", null, null, LocalDateTime.of(2026, 12, 6, 9, 0), "CT-1"));
    }

    private static List<ScheduleCapacitySnapshotDTO> capacity() {
        return List.of(
                new ScheduleCapacitySnapshotDTO("S1", "CT-1", "LOC-MAIN", "CT", FROM, 10, 6, 0, 4),
                new ScheduleCapacitySnapshotDTO("S2", "CT-1", "LOC-MAIN", "CT", FROM.plusDays(1), 10, 4, 2, 4),
                new ScheduleCapacitySnapshotDTO("S3", "US-1", "LOC-MAIN", "ULTRASOUND", FROM, 5, 1, 0, 4));
    }

    @Test
    @DisplayName("AC1: volumes, backlog and waiting times of the orders prescribed in the period")
    void computesVolumesAndWaitingTimes() {
        OrderMetricsCalculator.Result r = calculator.calculate(all(), orders(), List.of(), capacity(), TODAY);

        assertThat(r.empty()).isFalse();
        assertThat(r.totalOrders()).isEqualTo(4);
        assertThat(r.executedOrders()).isEqualTo(3);
        assertThat(r.reportedOrders()).isEqualTo(2);
        assertThat(r.cancelledOrders()).isEqualTo(1);
        assertThat(r.pendingReportBacklog()).isEqualTo(1);

        assertThat(r.prescriptionToExecution().sampleSize()).isEqualTo(3);
        assertThat(r.prescriptionToExecution().averageHours()).isEqualTo(48.0);
        assertThat(r.prescriptionToExecution().medianHours()).isEqualTo(48.0);
        assertThat(r.prescriptionToExecution().maxHours()).isEqualTo(72.0);
        assertThat(r.executionToReport().sampleSize()).isEqualTo(2);
        assertThat(r.executionToReport().averageHours()).isEqualTo(9.0);
        assertThat(r.executionToReport().medianHours()).isEqualTo(9.0);
        assertThat(r.prescriptionToReport().averageHours()).isEqualTo(57.0);
    }

    @Test
    @DisplayName("AC1: workload per modality with backlog and turnaround")
    void computesWorkloadPerModality() {
        List<ModalityWorkloadDTO> rows = calculator.calculate(all(), orders(), List.of(), capacity(), TODAY)
                .workloadByModality();

        // rows follow the order of ModalityType
        assertThat(rows).extracting(ModalityWorkloadDTO::modality).containsExactly(ModalityType.MRI, ModalityType.CT);
        ModalityWorkloadDTO ct = rows.get(1);
        assertThat(ct.orders()).isEqualTo(3);
        assertThat(ct.executed()).isEqualTo(2);
        assertThat(ct.reported()).isEqualTo(1);
        assertThat(ct.cancelled()).isEqualTo(1);
        assertThat(ct.pendingReport()).isEqualTo(1);
        assertThat(ct.averagePrescriptionToReportHours()).isEqualTo(36.0);
        assertThat(rows.get(0).averagePrescriptionToReportHours()).isEqualTo(78.0);
    }

    @Test
    @DisplayName("AC1: resource utilization uses the appointments scheduled in the period and the room capacity")
    void computesResourceUtilization() {
        List<ResourceUtilizationDTO> rows = calculator.calculate(all(), orders(), List.of(), capacity(), TODAY)
                .resourceUtilization();

        // MR-1 is not listed: its only appointment (O4) is after the period and it has no capacity in it
        assertThat(rows).extracting(ResourceUtilizationDTO::resourceId).containsExactly("CT-1", "US-1");
        ResourceUtilizationDTO ct = rows.get(0);
        assertThat(ct.capacitySlots()).isEqualTo(18);   // 10 + (10 - 2 blocked)
        assertThat(ct.bookedSlots()).isEqualTo(10);
        assertThat(ct.physicianAppointments()).isEqualTo(3); // O1, O2 and O0; O4 is outside the period
        assertThat(ct.occupancyPercent()).isEqualTo(55.56);
        assertThat(ct.physicianSharePercent()).isEqualTo(16.67);
        ResourceUtilizationDTO us = rows.get(1);
        assertThat(us.modality()).isEqualTo("ULTRASOUND");
        assertThat(us.physicianAppointments()).isZero();
        assertThat(us.occupancyPercent()).isEqualTo(20.0);
    }

    @Test
    @DisplayName("AC1: a different date range changes the orders counted")
    void dateRangeSelectsTheOrders() {
        OrderMetricsCalculator.Criteria lateWeek = new OrderMetricsCalculator.Criteria(
                LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 9), null, null, null);

        OrderMetricsCalculator.Result r = calculator.calculate(lateWeek, orders(), List.of(), List.of(), TODAY);

        assertThat(r.totalOrders()).isEqualTo(1);
        assertThat(r.workloadByModality()).extracting(ModalityWorkloadDTO::modality)
                .containsExactly(ModalityType.MRI);
        // no capacity data: rooms with appointments are listed with capacity 0
        assertThat(r.resourceUtilization()).extracting(ResourceUtilizationDTO::resourceId)
                .containsExactly("CT-1", "MR-1");
        assertThat(r.resourceUtilization().get(1).capacitySlots()).isZero();
        assertThat(r.resourceUtilization().get(1).physicianSharePercent()).isZero();
    }

    @Test
    @DisplayName("AC1: modality, procedure type and priority filters")
    void filtersByModalityProcedureAndPriority() {
        OrderMetricsCalculator.Result mri = calculator.calculate(
                new OrderMetricsCalculator.Criteria(FROM, TO, ModalityType.MRI, null, null),
                orders(), List.of(), List.of(), TODAY);
        assertThat(mri.totalOrders()).isEqualTo(1);
        assertThat(mri.prescriptionToExecution().averageHours()).isEqualTo(72.0);

        OrderMetricsCalculator.Result headCt = calculator.calculate(
                new OrderMetricsCalculator.Criteria(FROM, TO, null, "ct-head", null),
                orders(), List.of(), List.of(), TODAY);
        assertThat(headCt.totalOrders()).isEqualTo(2);

        OrderMetricsCalculator.Result urgent = calculator.calculate(
                new OrderMetricsCalculator.Criteria(FROM, TO, null, null, PriorityLevel.STAT_URGENT),
                orders(), List.of(), List.of(), TODAY);
        assertThat(urgent.totalOrders()).isEqualTo(1);
        assertThat(urgent.pendingReportBacklog()).isEqualTo(1);
    }

    @Test
    @DisplayName("3a: nothing matches the filters, the result is empty")
    void emptyWhenNothingMatches() {
        OrderMetricsCalculator.Result r = calculator.calculate(
                new OrderMetricsCalculator.Criteria(FROM, TO, ModalityType.NUCLEAR_MEDICINE, null, null),
                orders(), List.of(), capacity(), TODAY);

        assertThat(r.empty()).isTrue();
        assertThat(r.totalOrders()).isZero();
        assertThat(r.prescriptionToExecution().sampleSize()).isZero();
        assertThat(r.prescriptionToExecution().averageHours()).isZero();
        assertThat(r.workloadByModality()).isEmpty();
        assertThat(r.resourceUtilization()).isEmpty();
        assertThat(r.followUpAdherence().adherencePercent()).isZero();
    }

    @Test
    @DisplayName("Median of an even sample is the mean of the two central values")
    void medianOfEvenSample() {
        List<OrderMetricsSnapshotDTO> two = List.of(
                order("A", ModalityType.CT, "X", PriorityLevel.ROUTINE, OrderStatus.EXECUTED_PENDING_REPORT,
                        "2026-12-01T00:00:00Z", "2026-12-01T02:00:00Z", null, null, null),
                order("B", ModalityType.CT, "X", PriorityLevel.ROUTINE, OrderStatus.EXECUTED_PENDING_REPORT,
                        "2026-12-01T00:00:00Z", "2026-12-01T05:00:00Z", null, null, null));

        assertThat(OrderMetricsCalculator.waitingTime("k", "l", two, OrderMetricsSnapshotDTO::orderedAt,
                OrderMetricsSnapshotDTO::executedAt).medianHours()).isEqualTo(3.5);
    }

    @Test
    @DisplayName("Inconsistent milestones (end before start) are ignored")
    void ignoresInconsistentMilestones() {
        List<OrderMetricsSnapshotDTO> wrong = List.of(
                order("A", ModalityType.CT, "X", PriorityLevel.ROUTINE, OrderStatus.REPORTED,
                        "2026-12-02T00:00:00Z", "2026-12-01T00:00:00Z", "2026-12-03T00:00:00Z", null, null));

        OrderMetricsCalculator.Result r = calculator.calculate(all(), wrong, List.of(), List.of(), TODAY);

        assertThat(r.prescriptionToExecution().sampleSize()).isZero();
        assertThat(r.prescriptionToReport().sampleSize()).isEqualTo(1);
    }

    private static FollowUpSnapshotDTO followUp(String plan, int seq, LocalDate due, FollowUpStatus status,
                                                List<LocalDate> bookings) {
        return new FollowUpSnapshotDTO(plan, seq, "CT-HEAD", ModalityType.CT, PriorityLevel.ROUTINE, due, status,
                bookings);
    }

    @Test
    @DisplayName("AC1: follow-up adherence counts due follow-ups booked within the tolerance window")
    void computesFollowUpAdherence() {
        List<LocalDate> planA = List.of(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 21));
        List<FollowUpSnapshotDTO> followUps = List.of(
                followUp("A", 1, LocalDate.of(2026, 11, 1), FollowUpStatus.QUEUED, planA),  // before the period
                followUp("A", 2, LocalDate.of(2026, 12, 1), FollowUpStatus.QUEUED, planA),  // booked on 3 Dec
                followUp("A", 3, LocalDate.of(2026, 12, 6), FollowUpStatus.QUEUED, planA),  // 21 Dec is 15 days late
                followUp("B", 1, LocalDate.of(2026, 12, 2), FollowUpStatus.SCHEDULED, List.of()),
                followUp("B", 2, LocalDate.of(2026, 12, 4), FollowUpStatus.CANCELLED, List.of()),
                followUp("C", 1, LocalDate.of(2026, 12, 5), FollowUpStatus.QUEUED, List.of()));

        FollowUpAdherenceDTO a = OrderMetricsCalculator.adherence(followUps, all(), TODAY);

        assertThat(a.due()).isEqualTo(4);
        assertThat(a.adhered()).isEqualTo(2);
        assertThat(a.missed()).isEqualTo(2);
        assertThat(a.upcoming()).isZero();
        assertThat(a.adherencePercent()).isEqualTo(50.0);
        assertThat(a.toleranceDays()).isEqualTo(OrderMetricsCalculator.ADHERENCE_TOLERANCE_DAYS);
        assertThat(a.available()).isTrue();
        assertThat(a.note()).isNull();
    }

    @Test
    @DisplayName("A booking is counted for one follow-up only, and future follow-ups are upcoming")
    void bookingCountsOnceAndFutureIsUpcoming() {
        List<LocalDate> one = List.of(LocalDate.of(2026, 12, 2));
        List<FollowUpSnapshotDTO> followUps = List.of(
                followUp("A", 1, LocalDate.of(2026, 12, 1), FollowUpStatus.QUEUED, one),
                followUp("A", 2, LocalDate.of(2026, 12, 3), FollowUpStatus.QUEUED, one),
                followUp("A", 3, LocalDate.of(2026, 12, 7), FollowUpStatus.QUEUED, one));

        FollowUpAdherenceDTO a = OrderMetricsCalculator.adherence(followUps, all(), LocalDate.of(2026, 12, 5));

        assertThat(a.due()).isEqualTo(2);
        assertThat(a.adhered()).isEqualTo(1);
        assertThat(a.upcoming()).isEqualTo(1);
    }

    @Test
    @DisplayName("Untracked follow-up bookings: adherence not available instead of 0%")
    void adherenceNotAvailableWhenBookingsAreNotTracked() {
        List<FollowUpSnapshotDTO> followUps = List.of(
                followUp("A", 1, LocalDate.of(2026, 12, 2), FollowUpStatus.QUEUED, List.of()),
                followUp("A", 2, LocalDate.of(2026, 12, 20), FollowUpStatus.QUEUED, List.of()));
        OrderMetricsCalculator.Criteria december = new OrderMetricsCalculator.Criteria(
                FROM, LocalDate.of(2026, 12, 31), null, null, null);

        FollowUpAdherenceDTO a = calculator.calculate(december, List.of(), followUps, List.of(), TODAY, false)
                .followUpAdherence();

        assertThat(a.available()).isFalse();
        assertThat(a.note()).isEqualTo(FollowUpAdherenceDTO.NOT_TRACKED_NOTE);
        assertThat(a.due()).isEqualTo(1);
        assertThat(a.upcoming()).isEqualTo(1);
        assertThat(a.adhered()).isZero();
        assertThat(a.missed()).isZero();
        assertThat(a.adherencePercent()).isZero();
    }

    @Test
    @DisplayName("Follow-ups alone make the result non-empty")
    void followUpsAloneAreNotEmpty() {
        OrderMetricsCalculator.Result r = calculator.calculate(all(), List.of(),
                List.of(followUp("A", 1, LocalDate.of(2026, 12, 2), FollowUpStatus.QUEUED, List.of())),
                capacity(), TODAY);

        assertThat(r.empty()).isFalse();
        assertThat(r.followUpAdherence().due()).isEqualTo(1);
        assertThat(r.resourceUtilization()).isEmpty();
    }
}
