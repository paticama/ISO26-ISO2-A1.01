package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpService;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API for UC-PAT-04: Consult My Follow-ups and Clinical Guidelines (C4 v1.3.0).
 *
 * <p>The caller must be an authenticated PATIENT; X-Actor-Id identifies the patient.
 */
@RestController
@RequestMapping("/api/v1/my-follow-ups")
public class PatientFollowUpRestController {

    private final PatientFollowUpService followUpService;

    public PatientFollowUpRestController(PatientFollowUpService followUpService) {
        this.followUpService = followUpService;
    }

    /** Steps 1-3, A1: patient's planned follow-ups ordered by next due date. */
    @GetMapping
    public ResponseEntity<List<PatientFollowUpSummaryDTO>> listMyFollowUps(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(followUpService.listMyFollowUps(actorId, actorRole));
    }

    /** Steps 4-6, A2, A3, A5: follow-up details, linked appointment, and published guidelines. */
    @GetMapping("/{planId}")
    public ResponseEntity<PatientFollowUpDetailDTO> getMyFollowUpDetail(
            @PathVariable("planId") String planId,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(followUpService.getMyFollowUpDetail(planId, actorId, actorRole));
    }

    /** Steps 7-9, A4, A5: published clinical guideline content with version and publication date. */
    @GetMapping("/{planId}/guidelines/{guidelineId}")
    public ResponseEntity<ClinicalGuidelineDTO> getGuidelineForFollowUp(
            @PathVariable("planId") String planId,
            @PathVariable("guidelineId") String guidelineId,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(followUpService.getGuidelineForFollowUp(planId, guidelineId, actorId, actorRole));
    }
}
