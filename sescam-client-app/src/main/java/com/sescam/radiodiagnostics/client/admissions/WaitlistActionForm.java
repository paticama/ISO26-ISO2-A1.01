package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Form data of the UC-AAD-03 row actions (priority correction and removal). The fields are checked here before
 * calling the server, so an incomplete correction or removal is never sent.
 */
public class WaitlistActionForm {

    private String newPriority;
    private String reason;
    private long expectedVersion;
    /** Current modality filter, kept so the page returns to the same view after the action. */
    private String modality;

    /** A3: a correction needs a valid new priority and a reason. */
    public Map<String, String> validateCorrection() {
        Map<String, String> errors = new LinkedHashMap<>();
        if (selectedPriority() == null) {
            errors.put("newPriority", "Select the new priority.");
        }
        if (isBlank(reason)) {
            errors.put("reason", "A priority correction needs a reason.");
        }
        return errors;
    }

    /** A removal needs a reason. */
    public Map<String, String> validateRemoval() {
        Map<String, String> errors = new LinkedHashMap<>();
        if (isBlank(reason)) {
            errors.put("reason", "A removal needs a reason.");
        }
        return errors;
    }

    /** The selected priority, or null when it is empty or not a known PriorityLevel. */
    public PriorityLevel selectedPriority() {
        if (isBlank(newPriority)) return null;
        try {
            return PriorityLevel.valueOf(newPriority.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public WaitlistApiClient.PriorityCorrectionPayload toCorrectionPayload() {
        return new WaitlistApiClient.PriorityCorrectionPayload(selectedPriority(), expectedVersion, reason.trim());
    }

    public WaitlistApiClient.RemovalPayload toRemovalPayload() {
        return new WaitlistApiClient.RemovalPayload(expectedVersion, reason.trim());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getNewPriority() { return newPriority; }
    public void setNewPriority(String newPriority) { this.newPriority = newPriority; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public long getExpectedVersion() { return expectedVersion; }
    public void setExpectedVersion(long expectedVersion) { this.expectedVersion = expectedVersion; }
    public String getModality() { return modality; }
    public void setModality(String modality) { this.modality = modality; }
}
