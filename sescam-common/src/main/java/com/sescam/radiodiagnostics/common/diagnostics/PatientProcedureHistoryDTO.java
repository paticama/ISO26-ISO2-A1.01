package com.sescam.radiodiagnostics.common.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.Instant;

/** Summary row of a patient's completed diagnostic procedure (step 2 of UC-PAT-02). */
public record PatientProcedureHistoryDTO(
        String executionId,
        String orderId,
        String examTypeName,
        ModalityType modality,
        Instant executedAt,
        String centreOrRoom,
        PatientReportAvailability reportStatus
) {
}
