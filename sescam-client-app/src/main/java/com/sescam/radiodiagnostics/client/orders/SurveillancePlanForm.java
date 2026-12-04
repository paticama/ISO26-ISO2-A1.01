package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Form backing the UC-PHY-02 view. The checks here repeat the server rules so the physician sees mistakes before
 * sending; the server checks them again.
 */
public class SurveillancePlanForm {

    static final int MAX_TEXT_LENGTH = 2000;
    static final int MAX_PROTOCOL_LENGTH = 200;

    private String patientId;
    private String examTypeCode;
    private String surveillanceProtocol;
    private String clinicalIndication;
    private String clinicalJustification;
    private PriorityLevel priority;
    private RecurrenceInterval recurrenceInterval;
    private Integer occurrences;
    private String sourceReportId;
    private String baselineOrderId;
    private String overrideJustification;
    private List<String> acknowledgedConstraintIds = new ArrayList<>();

    /**
     * Field name → error message; empty when the form is valid.
     *
     * @param eligibleCodes codes of the eligible examination types shown to the physician; an examination outside
     *                      them is flow 3a
     */
    public Map<String, String> validate(Collection<String> eligibleCodes) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (isBlank(patientId)) {
            errors.put("patientId", "Enter the patient.");
        }
        if (isBlank(examTypeCode)) {
            errors.put("examTypeCode", "Select the examination type.");
        } else if (eligibleCodes != null && !eligibleCodes.contains(examTypeCode.trim())) {
            errors.put("examTypeCode", "This examination type cannot be prescribed as periodic surveillance.");
        }
        checkText(errors, "surveillanceProtocol", surveillanceProtocol, MAX_PROTOCOL_LENGTH,
                "The surveillance protocol is mandatory.");
        checkText(errors, "clinicalIndication", clinicalIndication, MAX_TEXT_LENGTH,
                "The clinical indication is mandatory.");
        checkText(errors, "clinicalJustification", clinicalJustification, MAX_TEXT_LENGTH,
                "The clinical justification is mandatory.");
        if (priority == null) {
            errors.put("priority", "Select the priority level.");
        }
        if (recurrenceInterval == null) {
            errors.put("recurrenceInterval", "Select the recurrence interval (3, 6 or 12 months).");
        }
        if (occurrences == null || occurrences < 1) {
            errors.put("occurrences", "Enter how many follow-ups (at least 1).");
        } else if (recurrenceInterval != null && occurrences > recurrenceInterval.maxOccurrences()) {
            errors.put("occurrences", "At most " + recurrenceInterval.maxOccurrences() + " follow-ups every "
                    + recurrenceInterval.months() + " months (" + RecurrenceInterval.MAX_HORIZON_MONTHS + " months).");
        }
        if (!isBlank(overrideJustification) && overrideJustification.trim().length() > MAX_TEXT_LENGTH) {
            errors.put("overrideJustification", "Use at most " + MAX_TEXT_LENGTH + " characters.");
        }
        return errors;
    }

    /** True when the selected examination is outside the eligible list (3a: recurrence disabled). */
    public boolean isIneligible(Collection<String> eligibleCodes) {
        return !isBlank(examTypeCode) && eligibleCodes != null && !eligibleCodes.contains(examTypeCode.trim());
    }

    private static void checkText(Map<String, String> errors, String field, String value, int max, String missing) {
        if (isBlank(value)) {
            errors.put(field, missing);
        } else if (value.trim().length() > max) {
            errors.put(field, "Use at most " + max + " characters.");
        }
    }

    /** Payload for the server. Call only on a valid form. */
    public SurveillanceApiClient.PlanPayload toPayload() {
        return new SurveillanceApiClient.PlanPayload(patientId.trim(), examTypeCode.trim(),
                surveillanceProtocol.trim(), clinicalIndication.trim(), clinicalJustification.trim(), priority.name(),
                recurrenceInterval.name(), occurrences, trimToNull(sourceReportId), trimToNull(baselineOrderId),
                trimToNull(overrideJustification),
                acknowledgedConstraintIds == null ? List.of() : List.copyOf(acknowledgedConstraintIds));
    }

    private static String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getPatientId() {
        return patientId;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
    }

    public String getExamTypeCode() {
        return examTypeCode;
    }

    public void setExamTypeCode(String examTypeCode) {
        this.examTypeCode = examTypeCode;
    }

    public String getSurveillanceProtocol() {
        return surveillanceProtocol;
    }

    public void setSurveillanceProtocol(String surveillanceProtocol) {
        this.surveillanceProtocol = surveillanceProtocol;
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

    public PriorityLevel getPriority() {
        return priority;
    }

    public void setPriority(PriorityLevel priority) {
        this.priority = priority;
    }

    public RecurrenceInterval getRecurrenceInterval() {
        return recurrenceInterval;
    }

    public void setRecurrenceInterval(RecurrenceInterval recurrenceInterval) {
        this.recurrenceInterval = recurrenceInterval;
    }

    public Integer getOccurrences() {
        return occurrences;
    }

    public void setOccurrences(Integer occurrences) {
        this.occurrences = occurrences;
    }

    public String getSourceReportId() {
        return sourceReportId;
    }

    public void setSourceReportId(String sourceReportId) {
        this.sourceReportId = sourceReportId;
    }

    public String getBaselineOrderId() {
        return baselineOrderId;
    }

    public void setBaselineOrderId(String baselineOrderId) {
        this.baselineOrderId = baselineOrderId;
    }

    public String getOverrideJustification() {
        return overrideJustification;
    }

    public void setOverrideJustification(String overrideJustification) {
        this.overrideJustification = overrideJustification;
    }

    public List<String> getAcknowledgedConstraintIds() {
        return acknowledgedConstraintIds;
    }

    public void setAcknowledgedConstraintIds(List<String> acknowledgedConstraintIds) {
        this.acknowledgedConstraintIds = acknowledgedConstraintIds == null ? new ArrayList<>() : acknowledgedConstraintIds;
    }
}
