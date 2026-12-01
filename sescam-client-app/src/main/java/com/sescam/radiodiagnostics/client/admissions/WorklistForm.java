package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Filter and validation state for the UC-AAD-04 daily worklist view. */
public class WorklistForm {

    private LocalDate date;
    private String resourceId;
    private String modality;
    private String status;

    public Map<String, String> validate() {
        Map<String, String> errors = new LinkedHashMap<>();
        if (date == null) errors.put("date", "Select an operational date.");
        if (status != null && !status.isBlank()) {
            try {
                WorklistStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                errors.put("status", "Select a valid operational worklist status.");
            }
        }
        return errors;
    }

    /** Applies optional display filters only after the server has enforced the actor's access scope. */
    public boolean matches(WorklistItemDTO item) {
        if (item == null) return false;
        if (!isBlank(resourceId) && !equalsIgnoreCase(resourceId, item.resourceId())) return false;
        if (!isBlank(modality) && !equalsIgnoreCase(modality, item.modality())) return false;
        WorklistStatus selected = selectedStatus();
        return selected == null || selected == item.operationalStatus();
    }

    public WorklistStatus selectedStatus() {
        if (isBlank(status)) return null;
        try {
            return WorklistStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** The server transition contract; used to display the permitted next states (UC-AAD-04 A3). */
    public static List<WorklistStatus> permittedStatuses(WorklistStatus current) {
        if (current == null) return List.of();
        return switch (current) {
            case SCHEDULED -> List.of(WorklistStatus.ARRIVED, WorklistStatus.EXCEPTION);
            case ARRIVED -> List.of(WorklistStatus.IN_PROGRESS, WorklistStatus.EXCEPTION);
            case IN_PROGRESS -> List.of(WorklistStatus.COMPLETED, WorklistStatus.EXCEPTION);
            case EXCEPTION -> List.of(WorklistStatus.ARRIVED, WorklistStatus.IN_PROGRESS, WorklistStatus.COMPLETED);
            case COMPLETED -> List.of();
        };
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        return right != null && left.trim().equalsIgnoreCase(right.trim());
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }

    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public String getResourceId() { return resourceId; }
    public void setResourceId(String resourceId) { this.resourceId = resourceId; }
    public String getModality() { return modality; }
    public void setModality(String modality) { this.modality = modality; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
