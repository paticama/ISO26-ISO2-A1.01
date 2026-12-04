package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Form of 3a in the order detail view: modify the priority or the clinical details of a pending order, or cancel it.
 * Both need a reason, which is recorded in the audit trail, and carry the version the physician saw so that a
 * concurrent change is detected on the server.
 */
public class OrderChangeForm {

    static final int MAX_TEXT_LENGTH = 2000;

    private Long expectedVersion;
    private PriorityLevel priority;
    private String clinicalIndication;
    private String clinicalJustification;
    private String reason;

    /** Pre-fills the modification form with the current values of the order. */
    public static OrderChangeForm of(OrderResponseDTO order) {
        OrderChangeForm form = new OrderChangeForm();
        form.expectedVersion = order.version();
        form.priority = order.priority();
        form.clinicalIndication = order.clinicalIndication();
        form.clinicalJustification = order.clinicalJustification();
        return form;
    }

    /** Errors of a modification: a reason, valid texts and at least one change against the current order. */
    public Map<String, String> validateModification(OrderResponseDTO current) {
        Map<String, String> errors = new LinkedHashMap<>();
        checkReason(errors, "Explain why the order is modified.");
        checkText(errors, "clinicalIndication", clinicalIndication);
        checkText(errors, "clinicalJustification", clinicalJustification);
        if (errors.isEmpty() && current != null && !changes(current)) {
            errors.put("priority", "Change the priority, the indication or the justification.");
        }
        return errors;
    }

    /** Errors of a cancellation: the rationale is mandatory. */
    public Map<String, String> validateCancellation() {
        Map<String, String> errors = new LinkedHashMap<>();
        checkReason(errors, "A cancellation rationale is mandatory.");
        return errors;
    }

    /** Body of the modification. Only the values that differ from the current order are sent. */
    public OrderTrackingApiClient.UpdatePayload toUpdatePayload(OrderResponseDTO current) {
        PriorityLevel newPriority = current != null && priority == current.priority() ? null : priority;
        return new OrderTrackingApiClient.UpdatePayload(version(), newPriority == null ? null : newPriority.name(),
                changed(clinicalIndication, current == null ? null : current.clinicalIndication()),
                changed(clinicalJustification, current == null ? null : current.clinicalJustification()),
                reason.trim());
    }

    /** Body of the cancellation. */
    public OrderTrackingApiClient.CancelPayload toCancelPayload() {
        return new OrderTrackingApiClient.CancelPayload(version(), reason.trim());
    }

    private boolean changes(OrderResponseDTO current) {
        return (priority != null && priority != current.priority())
                || changed(clinicalIndication, current.clinicalIndication()) != null
                || changed(clinicalJustification, current.clinicalJustification()) != null;
    }

    private static String changed(String value, String current) {
        if (OrderFilterForm.isBlank(value)) {
            return null;
        }
        String trimmed = value.trim();
        return Objects.equals(trimmed, current == null ? null : current.trim()) ? null : trimmed;
    }

    private long version() {
        return expectedVersion == null ? -1 : expectedVersion;
    }

    private void checkReason(Map<String, String> errors, String missing) {
        if (OrderFilterForm.isBlank(reason)) {
            errors.put("reason", missing);
        } else if (reason.trim().length() > MAX_TEXT_LENGTH) {
            errors.put("reason", "Use at most " + MAX_TEXT_LENGTH + " characters.");
        }
    }

    private static void checkText(Map<String, String> errors, String field, String value) {
        if (value != null && value.trim().length() > MAX_TEXT_LENGTH) {
            errors.put(field, "Use at most " + MAX_TEXT_LENGTH + " characters.");
        }
    }

    public Long getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(Long expectedVersion) {
        this.expectedVersion = expectedVersion;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public void setPriority(PriorityLevel priority) {
        this.priority = priority;
    }

    public String getClinicalIndication() {
        return clinicalIndication;
    }

    public void setClinicalIndication(String clinicalIndication) {
        this.clinicalIndication = clinicalIndication;
    }

    public String getClinicalJustification() {
        return clinicalJustification;
    }

    public void setClinicalJustification(String clinicalJustification) {
        this.clinicalJustification = clinicalJustification;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
