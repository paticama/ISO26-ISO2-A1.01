package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

/** Patient portal views for UC-PAT-04: Consult My Follow-ups and Clinical Guidelines (C4 v1.3.0). */
@Controller
@RequestMapping("/follow-ups")
public class PatientFollowUpViewController {

    static final String LIST_VIEW = "follow-ups/index";
    static final String DETAIL_VIEW = "follow-ups/detail";
    static final String GUIDELINE_VIEW = "follow-ups/guideline";

    private final PatientFollowUpApiClient apiClient;

    public PatientFollowUpViewController(PatientFollowUpApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @GetMapping
    public String list(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                       Model model) {
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view your planned follow-ups.");
            model.addAttribute("followUps", List.of());
            return LIST_VIEW;
        }
        try {
            List<PatientFollowUpSummaryDTO> followUps = apiClient.listMyFollowUps(actorId, actorRole);
            model.addAttribute("followUps", followUps);
            model.addAttribute("empty", followUps.isEmpty());
        } catch (PatientFollowUpClientException ex) {
            model.addAttribute("failure", ex.getMessage());
            model.addAttribute("followUps", List.of());
        }
        return LIST_VIEW;
    }

    @GetMapping("/{planId}")
    public String detail(@PathVariable("planId") String planId,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         Model model) {
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view follow-up details.");
            return DETAIL_VIEW;
        }
        try {
            PatientFollowUpDetailDTO detail = apiClient.getMyFollowUpDetail(planId, actorId, actorRole);
            model.addAttribute("followUp", detail);
            model.addAttribute("noGuidelines", detail.guidelines().isEmpty());
        } catch (PatientFollowUpClientException ex) {
            model.addAttribute("failure", ex.getMessage());
        }
        return DETAIL_VIEW;
    }

    @GetMapping("/{planId}/guidelines/{guidelineId}")
    public String guideline(@PathVariable("planId") String planId,
                            @PathVariable("guidelineId") String guidelineId,
                            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                            Model model) {
        model.addAttribute("planId", planId);
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view clinical guidelines.");
            return GUIDELINE_VIEW;
        }
        try {
            ClinicalGuidelineDTO guideline = apiClient.getGuideline(planId, guidelineId, actorId, actorRole);
            model.addAttribute("guideline", guideline);
        } catch (PatientFollowUpClientException ex) {
            model.addAttribute("failure", ex.getMessage());
        }
        return GUIDELINE_VIEW;
    }

    private static boolean isPatient(String actorId, String actorRole) {
        return actorId != null && !actorId.isBlank()
                && actorRole != null && actorRole.trim().equalsIgnoreCase("PATIENT");
    }
}
