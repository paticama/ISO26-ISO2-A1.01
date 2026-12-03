package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.BookingOutcomeSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.WaitlistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.analytics.WorklistSnapshotEntryDTO;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Pure read-only calculation engine for UC-AAD-06 operational metrics:
 * workload, occupancy, waiting times, cancellations, capacity, and booking outcomes.
 */
public class OperationalMetricsCalculator {

    public record CalculationResult(
            List<OperationalMetricDTO> metrics,
            List<OperationalBreakdownRowDTO> breakdown
    ) {
    }

    public CalculationResult calculate(OperationalReportType reportType,
                                       List<ScheduleCapacitySnapshotDTO> schedules,
                                       List<BookingOutcomeSnapshotDTO> bookings,
                                       List<WaitlistSnapshotEntryDTO> waitlist,
                                       List<WorklistSnapshotEntryDTO> worklist,
                                       Instant referenceNow) {
        int totalSlots = schedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::totalSlots).sum();
        int bookedSlots = schedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::bookedSlots).sum();
        int blockedSlots = schedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::blockedSlots).sum();
        int availableSlots = schedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::availableSlots).sum();
        int usableSlots = Math.max(0, totalSlots - blockedSlots);
        double occupancyPct = usableSlots == 0 ? 0.0 : round2((bookedSlots * 100.0) / usableSlots);

        int totalBookings = bookings.size();
        int cancelledBookings = (int) bookings.stream().filter(b -> isStatus(b.status(), "CANCELLED")).count();
        int executedBookings = (int) bookings.stream().filter(b -> isStatus(b.status(), "EXECUTED")).count();
        int activeBookings = totalBookings - cancelledBookings - executedBookings;
        double cancellationPct = totalBookings == 0 ? 0.0 : round2((cancelledBookings * 100.0) / totalBookings);
        double completionPct = totalBookings == 0 ? 0.0 : round2((executedBookings * 100.0) / totalBookings);

        int waitlistCount = waitlist.size();
        double avgWaitHours = averageWaitHours(waitlist, referenceNow);

        int worklistTotal = worklist.size();
        int worklistNoShow = (int) worklist.stream().filter(w -> isStatus(w.status(), "NO_SHOW")).count();
        int worklistCompleted = (int) worklist.stream().filter(w -> isStatus(w.status(), "COMPLETED")).count();

        List<OperationalMetricDTO> metrics = selectMetrics(
                reportType,
                totalSlots, bookedSlots, blockedSlots, availableSlots, occupancyPct,
                totalBookings, activeBookings, cancelledBookings, executedBookings, cancellationPct, completionPct,
                waitlistCount, avgWaitHours,
                worklistTotal, worklistCompleted, worklistNoShow
        );

        List<OperationalBreakdownRowDTO> breakdown = buildModalityBreakdown(
                schedules, bookings, waitlist, referenceNow);

        return new CalculationResult(metrics, breakdown);
    }

    private List<OperationalMetricDTO> selectMetrics(OperationalReportType type,
                                                     int totalSlots, int bookedSlots, int blockedSlots,
                                                     int availableSlots, double occupancyPct,
                                                     int totalBookings, int activeBookings, int cancelledBookings,
                                                     int executedBookings, double cancellationPct, double completionPct,
                                                     int waitlistCount, double avgWaitHours,
                                                     int worklistTotal, int worklistCompleted, int worklistNoShow) {
        List<OperationalMetricDTO> list = new ArrayList<>();
        switch (type) {
            case WORKLOAD -> {
                list.add(new OperationalMetricDTO("worklist_total", "Operational Worklist Items", worklistTotal, "items"));
                list.add(new OperationalMetricDTO("worklist_completed", "Completed Worklist Items", worklistCompleted, "items"));
                list.add(new OperationalMetricDTO("worklist_no_show", "No-Show Worklist Items", worklistNoShow, "items"));
                list.add(new OperationalMetricDTO("bookings_executed", "Executed Examinations", executedBookings, "bookings"));
            }
            case OCCUPANCY -> {
                list.add(new OperationalMetricDTO("occupancy_rate", "Slot Occupancy Rate", occupancyPct, "%"));
                list.add(new OperationalMetricDTO("slots_booked", "Booked Slots", bookedSlots, "slots"));
                list.add(new OperationalMetricDTO("slots_available", "Available Slots", availableSlots, "slots"));
                list.add(new OperationalMetricDTO("slots_total", "Total Scheduled Slots", totalSlots, "slots"));
            }
            case WAITING_TIMES -> {
                list.add(new OperationalMetricDTO("waitlist_count", "Active Waitlist Entries", waitlistCount, "entries"));
                list.add(new OperationalMetricDTO("avg_wait_hours", "Average Waiting Time", avgWaitHours, "hours"));
            }
            case CANCELLATIONS -> {
                list.add(new OperationalMetricDTO("bookings_cancelled", "Cancelled Bookings", cancelledBookings, "bookings"));
                list.add(new OperationalMetricDTO("cancellation_rate", "Cancellation Rate", cancellationPct, "%"));
                list.add(new OperationalMetricDTO("worklist_no_show", "No-Show Count", worklistNoShow, "items"));
            }
            case CAPACITY -> {
                list.add(new OperationalMetricDTO("slots_total", "Total Capacity Slots", totalSlots, "slots"));
                list.add(new OperationalMetricDTO("slots_available", "Remaining Available Slots", availableSlots, "slots"));
                list.add(new OperationalMetricDTO("slots_blocked", "Blocked Slots", blockedSlots, "slots"));
                list.add(new OperationalMetricDTO("occupancy_rate", "Capacity Utilization", occupancyPct, "%"));
            }
            case BOOKING_OUTCOMES -> {
                list.add(new OperationalMetricDTO("bookings_total", "Total Bookings", totalBookings, "bookings"));
                list.add(new OperationalMetricDTO("bookings_active", "Active / Upcoming Bookings", activeBookings, "bookings"));
                list.add(new OperationalMetricDTO("bookings_executed", "Executed Bookings", executedBookings, "bookings"));
                list.add(new OperationalMetricDTO("bookings_cancelled", "Cancelled Bookings", cancelledBookings, "bookings"));
                list.add(new OperationalMetricDTO("completion_rate", "Booking Completion Rate", completionPct, "%"));
            }
            case COMPREHENSIVE -> {
                list.add(new OperationalMetricDTO("slots_total", "Total Capacity Slots", totalSlots, "slots"));
                list.add(new OperationalMetricDTO("occupancy_rate", "Slot Occupancy Rate", occupancyPct, "%"));
                list.add(new OperationalMetricDTO("bookings_total", "Total Bookings", totalBookings, "bookings"));
                list.add(new OperationalMetricDTO("bookings_executed", "Executed Bookings", executedBookings, "bookings"));
                list.add(new OperationalMetricDTO("cancellation_rate", "Cancellation Rate", cancellationPct, "%"));
                list.add(new OperationalMetricDTO("waitlist_count", "Active Waitlist Entries", waitlistCount, "entries"));
                list.add(new OperationalMetricDTO("avg_wait_hours", "Average Waiting Time", avgWaitHours, "hours"));
                list.add(new OperationalMetricDTO("worklist_total", "Operational Worklist Items", worklistTotal, "items"));
            }
        }
        return list;
    }

    private List<OperationalBreakdownRowDTO> buildModalityBreakdown(List<ScheduleCapacitySnapshotDTO> schedules,
                                                                    List<BookingOutcomeSnapshotDTO> bookings,
                                                                    List<WaitlistSnapshotEntryDTO> waitlist,
                                                                    Instant referenceNow) {
        Set<String> modalities = new TreeSet<>();
        schedules.forEach(s -> modalities.add(normalizeModality(s.modality())));
        bookings.forEach(b -> modalities.add(normalizeModality(b.modality())));
        waitlist.forEach(w -> modalities.add(normalizeModality(w.modality())));

        Map<String, List<ScheduleCapacitySnapshotDTO>> schedulesByMod = schedules.stream()
                .collect(Collectors.groupingBy(s -> normalizeModality(s.modality())));
        Map<String, List<BookingOutcomeSnapshotDTO>> bookingsByMod = bookings.stream()
                .collect(Collectors.groupingBy(b -> normalizeModality(b.modality())));
        Map<String, List<WaitlistSnapshotEntryDTO>> waitlistByMod = waitlist.stream()
                .collect(Collectors.groupingBy(w -> normalizeModality(w.modality())));

        List<OperationalBreakdownRowDTO> rows = new ArrayList<>();
        for (String mod : modalities) {
            List<ScheduleCapacitySnapshotDTO> modSchedules = schedulesByMod.getOrDefault(mod, List.of());
            List<BookingOutcomeSnapshotDTO> modBookings = bookingsByMod.getOrDefault(mod, List.of());
            List<WaitlistSnapshotEntryDTO> modWaitlist = waitlistByMod.getOrDefault(mod, List.of());

            int total = modSchedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::totalSlots).sum();
            int booked = modSchedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::bookedSlots).sum();
            int blocked = modSchedules.stream().mapToInt(ScheduleCapacitySnapshotDTO::blockedSlots).sum();
            int usable = Math.max(0, total - blocked);
            double occ = usable == 0 ? 0.0 : round2((booked * 100.0) / usable);

            int bCount = modBookings.size();
            int cancelled = (int) modBookings.stream().filter(b -> isStatus(b.status(), "CANCELLED")).count();
            int executed = (int) modBookings.stream().filter(b -> isStatus(b.status(), "EXECUTED")).count();
            double avgWait = averageWaitHours(modWaitlist, referenceNow);

            rows.add(new OperationalBreakdownRowDTO(
                    "MODALITY", mod, total, bCount, cancelled, executed, modWaitlist.size(), occ, avgWait));
        }
        return rows;
    }

    private static double averageWaitHours(List<WaitlistSnapshotEntryDTO> waitlist, Instant referenceNow) {
        List<Double> hours = waitlist.stream()
                .filter(w -> w.orderedAt() != null)
                .map(w -> Math.max(0.0, Duration.between(w.orderedAt(), referenceNow).toMinutes() / 60.0))
                .toList();
        if (hours.isEmpty()) {
            return 0.0;
        }
        double sum = hours.stream().mapToDouble(Double::doubleValue).sum();
        return round2(sum / hours.size());
    }

    private static boolean isStatus(String actual, String expected) {
        return actual != null && actual.trim().equalsIgnoreCase(expected);
    }

    private static String normalizeModality(String modality) {
        return modality == null || modality.isBlank() ? "UNSPECIFIED" : modality.trim().toUpperCase(Locale.ROOT);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
