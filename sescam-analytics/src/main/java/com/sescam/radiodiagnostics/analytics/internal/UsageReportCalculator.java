package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventBatchDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Counts audited events into the metrics and breakdown of a usage report (UC-ADM-05). */
public class UsageReportCalculator {

    public static final String ACCESS_DENIED_SUFFIX = "_ACCESS_DENIED";
    public static final String FAILED_SUFFIX = "_FAILED";

    private final UsageModuleClassifier classifier;

    public UsageReportCalculator(UsageModuleClassifier classifier) {
        this.classifier = Objects.requireNonNull(classifier, "classifier must not be null");
    }

    /** Result of a calculation: {@code matchingEvents} is zero when the report is empty. */
    public record Result(int matchingEvents, List<OperationalMetricDTO> metrics,
                         List<UsageBreakdownRowDTO> breakdown) {
    }

    public Result calculate(UsageEventBatchDTO batch, UsageReportRequestDTO request, ZoneId zone) {
        UsageGrouping grouping = request.grouping() == null ? UsageGrouping.DAY : request.grouping();
        List<Entry> matching = new ArrayList<>();
        for (UsageEventDTO event : batch.events()) {
            if (event == null || event.timestamp() == null || event.action() == null) {
                continue;
            }
            LocalDate day = event.timestamp().atZone(zone).toLocalDate();
            if (day.isBefore(request.fromDate()) || day.isAfter(request.toDate())) {
                continue;
            }
            String action = event.action().trim().toUpperCase(Locale.ROOT);
            if (!matchesType(request.reportType(), action)) {
                continue;
            }
            UsageModule module = classifier.moduleOf(action);
            if (request.module() != null && request.module() != module) {
                continue;
            }
            matching.add(new Entry(day, module, action, event.actorId()));
        }
        if (matching.isEmpty()) {
            return new Result(0, List.of(), List.of());
        }
        List<OperationalMetricDTO> metrics = List.of(
                metric("total_actions", "Audited actions", matching.size(), "actions"),
                metric("distinct_users", "Distinct active users", distinctUsers(matching), "users"),
                metric("access_denials", "Access denials", count(matching, true), "actions"),
                metric("failed_operations", "Failed operations", count(matching, false), "actions"));
        return new Result(matching.size(), metrics, breakdown(matching, grouping, request));
    }

    private static boolean matchesType(UsageReportType type, String action) {
        return switch (type) {
            case ACCESS_DENIALS -> action.endsWith(ACCESS_DENIED_SUFFIX);
            case FAILED_OPERATIONS -> action.endsWith(FAILED_SUFFIX);
            case SYSTEM_ACTIVITY -> true;
        };
    }

    private List<UsageBreakdownRowDTO> breakdown(List<Entry> entries, UsageGrouping grouping,
                                                 UsageReportRequestDTO request) {
        Map<String, List<Entry>> groups = new LinkedHashMap<>();
        switch (grouping) {
            case DAY -> {
                for (LocalDate d = request.fromDate(); !d.isAfter(request.toDate()); d = d.plusDays(1)) {
                    groups.put(d.toString(), new ArrayList<>());
                }
                entries.forEach(e -> groups.get(e.day().toString()).add(e));
            }
            case MODULE -> {
                Map<UsageModule, List<Entry>> byModule = new TreeMap<>();
                entries.forEach(e -> byModule.computeIfAbsent(e.module(), k -> new ArrayList<>()).add(e));
                byModule.forEach((m, list) -> groups.put(m.name(), list));
            }
            case ACTION -> {
                Map<String, List<Entry>> byAction = new LinkedHashMap<>();
                entries.forEach(e -> byAction.computeIfAbsent(e.action(), k -> new ArrayList<>()).add(e));
                byAction.entrySet().stream()
                        .sorted(Comparator.<Map.Entry<String, List<Entry>>>comparingInt(e -> -e.getValue().size())
                                .thenComparing(Map.Entry::getKey))
                        .forEach(e -> groups.put(e.getKey(), e.getValue()));
            }
        }
        List<UsageBreakdownRowDTO> rows = new ArrayList<>();
        groups.forEach((name, list) -> rows.add(new UsageBreakdownRowDTO(
                name, list.size(), distinctUsers(list), count(list, true), count(list, false))));
        return rows;
    }

    private static long distinctUsers(List<Entry> entries) {
        Set<String> users = new HashSet<>();
        for (Entry e : entries) {
            if (e.actorId() != null && !e.actorId().isBlank()) {
                users.add(e.actorId().trim());
            }
        }
        return users.size();
    }

    private static long count(List<Entry> entries, boolean denials) {
        String suffix = denials ? ACCESS_DENIED_SUFFIX : FAILED_SUFFIX;
        return entries.stream().filter(e -> e.action().endsWith(suffix)).count();
    }

    private static OperationalMetricDTO metric(String key, String label, long value, String unit) {
        return new OperationalMetricDTO(key, label, value, unit);
    }

    private record Entry(LocalDate day, UsageModule module, String action, String actorId) {
    }
}
