package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.OperationalReportRequestDTO;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Validation and filter-normalization rules for operational reports (UC-AAD-06 A2). */
public class OperationalReportRules {

    public static final long MAX_RANGE_DAYS = 366;

    public List<String> invalidFields(OperationalReportRequestDTO request) {
        List<String> invalid = new ArrayList<>();
        if (request == null) {
            invalid.add("request");
            return invalid;
        }
        if (request.reportType() == null) {
            invalid.add("reportType");
        }
        if (request.fromDate() == null) {
            invalid.add("fromDate");
        }
        if (request.toDate() == null) {
            invalid.add("toDate");
        }
        if (request.fromDate() != null && request.toDate() != null) {
            if (request.toDate().isBefore(request.fromDate())) {
                invalid.add("toDate");
            } else if (ChronoUnit.DAYS.between(request.fromDate(), request.toDate()) > MAX_RANGE_DAYS) {
                invalid.add("dateRange");
            }
        }
        if (hasIllegalChars(request.modality())) {
            invalid.add("modality");
        }
        if (hasIllegalChars(request.resourceId())) {
            invalid.add("resourceId");
        }
        if (hasIllegalChars(request.locationId())) {
            invalid.add("locationId");
        }
        return invalid;
    }

    public String normalizeUpper(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    public String normalizeTrim(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static boolean hasIllegalChars(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim();
        return trimmed.length() > 64 || !trimmed.matches("[A-Za-z0-9_\\-]+");
    }
}
