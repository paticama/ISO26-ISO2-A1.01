package com.sescam.radiodiagnostics.common.diagnostics;

import java.util.List;

/** Patient diagnostic history list together with EHR synchronization status (A1, A4). */
public record DiagnosticHistoryResultDTO(
        List<PatientProcedureHistoryDTO> items,
        boolean ehrIncomplete,
        String ehrWarning
) {
    public DiagnosticHistoryResultDTO {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
