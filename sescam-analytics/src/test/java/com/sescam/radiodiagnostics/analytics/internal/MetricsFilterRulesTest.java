package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsFilterRulesTest {

    private final MetricsFilterRules rules = new MetricsFilterRules();
    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    private static MetricsFilterDTO filter(LocalDate from, LocalDate to, String exam) {
        return new MetricsFilterDTO(from, to, null, exam, null, "phy-1", "PHYSICIAN");
    }

    @Test
    void acceptsAValidFilter() {
        assertThat(rules.invalidFields(filter(DAY, DAY.plusDays(30), "CT-HEAD"))).isEmpty();
        assertThat(rules.invalidFields(filter(DAY, DAY, " "))).isEmpty();
    }

    @Test
    void rejectsMissingReversedAndTooLongRanges() {
        assertThat(rules.invalidFields(null)).containsExactly("filter");
        assertThat(rules.invalidFields(filter(null, null, null))).containsExactly("fromDate", "toDate");
        assertThat(rules.invalidFields(filter(DAY, DAY.minusDays(1), null))).containsExactly("toDate");
        assertThat(rules.invalidFields(filter(DAY, DAY.plusDays(367), null))).containsExactly("dateRange");
    }

    @Test
    void rejectsIllegalProcedureCodes() {
        assertThat(rules.invalidFields(filter(DAY, DAY, "CT HEAD; DROP"))).containsExactly("examTypeCode");
        assertThat(rules.invalidFields(filter(DAY, DAY, "X".repeat(65)))).containsExactly("examTypeCode");
    }

    @Test
    void normalizesProcedureCodes() {
        assertThat(rules.normalizeExamTypeCode(" ct-head ")).isEqualTo("CT-HEAD");
        assertThat(rules.normalizeExamTypeCode("  ")).isNull();
        assertThat(rules.normalizeExamTypeCode(null)).isNull();
    }
}
