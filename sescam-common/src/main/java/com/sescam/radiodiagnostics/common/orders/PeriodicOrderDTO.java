package com.sescam.radiodiagnostics.common.orders;

import java.util.List;

/**
 * Surveillance plan sent by the client (step 6 of UC-PHY-02).
 *
 * @param patientId                 internal patient id; mandatory
 * @param examTypeCode              examination type flagged as eligible for periodic surveillance; mandatory
 * @param surveillanceProtocol      clinical protocol, e.g. pulmonary nodule surveillance; mandatory
 * @param clinicalIndication        mandatory
 * @param clinicalJustification     mandatory
 * @param priority                  mandatory
 * @param recurrenceInterval        3, 6 or 12 months; mandatory
 * @param occurrences               number of follow-ups, at least 1, within 24 months
 * @param sourceReportId            diagnostic report that recommended the follow-up (extension from UC-PHY-04); optional
 * @param baselineOrderId           order of the baseline study the follow-ups compare against; optional
 * @param overrideJustification     justification to proceed despite a safety alert, as in UC-PHY-01; optional
 * @param acknowledgedConstraintIds safety constraints the physician saw and acknowledged
 * @param actorId                   authenticated physician
 * @param actorRole                 role of the authenticated physician
 */
public record PeriodicOrderDTO(
        String patientId,
        String examTypeCode,
        String surveillanceProtocol,
        String clinicalIndication,
        String clinicalJustification,
        PriorityLevel priority,
        RecurrenceInterval recurrenceInterval,
        int occurrences,
        String sourceReportId,
        String baselineOrderId,
        String overrideJustification,
        List<String> acknowledgedConstraintIds,
        String actorId,
        String actorRole
) {
    public PeriodicOrderDTO {
        acknowledgedConstraintIds = acknowledgedConstraintIds == null
                ? List.of()
                : List.copyOf(acknowledgedConstraintIds);
    }
}
