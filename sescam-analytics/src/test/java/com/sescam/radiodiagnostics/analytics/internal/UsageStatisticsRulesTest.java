package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageReportType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class UsageStatisticsRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);
    private final UsageStatisticsRules rules = new UsageStatisticsRules();

    private static UsageReportRequestDTO req(UsageReportType type, LocalDate from, LocalDate to) {
        return new UsageReportRequestDTO(type, from, to, null, null, "admin-1", "SYSTEM_ADMINISTRATOR");
    }

    @Test
    void validRequestHasNoInvalidFields() {
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY,
                LocalDate.of(2026, 12, 1), TODAY), TODAY)).isEmpty();
    }

    @Test
    void missingFieldsAreReportedInStableOrder() {
        assertThat(rules.invalidFields(req(null, null, null), TODAY))
                .containsExactly("reportType", "fromDate", "toDate");
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY, null, TODAY), TODAY))
                .containsExactly("fromDate");
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY, TODAY, null), TODAY))
                .containsExactly("toDate");
    }

    @Test
    void fromAfterToFlagsBothDates() {
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY,
                LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1)), TODAY))
                .containsExactly("fromDate", "toDate");
    }

    @Test
    void futureEndFlagsToDateOnlyOnce() {
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY,
                TODAY, TODAY.plusDays(1)), TODAY)).containsExactly("toDate");
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY,
                TODAY.plusDays(3), TODAY.plusDays(1)), TODAY)).containsExactly("fromDate", "toDate");
    }

    @Test
    void periodOfExactlyThirtyOneDaysIsAcceptedAndThirtyTwoIsNot() {
        LocalDate to = TODAY;
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY, to.minusDays(30), to), TODAY)).isEmpty();
        assertThat(rules.invalidFields(req(UsageReportType.SYSTEM_ACTIVITY, to.minusDays(31), to), TODAY))
                .containsExactly("fromDate", "toDate");
    }

    @Test
    void hintExplainsHowToNarrowTheRequest() {
        String hint = rules.narrowingHint(java.util.List.of("fromDate", "toDate"));
        assertThat(hint).contains("fromDate, toDate")
                .contains("Choose a period of at most 31 days that does not end in the future, or filter by module.");
    }
}
