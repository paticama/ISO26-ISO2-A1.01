package com.sescam.radiodiagnostics.common.catalogue;

import java.util.List;

/**
 * Read-only contract of C2 (sescam-catalogue) for published patient-facing clinical guidelines (UC-PAT-04).
 *
 * <p>Only current {@link GuidelineStatus#PUBLISHED} guidelines are returned; draft, superseded, and withdrawn
 * versions are excluded (A4).
 */
public interface ClinicalGuidelineService {

    /**
     * Lists the current published clinical guidelines associated with a surveillance protocol.
     * Returns an empty list when no published guideline exists for the protocol (A3).
     */
    List<ClinicalGuidelineSummaryDTO> listPublishedGuidelinesForProtocol(String surveillanceProtocol);

    /**
     * Returns a current published clinical guideline by identifier.
     *
     * @throws GuidelineNotFoundException if the guideline does not exist, is withdrawn, or is superseded (A4)
     */
    ClinicalGuidelineDTO getPublishedGuideline(String guidelineId);
}
