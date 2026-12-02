package com.sescam.radiodiagnostics.orders.domain;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.ConsentAndPreparationDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Entity of C4: the master plan of a periodic follow-up surveillance (UC-PHY-02). Like {@link DiagnosticOrder}, it
 * copies the examination data it needs at prescription time, so a later catalogue change does not rewrite it.
 */
public class SurveillancePlan {

    private final String id;
    private final String planNumber;
    private final String patientId;
    private final String examTypeCode;
    private final String examTypeName;
    private final ModalityType modality;
    private final String surveillanceProtocol;
    private final String clinicalIndication;
    private final String clinicalJustification;
    private final PriorityLevel priority;
    private final RecurrenceInterval recurrenceInterval;
    private final boolean requiresContrast;
    private final ConsentAndPreparationDTO consent;
    private final boolean overrideApproved;
    private final String overrideJustification;
    private final String sourceReportId;
    private final String baselineOrderId;
    private final String orderedBy;
    private final Instant createdAt;
    private final LocalDate startDate;
    private final List<FollowUpOccurrence> followUps;
    private final long version;

    /** Data of a new plan; the follow-ups are computed by the caller. */
    public record Details(String patientId, String examTypeCode, String examTypeName, ModalityType modality,
                          String surveillanceProtocol, String clinicalIndication, String clinicalJustification,
                          PriorityLevel priority, RecurrenceInterval recurrenceInterval, boolean requiresContrast,
                          ConsentAndPreparationDTO consent, String overrideJustification, String sourceReportId,
                          String baselineOrderId) {
    }

    public SurveillancePlan(String id, String planNumber, Details details, String orderedBy, Instant createdAt,
                            LocalDate startDate, List<FollowUpOccurrence> followUps) {
        Objects.requireNonNull(details, "details");
        this.id = Objects.requireNonNull(id, "id");
        this.planNumber = Objects.requireNonNull(planNumber, "planNumber");
        this.patientId = Objects.requireNonNull(details.patientId(), "patientId");
        this.examTypeCode = Objects.requireNonNull(details.examTypeCode(), "examTypeCode");
        this.examTypeName = details.examTypeName();
        this.modality = details.modality();
        this.surveillanceProtocol = Objects.requireNonNull(details.surveillanceProtocol(), "surveillanceProtocol");
        this.clinicalIndication = Objects.requireNonNull(details.clinicalIndication(), "clinicalIndication");
        this.clinicalJustification = Objects.requireNonNull(details.clinicalJustification(), "clinicalJustification");
        this.priority = Objects.requireNonNull(details.priority(), "priority");
        this.recurrenceInterval = Objects.requireNonNull(details.recurrenceInterval(), "recurrenceInterval");
        this.requiresContrast = details.requiresContrast();
        this.consent = details.consent();
        this.overrideJustification = blankToNull(details.overrideJustification());
        this.overrideApproved = this.overrideJustification != null;
        this.sourceReportId = blankToNull(details.sourceReportId());
        this.baselineOrderId = blankToNull(details.baselineOrderId());
        this.orderedBy = Objects.requireNonNull(orderedBy, "orderedBy");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.startDate = Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(followUps, "followUps");
        if (followUps.isEmpty()) {
            throw new IllegalArgumentException("A surveillance plan needs at least one follow-up");
        }
        this.followUps = followUps.stream().sorted(Comparator.comparing(FollowUpOccurrence::getDueDate)).toList();
        this.version = 1L;
    }

    public SurveillancePlanDTO toDTO() {
        return new SurveillancePlanDTO(id, planNumber, patientId, examTypeCode, examTypeName, modality,
                surveillanceProtocol, clinicalIndication, clinicalJustification, priority, recurrenceInterval,
                requiresContrast, consent, overrideApproved, overrideJustification, sourceReportId, baselineOrderId,
                orderedBy, createdAt, startDate, followUps.stream().map(FollowUpOccurrence::toDTO).toList(), version);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public String getId() {
        return id;
    }

    public String getPlanNumber() {
        return planNumber;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getExamTypeCode() {
        return examTypeCode;
    }

    public String getSurveillanceProtocol() {
        return surveillanceProtocol;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public boolean isRequiresContrast() {
        return requiresContrast;
    }

    public boolean isOverrideApproved() {
        return overrideApproved;
    }

    public String getOverrideJustification() {
        return overrideJustification;
    }

    public String getOrderedBy() {
        return orderedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<FollowUpOccurrence> getFollowUps() {
        return followUps;
    }
}
