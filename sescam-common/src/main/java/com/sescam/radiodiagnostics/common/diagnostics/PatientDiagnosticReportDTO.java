package com.sescam.radiodiagnostics.common.diagnostics;

import java.time.Instant;
import java.util.List;

/** Finalized or amended diagnostic report visible to the patient (steps 5-6, A3 of UC-PAT-02). */
public record PatientDiagnosticReportDTO(
        String reportId,
        String executionId,
        String findings,
        String impression,
        String signedBy,
        Instant signedAt,
        boolean amended,
        List<ReportAddendumDTO> addenda
) {
    public PatientDiagnosticReportDTO {
        addenda = addenda == null ? List.of() : List.copyOf(addenda);
    }
}
