package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.OperationalReportType;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/** Form backing object for UC-AAD-06 operational report filters (A2 client-side validation). */
public class OperationalReportForm {

    private static final long MAX_RANGE_DAYS = 366;

    private String reportType = OperationalReportType.COMPREHENSIVE.name();

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fromDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate toDate;

    private String modality;
    private String resourceId;
    private String locationId;

    public OperationalReportType parsedReportType() {
        if (reportType == null || reportType.isBlank()) {
            return null;
        }
        try {
            return OperationalReportType.valueOf(reportType.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public Map<String, String> validate() {
        Map<String, String> errors = new LinkedHashMap<>();
        if (parsedReportType() == null) {
            errors.put("reportType", "Select a valid operational report type.");
        }
        if (fromDate == null) {
            errors.put("fromDate", "Start date is required.");
        }
        if (toDate == null) {
            errors.put("toDate", "End date is required.");
        }
        if (fromDate != null && toDate != null) {
            if (toDate.isBefore(fromDate)) {
                errors.put("toDate", "End date must be on or after start date.");
            } else if (ChronoUnit.DAYS.between(fromDate, toDate) > MAX_RANGE_DAYS) {
                errors.put("dateRange", "Reporting period cannot exceed 366 days.");
            }
        }
        if (hasIllegalChars(modality)) {
            errors.put("modality", "Modality contains invalid characters.");
        }
        if (hasIllegalChars(resourceId)) {
            errors.put("resourceId", "Resource ID contains invalid characters.");
        }
        if (hasIllegalChars(locationId)) {
            errors.put("locationId", "Location ID contains invalid characters.");
        }
        return errors;
    }

    private static boolean hasIllegalChars(String value) {
        if (value == null || value.isBlank()) return false;
        String trimmed = value.trim();
        return trimmed.length() > 64 || !trimmed.matches("[A-Za-z0-9_\\-]+");
    }

    public String getReportType() { return reportType; }
    public void setReportType(String reportType) { this.reportType = reportType; }

    public LocalDate getFromDate() { return fromDate; }
    public void setFromDate(LocalDate fromDate) { this.fromDate = fromDate; }

    public LocalDate getToDate() { return toDate; }
    public void setToDate(LocalDate toDate) { this.toDate = toDate; }

    public String getModality() { return modality; }
    public void setModality(String modality) { this.modality = modality; }

    public String getResourceId() { return resourceId; }
    public void setResourceId(String resourceId) { this.resourceId = resourceId; }

    public String getLocationId() { return locationId; }
    public void setLocationId(String locationId) { this.locationId = locationId; }
}
