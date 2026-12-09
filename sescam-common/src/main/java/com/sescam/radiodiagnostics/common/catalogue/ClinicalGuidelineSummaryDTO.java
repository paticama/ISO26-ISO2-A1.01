package com.sescam.radiodiagnostics.common.catalogue;

import java.time.LocalDate;

/** Summary of a published clinical guideline associated with a surveillance protocol (UC-PAT-04 step 5). */
public record ClinicalGuidelineSummaryDTO(
        String guidelineId,
        String protocolKey,
        String title,
        String version,
        LocalDate publishedDate
) {
}
