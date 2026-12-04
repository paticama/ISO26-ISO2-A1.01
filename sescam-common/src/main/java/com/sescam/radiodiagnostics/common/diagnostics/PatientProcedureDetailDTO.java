package com.sescam.radiodiagnostics.common.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.Instant;

/** Procedure details and optional finalized report for a single examination (step 5 of UC-PAT-02). */
public record PatientProcedureDetailDTO(
        String executionId,
        String orderId,
        String examTypeName,
        ModalityType modality,
        Instant executedAt,
        String roomEquipmentId,
        String orderingPhysician,
        PatientReportAvailability reportStatus,
        PatientDiagnosticReportDTO report,
        boolean ehrIncomplete,
        String ehrWarning
) {
}
