package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Validation and normalization of the UC-PHY-06 filters (step 2). */
public class MetricsFilterRules {

    private static final String CODE_PATTERN = "[A-Za-z0-9_\\-]{1,64}";

    /** Names of the invalid filter fields; empty when the filter is valid. */
    public List<String> invalidFields(MetricsFilterDTO filter) {
        List<String> invalid = new ArrayList<>();
        if (filter == null) {
            invalid.add("filter");
            return invalid;
        }
        if (filter.fromDate() == null) {
            invalid.add("fromDate");
        }
        if (filter.toDate() == null) {
            invalid.add("toDate");
        }
        if (filter.fromDate() != null && filter.toDate() != null) {
            if (filter.toDate().isBefore(filter.fromDate())) {
                invalid.add("toDate");
            } else if (ChronoUnit.DAYS.between(filter.fromDate(), filter.toDate()) > MetricsFilterDTO.MAX_RANGE_DAYS) {
                invalid.add("dateRange");
            }
        }
        if (filter.examTypeCode() != null && !filter.examTypeCode().isBlank()
                && !filter.examTypeCode().trim().matches(CODE_PATTERN)) {
            invalid.add("examTypeCode");
        }
        return invalid;
    }

    /** Procedure type code trimmed and upper-cased; {@code null} when blank (no filter). */
    public String normalizeExamTypeCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
