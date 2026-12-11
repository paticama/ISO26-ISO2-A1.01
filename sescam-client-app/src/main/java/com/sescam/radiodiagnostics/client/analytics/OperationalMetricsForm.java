package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Filters of the operational metrics view (UC-PHY-06, step 2), checked before calling the server. Dates arrive as
 * text so that a wrong date is shown next to its field instead of failing the whole request.
 */
public class OperationalMetricsForm {

    static final int DEFAULT_DAYS = 30;
    private static final String CODE_PATTERN = "[A-Za-z0-9_\\-]{1,64}";

    private String fromDate;
    private String toDate;
    private ModalityType modality;
    private String examTypeCode;
    private PriorityLevel priority;

    /** First visit: the last {@value #DEFAULT_DAYS} days up to today. */
    public void applyDefaults(LocalDate today) {
        if (isBlank(fromDate) && isBlank(toDate)) {
            fromDate = today.minusDays(DEFAULT_DAYS).toString();
            toDate = today.toString();
        }
    }

    /** Field name → error message; empty when the filters are valid. */
    public Map<String, String> validate() {
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate from = parse(fromDate, "fromDate", errors);
        LocalDate to = parse(toDate, "toDate", errors);
        if (from != null && to != null) {
            if (to.isBefore(from)) {
                errors.put("toDate", "The end date must not be before the start date.");
            } else if (ChronoUnit.DAYS.between(from, to) > MetricsFilterDTO.MAX_RANGE_DAYS) {
                errors.put("toDate", "The period can be at most " + MetricsFilterDTO.MAX_RANGE_DAYS + " days.");
            }
        }
        if (!isBlank(examTypeCode) && !examTypeCode.trim().matches(CODE_PATTERN)) {
            errors.put("examTypeCode", "Use the procedure code of the catalogue (letters, digits, - or _).");
        }
        return errors;
    }

    /** Filter for the server. Call only on valid filters. */
    public MetricsFilterDTO toFilter(String actorId, String actorRole) {
        return new MetricsFilterDTO(LocalDate.parse(fromDate.trim()), LocalDate.parse(toDate.trim()), modality,
                isBlank(examTypeCode) ? null : examTypeCode.trim().toUpperCase(), priority, actorId, actorRole);
    }

    private static LocalDate parse(String value, String field, Map<String, String> errors) {
        if (isBlank(value)) {
            errors.put(field, "This date is mandatory.");
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            errors.put(field, "Use the date format yyyy-mm-dd.");
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getFromDate() {
        return fromDate;
    }

    public void setFromDate(String fromDate) {
        this.fromDate = fromDate;
    }

    public String getToDate() {
        return toDate;
    }

    public void setToDate(String toDate) {
        this.toDate = toDate;
    }

    public ModalityType getModality() {
        return modality;
    }

    public void setModality(ModalityType modality) {
        this.modality = modality;
    }

    public String getExamTypeCode() {
        return examTypeCode;
    }

    public void setExamTypeCode(String examTypeCode) {
        this.examTypeCode = examTypeCode;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public void setPriority(PriorityLevel priority) {
        this.priority = priority;
    }
}
