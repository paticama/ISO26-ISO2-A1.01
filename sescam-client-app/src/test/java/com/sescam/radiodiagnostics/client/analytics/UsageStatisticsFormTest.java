package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.ReportExportFormat;
import com.sescam.radiodiagnostics.common.analytics.UsageGrouping;
import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class UsageStatisticsFormTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    private static UsageStatisticsForm form(String type, String from, String to) {
        UsageStatisticsForm f = new UsageStatisticsForm();
        f.setReportType(type);
        f.setFromDate(from);
        f.setToDate(to);
        return f;
    }

    @Test
    void defaultsAreSystemActivityOfLastSevenDaysGroupedByDay() {
        UsageStatisticsForm f = UsageStatisticsForm.defaults(TODAY);
        assertThat(f.getReportType()).isEqualTo("SYSTEM_ACTIVITY");
        assertThat(f.getFromDate()).isEqualTo("2026-12-01");
        assertThat(f.getToDate()).isEqualTo("2026-12-07");
        assertThat(f.getGrouping()).isEqualTo("DAY");
        assertThat(f.getModule()).isNull();
        assertThat(f.validate(TODAY)).isEmpty();
    }

    @Test
    void missingReportTypeAndDatesAreRejected() {
        Map<String, String> errors = new UsageStatisticsForm().validate(TODAY);
        assertThat(errors).containsKeys("reportType", "fromDate", "toDate");
    }

    @Test
    void unknownReportTypeIsRejected() {
        assertThat(form("NOPE", "2026-12-01", "2026-12-07").validate(TODAY)).containsOnlyKeys("reportType");
    }

    @Test
    void nonIsoDatesAreRejected() {
        Map<String, String> errors = form("SYSTEM_ACTIVITY", "01/12/2026", "tomorrow").validate(TODAY);
        assertThat(errors).containsOnlyKeys("fromDate", "toDate");
        assertThat(errors.get("fromDate")).contains("yyyy-MM-dd");
    }

    @Test
    void fromAfterToIsRejected() {
        assertThat(form("SYSTEM_ACTIVITY", "2026-12-05", "2026-12-01").validate(TODAY)).containsOnlyKeys("fromDate");
    }

    @Test
    void endInTheFutureIsRejectedWithHint() {
        Map<String, String> errors = form("SYSTEM_ACTIVITY", "2026-12-05", "2026-12-08").validate(TODAY);
        assertThat(errors).containsOnlyKeys("toDate");
        assertThat(errors.get("toDate")).contains(UsageStatisticsForm.PERIOD_HINT);
    }

    @Test
    void futureEndIsRejectedEvenWhenStartIsMissing() {
        assertThat(form("SYSTEM_ACTIVITY", "", "2026-12-08").validate(TODAY)).containsKeys("fromDate", "toDate");
    }

    @Test
    void periodOf31DaysIsAcceptedAnd32IsRejected() {
        assertThat(form("SYSTEM_ACTIVITY", "2026-11-07", "2026-12-07").validate(TODAY)).isEmpty();
        Map<String, String> errors = form("SYSTEM_ACTIVITY", "2026-11-06", "2026-12-07").validate(TODAY);
        assertThat(errors).containsOnlyKeys("fromDate", "toDate");
        assertThat(errors.get("fromDate")).isEqualTo("The period is longer than 31 days. "
                + "Choose a period of at most 31 days that does not end in the future, or filter by module.");
    }

    @Test
    void unknownGroupingAndModuleAreRejected() {
        UsageStatisticsForm f = form("ACCESS_DENIALS", "2026-12-01", "2026-12-07");
        f.setGrouping("WEEK");
        f.setModule("BILLING");
        assertThat(f.validate(TODAY)).containsOnlyKeys("grouping", "module");
    }

    @Test
    void optionalFieldsAreAcceptedAndParsed() {
        UsageStatisticsForm f = form(" failed_operations ", "2026-12-01", "2026-12-07");
        f.setGrouping("module");
        f.setModule(" Security ");
        f.setFormat("json");
        assertThat(f.validate(TODAY)).isEmpty();
        UsageReportRequestDTO request = f.toRequest("admin-1", "ADMIN");
        assertThat(request.reportType()).isEqualTo(UsageReportType.FAILED_OPERATIONS);
        assertThat(request.grouping()).isEqualTo(UsageGrouping.MODULE);
        assertThat(request.module()).isEqualTo(UsageModule.SECURITY);
        assertThat(request.fromDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(request.toDate()).isEqualTo(TODAY);
        assertThat(request.actorId()).isEqualTo("admin-1");
        assertThat(f.parseFormat()).contains(ReportExportFormat.JSON);
    }

    @Test
    void blankOptionalFieldsParseToEmpty() {
        UsageStatisticsForm f = form("SYSTEM_ACTIVITY", "2026-12-01", "2026-12-07");
        f.setGrouping(" ");
        assertThat(f.parseGrouping()).isEmpty();
        assertThat(f.parseModule()).isEmpty();
        assertThat(f.toRequest("a", "ADMIN").grouping()).isNull();
    }

    @Test
    void formatDefaultsToCsvAndRejectsUnknown() {
        UsageStatisticsForm f = new UsageStatisticsForm();
        assertThat(f.hasValidFormat()).isTrue();
        assertThat(f.parseFormat()).contains(ReportExportFormat.CSV);
        f.setFormat("PDF");
        assertThat(f.hasValidFormat()).isFalse();
    }
}
