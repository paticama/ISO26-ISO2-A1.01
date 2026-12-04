package com.sescam.radiodiagnostics.client.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientDiagnosticReportDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureHistoryDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientReportAvailability;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAddendumDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(PatientHistoryViewController.class)
class PatientHistoryViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PatientHistoryApiClient apiClient;

    @Test
    void rendersHistoryListWithEhrWarningAndDetailWithAddendaOrPending() throws Exception {
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        when(apiClient.listMyHistory(any(), any(), any(), eq("PAT-1"), eq("PATIENT")))
                .thenReturn(new DiagnosticHistoryResultDTO(
                        List.of(new PatientProcedureHistoryDTO("EXE-1", "ORD-1", "Chest CT",
                                ModalityType.CT, now, "CT-1", PatientReportAvailability.AVAILABLE)),
                        true, "Hospital EHR unavailable"));

        mockMvc.perform(get("/patient/diagnostics")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientHistoryViewController.INDEX_VIEW))
                .andExpect(content().string(containsString("Hospital EHR unavailable")));

        PatientProcedureDetailDTO amendedDetail = new PatientProcedureDetailDTO(
                "EXE-1", "ORD-1", "Chest CT", ModalityType.CT, now, "CT-1", "dr-1",
                PatientReportAvailability.AVAILABLE,
                new PatientDiagnosticReportDTO("REP-1", "EXE-1", "Clear", "Normal", "rad-1", now, true,
                        List.of(new ReportAddendumDTO("ADD-1", "Clarification", "No action", "rad-1", "SIG", now))),
                false, null);
        when(apiClient.getProcedureDetail("EXE-1", "PAT-1", "PATIENT")).thenReturn(amendedDetail);

        mockMvc.perform(get("/patient/diagnostics/EXE-1")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientHistoryViewController.DETAIL_VIEW))
                .andExpect(content().string(containsString("(Amended)")))
                .andExpect(content().string(containsString("No action")));

        when(apiClient.getProcedureDetail("EXE-2", "PAT-1", "PATIENT"))
                .thenThrow(new PatientHistoryClientException("ACCESS_DENIED", 403, "Access denied"));
        mockMvc.perform(get("/patient/diagnostics/EXE-2")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Access denied")));
    }
}
