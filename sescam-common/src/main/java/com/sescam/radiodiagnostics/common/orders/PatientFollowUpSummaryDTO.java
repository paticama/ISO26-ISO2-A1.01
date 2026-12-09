package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.LocalDate;

/** List-view summary of one surveillance follow-up plan owned by a patient (UC-PAT-04 steps 2-3). */
public record PatientFollowUpSummaryDTO(
        String planId,
        String planNumber,
        String surveillanceProtocol,
        String examTypeCode,
        String examTypeName,
        ModalityType modality,
        RecurrenceInterval recurrenceInterval,
        LocalDate nextDueDate,
        PatientFollowUpStatus status,
        String linkedBookingId
) {
}
