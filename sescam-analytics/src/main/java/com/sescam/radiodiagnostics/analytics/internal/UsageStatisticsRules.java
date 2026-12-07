package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.UsageReportRequestDTO;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Validation of usage report requests (UC-ADM-05, A3). */
public class UsageStatisticsRules {

    /** Names of the invalid request fields, without duplicates, in a stable order. */
    public List<String> invalidFields(UsageReportRequestDTO request, LocalDate today) {
        Set<String> invalid = new LinkedHashSet<>();
        if (request.reportType() == null) {
            invalid.add("reportType");
        }
        LocalDate from = request.fromDate();
        LocalDate to = request.toDate();
        if (from == null) {
            invalid.add("fromDate");
        }
        if (to == null) {
            invalid.add("toDate");
        }
        if (from != null && to != null) {
            if (from.isAfter(to)) {
                invalid.add("fromDate");
                invalid.add("toDate");
            } else if (ChronoUnit.DAYS.between(from, to) + 1 > UsageReportRequestDTO.MAX_PERIOD_DAYS) {
                invalid.add("fromDate");
                invalid.add("toDate");
            }
        }
        if (to != null && to.isAfter(today)) {
            invalid.add("toDate");
        }
        return new ArrayList<>(invalid);
    }

    /** Explains how to narrow the request so that it can be generated (A3). */
    public String narrowingHint(List<String> fields) {
        return "Invalid usage statistics request (" + String.join(", ", fields) + "). Choose a period of at most "
                + UsageReportRequestDTO.MAX_PERIOD_DAYS
                + " days that does not end in the future, or filter by module.";
    }
}
