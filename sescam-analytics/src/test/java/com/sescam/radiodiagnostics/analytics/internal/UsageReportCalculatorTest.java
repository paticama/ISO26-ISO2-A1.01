package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.OperationalMetricDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageBreakdownRowDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventBatchDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UsageReportCalculatorTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 3);

    private final UsageReportCalculator calculator = new UsageReportCalculator(new UsageModuleClassifier());

    private static UsageEventDTO ev(String ts, String actor, String action) {
        return new UsageEventDTO(Instant.parse(ts), actor, action);
    }

    private static UsageReportRequestDTO req(UsageReportType type, UsageGrouping grouping, UsageModule module) {
        return new UsageReportRequestDTO(type, FROM, TO, grouping, module, "admin-1", "SYSTEM_ADMINISTRATOR");
    }

    private static UsageEventBatchDTO batch() {
        return new UsageEventBatchDTO(List.of(
                ev("2026-12-01T09:00:00Z", "u1", "ORDER_CREATED"),
                ev("2026-12-01T10:00:00Z", "u2", "ORDER_CREATED"),
                ev("2026-12-01T11:00:00Z", "u2", "ORDER_ACCESS_DENIED"),
                ev("2026-12-03T09:00:00Z", "u1", "BOOKING_CREATION_FAILED"),
                ev("2026-12-03T10:00:00Z", "u3", "PACS_CONNECTION_FAILED"),
                ev("2026-11-30T09:00:00Z", "u9", "ORDER_CREATED"),
                ev("2026-12-04T09:00:00Z", "u9", "ORDER_CREATED")), List.of());
    }

    private static double metric(UsageReportCalculator.Result r, String key) {
        return r.metrics().stream().filter(m -> m.key().equals(key)).findFirst().orElseThrow().value();
    }

    @Test
    void systemActivityCountsAllEventsInThePeriod() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), MADRID);

        assertThat(r.matchingEvents()).isEqualTo(5);
        assertThat(metric(r, "total_actions")).isEqualTo(5);
        assertThat(metric(r, "distinct_users")).isEqualTo(3);
        assertThat(metric(r, "access_denials")).isEqualTo(1);
        assertThat(metric(r, "failed_operations")).isEqualTo(2);
        OperationalMetricDTO first = r.metrics().get(0);
        assertThat(first.label()).isEqualTo("Audited actions");
        assertThat(first.unit()).isEqualTo("actions");
    }

    @Test
    void dayGroupingIncludesDaysWithoutActivityInOrder() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), MADRID);

        assertThat(r.breakdown()).extracting(UsageBreakdownRowDTO::group)
                .containsExactly("2026-12-01", "2026-12-02", "2026-12-03");
        assertThat(r.breakdown().get(0)).isEqualTo(new UsageBreakdownRowDTO("2026-12-01", 3, 2, 1, 0));
        assertThat(r.breakdown().get(1)).isEqualTo(new UsageBreakdownRowDTO("2026-12-02", 0, 0, 0, 0));
        assertThat(r.breakdown().get(2)).isEqualTo(new UsageBreakdownRowDTO("2026-12-03", 2, 2, 0, 2));
    }

    @Test
    void nullGroupingDefaultsToDay() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.SYSTEM_ACTIVITY, null, null), MADRID);
        assertThat(r.breakdown()).hasSize(3);
    }

    @Test
    void moduleGroupingListsModulesWithActivityInEnumOrder() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.MODULE, null), MADRID);

        assertThat(r.breakdown()).extracting(UsageBreakdownRowDTO::group)
                .containsExactly("ORDERS", "ADMISSIONS", "DIAGNOSTICS");
        assertThat(r.breakdown().get(0).actions()).isEqualTo(3);
    }

    @Test
    void actionGroupingSortsByCountThenName() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.ACTION, null), MADRID);

        assertThat(r.breakdown()).extracting(UsageBreakdownRowDTO::group).containsExactly(
                "ORDER_CREATED", "BOOKING_CREATION_FAILED", "ORDER_ACCESS_DENIED", "PACS_CONNECTION_FAILED");
    }

    @Test
    void accessDenialsReportKeepsOnlyDeniedActions() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.ACCESS_DENIALS, UsageGrouping.ACTION, null), MADRID);

        assertThat(r.matchingEvents()).isEqualTo(1);
        assertThat(metric(r, "total_actions")).isEqualTo(1);
        assertThat(metric(r, "access_denials")).isEqualTo(1);
        assertThat(metric(r, "failed_operations")).isZero();
    }

    @Test
    void failedOperationsReportKeepsOnlyFailedActions() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.FAILED_OPERATIONS, UsageGrouping.MODULE, null), MADRID);

        assertThat(r.matchingEvents()).isEqualTo(2);
        assertThat(r.breakdown()).extracting(UsageBreakdownRowDTO::group).containsExactly("ADMISSIONS", "DIAGNOSTICS");
    }

    @Test
    void moduleFilterKeepsOnlyThatModule() {
        UsageReportCalculator.Result r = calculator.calculate(batch(),
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.ACTION, UsageModule.ORDERS), MADRID);

        assertThat(r.matchingEvents()).isEqualTo(3);
    }

    @Test
    void daysAreTakenInMadridTime() {
        UsageEventBatchDTO b = new UsageEventBatchDTO(List.of(
                ev("2026-12-01T23:30:00Z", "u1", "ORDER_CREATED"),   // 00:30 on 2 Dec in Madrid
                ev("2026-11-30T23:30:00Z", "u1", "ORDER_CREATED")),  // 00:30 on 1 Dec in Madrid
                List.of());
        UsageReportCalculator.Result r = calculator.calculate(b,
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), MADRID);

        assertThat(r.breakdown().get(0).actions()).isEqualTo(1);
        assertThat(r.breakdown().get(1).actions()).isEqualTo(1);
    }

    @Test
    void noMatchingEventsGivesEmptyMetricsAndBreakdown() {
        UsageReportCalculator.Result r = calculator.calculate(new UsageEventBatchDTO(List.of(), List.of()),
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), MADRID);

        assertThat(r.matchingEvents()).isZero();
        assertThat(r.metrics()).isEmpty();
        assertThat(r.breakdown()).isEmpty();
    }

    @Test
    void incompleteEventsAreIgnoredAndBlankActorsAreNotCountedAsUsers() {
        UsageEventBatchDTO b = new UsageEventBatchDTO(List.of(
                new UsageEventDTO(null, "u1", "ORDER_CREATED"),
                new UsageEventDTO(Instant.parse("2026-12-01T09:00:00Z"), "u1", null),
                ev("2026-12-01T09:00:00Z", " ", "ORDER_CREATED"),
                ev("2026-12-01T09:00:00Z", null, "order_created")), null);
        UsageReportCalculator.Result r = calculator.calculate(b,
                req(UsageReportType.SYSTEM_ACTIVITY, UsageGrouping.DAY, null), MADRID);

        assertThat(r.matchingEvents()).isEqualTo(2);
        assertThat(metric(r, "distinct_users")).isZero();
    }
}
