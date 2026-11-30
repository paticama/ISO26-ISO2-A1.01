package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.EhrReportSyncStatus;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.common.diagnostics.ReportStatus;
import com.sescam.radiodiagnostics.diagnostics.domain.DiagnosticReport;
import com.sescam.radiodiagnostics.diagnostics.domain.ProcedureExecution;
import com.sescam.radiodiagnostics.diagnostics.domain.ReportAddendum;
import com.sescam.radiodiagnostics.diagnostics.repository.ExecutionRepository;
import com.sescam.radiodiagnostics.diagnostics.repository.ReportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PatientHistoryRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExecutionRepository executionRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Test
    void listsPatientHistoryShowsFinalizedReportWithAddendaAndDeniesOtherPatients() throws Exception {
        Instant t1 = Instant.parse("2026-11-28T10:00:00Z");
        executionRepository.save(new ProcedureExecution(
                "EXE-PAT2-1", "ORD-PAT2-1", "PAT-HIST-1", "Chest CT", ModalityType.CT,
                t1.minusSeconds(1200), t1, "CT-1", null, null, 120.0, 10.0, null,
                true, ExecutionStatus.EXECUTED_PENDING_REPORT, null, List.of(), "dr-1", t1));
        reportRepository.save(new DiagnosticReport(
                "REP-PAT2-1", "EXE-PAT2-1", "ORD-PAT2-1", "PAT-HIST-1", "STUDY-1", "Chest CT", ModalityType.CT,
                "Clear lungs", "Normal", false, false, ReportStatus.AMENDED,
                "rad-1", "SIG-1", t1, EhrReportSyncStatus.SYNCED, t1, 1L, t1, t1,
                List.of(new ReportAddendum("ADD-1", "Clarification", "No follow-up needed", "rad-1", "SIG-ADD-1", t1))));

        mockMvc.perform(get("/api/v1/patient/diagnostics")
                        .header("X-Actor-Id", "PAT-HIST-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].executionId").value("EXE-PAT2-1"))
                .andExpect(jsonPath("$.items[0].reportStatus").value("AVAILABLE"));

        mockMvc.perform(get("/api/v1/patient/diagnostics/EXE-PAT2-1")
                        .header("X-Actor-Id", "PAT-HIST-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report.amended").value(true))
                .andExpect(jsonPath("$.report.addenda[0].content").value("No follow-up needed"));

        // A5: Another patient denied (403)
        mockMvc.perform(get("/api/v1/patient/diagnostics/EXE-PAT2-1")
                        .header("X-Actor-Id", "PAT-OTHER")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
