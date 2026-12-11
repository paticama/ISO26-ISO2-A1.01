package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.LocalDate;
import java.util.List;

/** Detailed view of a patient follow-up plan with linked booking (A2) and published clinical guidelines (steps 5-6). */
public record PatientFollowUpDetailDTO(
        String planId,
        String planNumber,
        String surveillanceProtocol,
        String examTypeCode,
        String examTypeName,
        ModalityType modality,
        RecurrenceInterval recurrenceInterval,
        LocalDate startDate,
        LocalDate nextDueDate,
        PatientFollowUpStatus status,
        ConsentAndPreparationDTO preparation,
        List<FollowUpOccurrenceDTO> occurrences,
        LinkedAppointmentDTO linkedAppointment,
        List<ClinicalGuidelineSummaryDTO> guidelines
) {
    public PatientFollowUpDetailDTO {
        occurrences = occurrences == null ? List.of() : List.copyOf(occurrences);
        guidelines = guidelines == null ? List.of() : List.copyOf(guidelines);
    }
}
