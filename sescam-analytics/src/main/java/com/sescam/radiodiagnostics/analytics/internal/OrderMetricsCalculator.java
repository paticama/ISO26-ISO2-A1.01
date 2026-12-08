package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.FollowUpAdherenceDTO;
import com.sescam.radiodiagnostics.common.analytics.FollowUpSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ModalityWorkloadDTO;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.ResourceUtilizationDTO;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.WaitingTimeMetricDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Pure, read-only calculation of the UC-PHY-06 metrics (step 3): waiting times, volumes and report backlog, workload
 * per modality, resource utilization and follow-up adherence. Dates of instants are taken in UTC, as in UC-PHY-03.
 */
public class OrderMetricsCalculator {

    /** Days a follow-up may be booked before or after its due date and still count as adhered. */
    public static final int ADHERENCE_TOLERANCE_DAYS = 14;

    /** Filters already validated and normalized; {@code null} means "any". */
    public record Criteria(LocalDate from, LocalDate to, ModalityType modality, String examTypeCode,
                           PriorityLevel priority) {
    }

    public record Result(
            int totalOrders,
            int executedOrders,
            int reportedOrders,
            int cancelledOrders,
            int pendingReportBacklog,
            WaitingTimeMetricDTO prescriptionToExecution,
            WaitingTimeMetricDTO executionToReport,
            WaitingTimeMetricDTO prescriptionToReport,
            List<ModalityWorkloadDTO> workloadByModality,
            List<ResourceUtilizationDTO> resourceUtilization,
            FollowUpAdherenceDTO followUpAdherence,
            boolean empty
    ) {
    }

    /** Calculation when follow-up bookings can be tracked. */
    public Result calculate(Criteria criteria,
                            List<OrderMetricsSnapshotDTO> orders,
                            List<FollowUpSnapshotDTO> followUps,
                            List<ScheduleCapacitySnapshotDTO> capacity,
                            LocalDate today) {
        return calculate(criteria, orders, followUps, capacity, today, true);
    }

    /**
     * @param followUpBookingsTracked {@code false} reports adherence as not available (due and upcoming still counted)
     */
    public Result calculate(Criteria criteria,
                            List<OrderMetricsSnapshotDTO> orders,
                            List<FollowUpSnapshotDTO> followUps,
                            List<ScheduleCapacitySnapshotDTO> capacity,
                            LocalDate today,
                            boolean followUpBookingsTracked) {
        Objects.requireNonNull(criteria, "criteria must not be null");
        List<OrderMetricsSnapshotDTO> matching = orders.stream()
                .filter(Objects::nonNull)
                .filter(o -> matches(criteria, o.modality(), o.examTypeCode(), o.priority()))
                .toList();
        List<OrderMetricsSnapshotDTO> prescribed = matching.stream()
                .filter(o -> o.orderedAt() != null && inRange(utcDate(o.orderedAt()), criteria))
                .toList();
        List<OrderMetricsSnapshotDTO> appointments = matching.stream()
                .filter(o -> o.status() != OrderStatus.CANCELLED)
                .filter(o -> o.scheduledStart() != null && o.resourceId() != null)
                .filter(o -> inRange(o.scheduledStart().toLocalDate(), criteria))
                .toList();
        List<FollowUpSnapshotDTO> planned = followUps.stream()
                .filter(Objects::nonNull)
                .filter(f -> matches(criteria, f.modality(), f.examTypeCode(), f.priority()))
                .toList();

        FollowUpAdherenceDTO adherence = followUpBookingsTracked
                ? adherence(planned, criteria, today) : notAvailable(adherence(planned, criteria, today));
        List<ResourceUtilizationDTO> utilization = appointments.isEmpty() && prescribed.isEmpty()
                ? List.of() : utilization(appointments, capacity);
        boolean empty = prescribed.isEmpty() && appointments.isEmpty()
                && adherence.due() == 0 && adherence.upcoming() == 0;

        return new Result(
                prescribed.size(),
                (int) prescribed.stream().filter(o -> o.executedAt() != null).count(),
                (int) prescribed.stream().filter(o -> o.reportedAt() != null).count(),
                (int) prescribed.stream().filter(o -> o.status() == OrderStatus.CANCELLED).count(),
                (int) prescribed.stream().filter(OrderMetricsCalculator::pendingReport).count(),
                waitingTime("prescription_to_execution", "Prescription to execution", prescribed,
                        OrderMetricsSnapshotDTO::orderedAt, OrderMetricsSnapshotDTO::executedAt),
                waitingTime("execution_to_report", "Execution to report", prescribed,
                        OrderMetricsSnapshotDTO::executedAt, OrderMetricsSnapshotDTO::reportedAt),
                waitingTime("prescription_to_report", "Prescription to report (turnaround)", prescribed,
                        OrderMetricsSnapshotDTO::orderedAt, OrderMetricsSnapshotDTO::reportedAt),
                workload(prescribed),
                utilization,
                adherence,
                empty);
    }

