package com.sescam.radiodiagnostics.common.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.LocalDate;

/** Optional filter criteria for consulting patient diagnostic history (step 3 of UC-PAT-02). */
public record DiagnosticHistoryFilterDTO(
        LocalDate from,
        LocalDate to,
        ModalityType modality
) {
}
