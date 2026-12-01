package com.sescam.radiodiagnostics.client.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

/**
 * Patient portal UI controller for UC-PAT-02: Consult My Diagnostic History and Reports.
 */
@Controller
@RequestMapping("/patient/diagnostics")
public class PatientHistoryViewController {

    static final String INDEX_VIEW = "patient-history/index";
    static final String DETAIL_VIEW = "patient-history/detail";

    private final PatientHistoryApiClient apiClient;

    public PatientHistoryViewController(PatientHistoryApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @GetMapping
    public String listHistory(
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "modality", required = false) ModalityType modality,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            Model model) {
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("selectedModality", modality);
        model.addAttribute("modalities", ModalityType.values());
        try {
            DiagnosticHistoryResultDTO result = apiClient.listMyHistory(from, to, modality, actorId, actorRole);
            model.addAttribute("history", result.items());
            model.addAttribute("ehrIncomplete", result.ehrIncomplete());
            model.addAttribute("ehrWarning", result.ehrWarning());
        } catch (PatientHistoryClientException ex) {
            model.addAttribute("history", List.of());
            model.addAttribute("ehrIncomplete", false);
            model.addAttribute("failure", ex);
        }
        return INDEX_VIEW;
    }

    @GetMapping("/{executionId}")
    public String detail(
            @PathVariable("executionId") String executionId,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            Model model) {
        try {
            PatientProcedureDetailDTO detail = apiClient.getProcedureDetail(executionId, actorId, actorRole);
            model.addAttribute("detail", detail);
        } catch (PatientHistoryClientException ex) {
            model.addAttribute("failure", ex);
        }
        return DETAIL_VIEW;
    }
}
