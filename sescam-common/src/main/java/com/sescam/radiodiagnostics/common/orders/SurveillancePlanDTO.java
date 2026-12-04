package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Stored surveillance plan returned to the client (step 8 of UC-PHY-02): the roadmap of follow-ups.
 *
 * @param planNumber tracking identifier shown to the physician
 * @param startDate  date the recurrence is counted from
 * @param followUps  follow-ups in due-date order
 * @param version    optimistic-locking version, 1 when created
 */
public record SurveillancePlanDTO(
        String planId,
        String planNumber,
        String patientId,
        String examTypeCode,
        String examTypeName,
        ModalityType modality,
        String surveillanceProtocol,
        String clinicalIndication,
        String clinicalJustification,
        PriorityLevel priority,
        RecurrenceInterval recurrenceInterval,
        boolean requiresContrast,
        ConsentAndPreparationDTO consent,
        boolean overrideApproved,
        String overrideJustification,
        String sourceReportId,
        String baselineOrderId,
        String orderedBy,
        Instant createdAt,
        LocalDate startDate,
        List<FollowUpOccurrenceDTO> followUps,
        long version
) {
    public SurveillancePlanDTO {
        followUps = followUps == null ? List.of() : List.copyOf(followUps);
    }
}
