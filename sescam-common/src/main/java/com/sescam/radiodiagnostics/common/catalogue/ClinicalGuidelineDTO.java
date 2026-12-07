package com.sescam.radiodiagnostics.common.catalogue;

import java.time.LocalDate;

/** Full patient-facing clinical guideline content with version and publication date (UC-PAT-04 step 8). */
public record ClinicalGuidelineDTO(
        String guidelineId,
        String protocolKey,
        String title,
        String version,
        LocalDate publishedDate,
        String content,
        String disclaimer
) {
}
