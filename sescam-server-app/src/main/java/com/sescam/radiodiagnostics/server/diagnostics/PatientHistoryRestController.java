package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryFilterDTO;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * REST API for UC-PAT-02: Consult My Diagnostic History and Reports (C7 v1.2.0).
 */
@RestController
@RequestMapping("/api/v1/patient/diagnostics")
public class PatientHistoryRestController {

    private final PatientHistoryService patientHistoryService;

    public PatientHistoryRestController(PatientHistoryService patientHistoryService) {
        this.patientHistoryService = patientHistoryService;
    }

    @GetMapping
    public ResponseEntity<DiagnosticHistoryResultDTO> listHistory(
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "modality", required = false) ModalityType modality,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(patientHistoryService.listMyHistory(
                new DiagnosticHistoryFilterDTO(from, to, modality), actorId, actorRole));
    }

    @GetMapping("/{executionId}")
    public ResponseEntity<PatientProcedureDetailDTO> getDetail(
            @PathVariable("executionId") String executionId,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(patientHistoryService.getProcedureDetail(executionId, actorId, actorRole));
    }
}
