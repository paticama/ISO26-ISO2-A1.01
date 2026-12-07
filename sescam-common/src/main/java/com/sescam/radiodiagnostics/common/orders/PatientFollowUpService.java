package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;

import java.util.List;

/**
 * Public read-only contract of C4 (sescam-orders) realizing UC-PAT-04: Consult My Follow-ups and Clinical Guidelines.
 */
public interface PatientFollowUpService {

    /**
     * Lists the authenticated patient's planned follow-ups ordered by next due date (steps 1-3, A1).
     */
    List<PatientFollowUpSummaryDTO> listMyFollowUps(String actorId, String actorRole);

    /**
     * Returns details of one follow-up owned by the authenticated patient, including any linked appointment (A2)
     * and published clinical guidelines for its protocol (steps 4-6, A3, A4, A5).
     */
    PatientFollowUpDetailDTO getMyFollowUpDetail(String planId, String actorId, String actorRole);

    /**
     * Returns the current published clinical guideline associated with a follow-up owned by the authenticated patient
     * (steps 7-9, A4, A5).
     */
    ClinicalGuidelineDTO getGuidelineForFollowUp(String planId, String guidelineId, String actorId, String actorRole);
}