    private static boolean matches(Criteria c, ModalityType modality, String examTypeCode, PriorityLevel priority) {
        return (c.modality() == null || c.modality() == modality)
                && (c.priority() == null || c.priority() == priority)
                && (c.examTypeCode() == null
                || (examTypeCode != null && c.examTypeCode().equalsIgnoreCase(examTypeCode.trim())));
    }

    private static boolean inRange(LocalDate date, Criteria c) {
        return date != null && !date.isBefore(c.from()) && !date.isAfter(c.to());
    }

    private static LocalDate utcDate(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate();
    }

    private static boolean pendingReport(OrderMetricsSnapshotDTO o) {
        return o.executedAt() != null && o.reportedAt() == null && o.status() != OrderStatus.CANCELLED;
    }

    static WaitingTimeMetricDTO waitingTime(String key, String label, List<OrderMetricsSnapshotDTO> orders,
                                            Function<OrderMetricsSnapshotDTO, Instant> start,
                                            Function<OrderMetricsSnapshotDTO, Instant> end) {
        List<Double> hours = new ArrayList<>();
        for (OrderMetricsSnapshotDTO o : orders) {
            Instant s = start.apply(o);
            Instant e = end.apply(o);
            if (s != null && e != null && !e.isBefore(s)) {
                hours.add(Duration.between(s, e).toMinutes() / 60.0);
            }
        }
        if (hours.isEmpty()) {
            return WaitingTimeMetricDTO.empty(key, label);
        }
        hours.sort(Comparator.naturalOrder());
        double average = hours.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        int n = hours.size();
        double median = n % 2 == 1 ? hours.get(n / 2) : (hours.get(n / 2 - 1) + hours.get(n / 2)) / 2.0;
        return new WaitingTimeMetricDTO(key, label, n, round2(average), round2(median), round2(hours.get(n - 1)));
    }

    private static List<ModalityWorkloadDTO> workload(List<OrderMetricsSnapshotDTO> prescribed) {
        Map<ModalityType, List<OrderMetricsSnapshotDTO>> byModality = new EnumMap<>(ModalityType.class);
        for (OrderMetricsSnapshotDTO o : prescribed) {
            if (o.modality() != null) {
                byModality.computeIfAbsent(o.modality(), m -> new ArrayList<>()).add(o);
            }
        }
        List<ModalityWorkloadDTO> rows = new ArrayList<>();
        byModality.forEach((modality, list) -> rows.add(new ModalityWorkloadDTO(
                modality,
                list.size(),
                (int) list.stream().filter(o -> o.executedAt() != null).count(),
                (int) list.stream().filter(o -> o.reportedAt() != null).count(),
                (int) list.stream().filter(o -> o.status() == OrderStatus.CANCELLED).count(),
                (int) list.stream().filter(OrderMetricsCalculator::pendingReport).count(),
                waitingTime("tat", "tat", list, OrderMetricsSnapshotDTO::orderedAt,
                        OrderMetricsSnapshotDTO::reportedAt).averageHours())));
        return rows;
    }

