package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.client.communication.PatientIncidentApiClient.SubmitIncidentPayload;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Form backing the "report an incident" page (UC-PAT-05). */
public class PatientIncidentForm {

    private String category;
    private String occurredOn;
    private String description;
    private String linkedItem;
    private boolean emergencyNoticeAcknowledged;

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getOccurredOn() { return occurredOn; }
    public void setOccurredOn(String occurredOn) { this.occurredOn = occurredOn; }
    public String getDescription() { return description; }
    public void setDescription(String description) {
        // Browsers send line breaks as CRLF but count them as one character (maxlength); count them as one too.
        this.description = description == null ? null : description.replace("\r\n", "\n");
    }
    public String getLinkedItem() { return linkedItem; }
    public void setLinkedItem(String linkedItem) { this.linkedItem = linkedItem; }
    public boolean isEmergencyNoticeAcknowledged() { return emergencyNoticeAcknowledged; }
    public void setEmergencyNoticeAcknowledged(boolean value) { this.emergencyNoticeAcknowledged = value; }

    /** Validates the form (A1, A2); returns field to message in insertion order. */
    public Map<String, String> validate(LocalDate today) {
        Map<String, String> errors = new LinkedHashMap<>();
        PatientIncidentCategory parsedCategory = parseCategory();
        if (isBlank(category)) {
            errors.put("category", "Choose a category.");
        } else if (parsedCategory == null) {
            errors.put("category", "Choose a valid category.");
        }
        if (isBlank(occurredOn)) {
            errors.put("occurredOn", "Enter the date of the incident.");
        } else {
            LocalDate date = parseDate();
            if (date == null) {
                errors.put("occurredOn", "Enter a valid date.");
            } else if (today != null && date.isAfter(today)) {
                errors.put("occurredOn", "The date cannot be in the future.");
            }
        }
        if (isBlank(description)) {
            errors.put("description", "Describe what happened.");
        } else if (description.trim().length() > SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH) {
            errors.put("description", "The description cannot exceed "
                    + SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH + " characters.");
        }
        if (!isBlank(linkedItem) && parseLinkedItem() == null) {
            errors.put("linkedItem", "Choose a valid appointment or procedure.");
        }
        if (parsedCategory == PatientIncidentCategory.CLINICAL_CONCERN && !emergencyNoticeAcknowledged) {
            errors.put("emergencyNoticeAcknowledged",
                    "Confirm that you understand this is not an emergency channel.");
        }
        return errors;
    }

    public boolean isClinicalConcern() {
        return parseCategory() == PatientIncidentCategory.CLINICAL_CONCERN;
    }

    /** Builds the request body; call only after validate returned no errors. */
    public SubmitIncidentPayload toPayload() {
        String[] item = parseLinkedItem();
        return new SubmitIncidentPayload(parseCategory(), parseDate(), description == null ? null : description.trim(),
                item == null ? null : LinkedItemType.valueOf(item[0]), item == null ? null : item[1],
                emergencyNoticeAcknowledged);
    }

    private PatientIncidentCategory parseCategory() {
        if (isBlank(category)) return null;
        try {
            return PatientIncidentCategory.valueOf(category.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private LocalDate parseDate() {
        if (isBlank(occurredOn)) return null;
        try {
            return LocalDate.parse(occurredOn.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    /** Returns {type, id} or null when absent or malformed. */
    private String[] parseLinkedItem() {
        if (isBlank(linkedItem)) return null;
        int colon = linkedItem.indexOf(':');
        if (colon < 0) return null;
        String type = linkedItem.substring(0, colon).trim();
        String id = linkedItem.substring(colon + 1).trim();
        if (id.isEmpty()) return null;
        try {
            return new String[] {LinkedItemType.valueOf(type).name(), id};
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
