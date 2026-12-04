package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * View of UC-PHY-02 in the client app: a physician prescribes a periodic follow-up surveillance plan.
 *
 * <p>Flow: {@code GET /orders/surveillance/new} lists the eligible examination types (steps 1-2), optionally
 * pre-filled from a report of UC-PHY-04 ({@code patientId}, {@code examTypeCode}, {@code sourceReportId}) →
 * {@code POST /orders/surveillance} validates on the client and sends the plan (steps 3-7) → the page shows the
 * roadmap of follow-ups (step 8). 3a: an ineligible examination disables the recurrence and links to the single
 * order of UC-PHY-01. A safety alert is handled as in UC-PHY-01: resubmit with a justification or cancel.
 */
@Controller
@RequestMapping("/orders/surveillance")
public class SurveillanceViewController {

    static final String VIEW = "orders/surveillance-new";
    static final String DETAIL_VIEW = "orders/surveillance-detail";

    private final SurveillanceApiClient apiClient;

    public SurveillanceViewController(SurveillanceApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /** Steps 1-2, also the entry point of the FollowUpRecommendation extension of UC-PHY-04. */
    @GetMapping("/new")
    public String newPlan(@RequestParam(value = "patientId", required = false) String patientId,
                          @RequestParam(value = "examTypeCode", required = false) String examTypeCode,
                          @RequestParam(value = "sourceReportId", required = false) String sourceReportId,
                          @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                          @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                          Model model) {
        SurveillancePlanForm form = new SurveillancePlanForm();
        form.setPatientId(patientId);
        form.setExamTypeCode(examTypeCode);
        form.setSourceReportId(sourceReportId);
        List<String> eligible = prepare(model, form, actorId, actorRole);
        if (eligible != null && form.isIneligible(eligible)) {
            model.addAttribute("ineligible", true);
        }
        return VIEW;
    }

    /** Steps 3-8, 3a and the safety alert. */
    @PostMapping
    public String submit(@ModelAttribute("form") SurveillancePlanForm form, Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        List<String> eligible = prepare(model, form, actorId, actorRole);
        if (eligible != null && form.isIneligible(eligible)) {
            model.addAttribute("ineligible", true);
            return VIEW;
        }
        Map<String, String> errors = form.validate(eligible);
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return VIEW;
        }
        try {
            SurveillancePlanDTO plan = apiClient.createPlan(form.toPayload(), actorId, actorRole);
            model.addAttribute("plan", plan);
        } catch (SurveillanceClientException ex) {
            model.addAttribute("failure", ex);
            if (ex.isIneligibleExam()) {
                model.addAttribute("ineligible", true);
            }
            if (ex.getKind() == SurveillanceClientException.Kind.INVALID_DATA) {
                model.addAttribute("errors", serverFieldErrors(ex.getInvalidFields()));
            }
        }
        return VIEW;
    }

    /** Cancels after a safety alert: nothing was stored, so the physician gets an empty form. */
    @PostMapping("/cancel")
    public String cancel(Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        prepare(model, new SurveillancePlanForm(), actorId, actorRole);
        model.addAttribute("cancelled", true);
        return VIEW;
    }

    /** Step 8: the roadmap of a stored plan. */
    @GetMapping("/{planId}")
    public String detail(@PathVariable("planId") String planId, Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        try {
            model.addAttribute("plan", apiClient.getPlan(planId, actorId, actorRole));
        } catch (SurveillanceClientException ex) {
            model.addAttribute("failure", ex);
        }
        return DETAIL_VIEW;
    }

    /** Fills the model; returns the eligible codes, or {@code null} when the list could not be loaded. */
    private List<String> prepare(Model model, SurveillancePlanForm form, String actorId, String actorRole) {
        model.addAttribute("form", form);
        model.addAttribute("priorities", PriorityLevel.values());
        model.addAttribute("intervals", RecurrenceInterval.values());
        model.addAttribute("maxHorizonMonths", RecurrenceInterval.MAX_HORIZON_MONTHS);
        try {
            List<ExamTypeDTO> examTypes = apiClient.listEligibleExamTypes(actorId, actorRole);
            model.addAttribute("examTypes", examTypes);
            return examTypes.stream().map(ExamTypeDTO::code).toList();
        } catch (SurveillanceClientException ex) {
            model.addAttribute("examTypes", List.of());
            model.addAttribute("catalogueFailure", ex.getMessage());
            return null;
        }
    }

    private static Map<String, String> serverFieldErrors(List<String> fields) {
        Map<String, String> errors = new LinkedHashMap<>();
        fields.forEach(f -> errors.put(f, "This field is mandatory or not valid."));
        return errors;
    }
}