    private static List<ResourceUtilizationDTO> utilization(List<OrderMetricsSnapshotDTO> appointments,
                                                            List<ScheduleCapacitySnapshotDTO> capacity) {
        Map<String, int[]> slots = new TreeMap<>();          // resource -> {capacity, booked}
        Map<String, String[]> where = new LinkedHashMap<>();  // resource -> {location, modality}
        for (ScheduleCapacitySnapshotDTO s : capacity) {
            if (s == null || s.resourceId() == null) {
                continue;
            }
            int[] c = slots.computeIfAbsent(s.resourceId(), r -> new int[2]);
            c[0] += Math.max(0, s.totalSlots() - s.blockedSlots());
            c[1] += s.bookedSlots();
            where.putIfAbsent(s.resourceId(), new String[]{s.locationId(), s.modality()});
        }
        Map<String, Integer> mine = new TreeMap<>();
        for (OrderMetricsSnapshotDTO o : appointments) {
            mine.merge(o.resourceId(), 1, Integer::sum);
            slots.computeIfAbsent(o.resourceId(), r -> new int[2]);
            where.putIfAbsent(o.resourceId(), new String[]{o.locationId(),
                    o.modality() == null ? null : o.modality().name()});
        }
        List<ResourceUtilizationDTO> rows = new ArrayList<>();
        slots.forEach((resource, c) -> {
            int own = mine.getOrDefault(resource, 0);
            String[] w = where.get(resource);
            rows.add(new ResourceUtilizationDTO(resource, w[0], w[1], c[0], c[1], own,
                    percent(c[1], c[0]), percent(own, c[0])));
        });
        return rows;
    }

    static FollowUpAdherenceDTO adherence(List<FollowUpSnapshotDTO> followUps, Criteria criteria, LocalDate today) {
        Map<String, List<FollowUpSnapshotDTO>> byPlan = new LinkedHashMap<>();
        for (FollowUpSnapshotDTO f : followUps) {
            byPlan.computeIfAbsent(f.planId(), p -> new ArrayList<>()).add(f);
        }
        int due = 0;
        int adhered = 0;
        int upcoming = 0;
        for (List<FollowUpSnapshotDTO> plan : byPlan.values()) {
            plan.sort(Comparator.comparingInt(FollowUpSnapshotDTO::sequence));
            List<LocalDate> bookings = new ArrayList<>(plan.get(0).planBookingDates());
            bookings.sort(Comparator.naturalOrder());
            for (FollowUpSnapshotDTO f : plan) {
                if (f.status() == FollowUpStatus.CANCELLED) {
                    continue;
                }
                // matched in sequence order, also outside the period, so a booking is never counted twice
                LocalDate booked = matchBooking(f.dueDate(), bookings);
                if (!inRange(f.dueDate(), criteria)) {
                    continue;
                }
                if (f.dueDate().isAfter(today)) {
                    upcoming++;
                    continue;
                }
                due++;
                if (booked != null || f.status() == FollowUpStatus.SCHEDULED) {
                    adhered++;
                }
            }
        }
        return new FollowUpAdherenceDTO(true, due, adhered, due - adhered, upcoming, percent(adhered, due),
                ADHERENCE_TOLERANCE_DAYS, null);
    }

    /** Keeps only the counts that do not depend on bookings. */
    static FollowUpAdherenceDTO notAvailable(FollowUpAdherenceDTO counted) {
        return new FollowUpAdherenceDTO(false, counted.due(), 0, 0, counted.upcoming(), 0.0,
                ADHERENCE_TOLERANCE_DAYS, FollowUpAdherenceDTO.NOT_TRACKED_NOTE);
    }

    /** Takes (and removes) the first booking within the tolerance window around the due date. */
    private static LocalDate matchBooking(LocalDate dueDate, List<LocalDate> bookings) {
        if (dueDate == null) {
            return null;
        }
        LocalDate earliest = dueDate.minusDays(ADHERENCE_TOLERANCE_DAYS);
        LocalDate latest = dueDate.plusDays(ADHERENCE_TOLERANCE_DAYS);
        for (int i = 0; i < bookings.size(); i++) {
            LocalDate d = bookings.get(i);
            if (d != null && !d.isBefore(earliest) && !d.isAfter(latest)) {
                return bookings.remove(i);
            }
        }
        return null;
    }

    private static double percent(int part, int whole) {
        return whole == 0 ? 0.0 : round2(part * 100.0 / whole);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
